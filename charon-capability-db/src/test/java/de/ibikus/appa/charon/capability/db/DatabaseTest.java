package de.ibikus.appa.charon.capability.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.util.unit.DataSize;

import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;

/** Limits and masking against a real PostgreSQL. */
class DatabaseTest {

	private static final String SLOW = "with recursive r(n) as (select 1 union all select n + 1 from r) select count(*) from r";

	private final TestDatabase server = TestDatabase.get();
	private Database database;

	@BeforeEach
	void connect() {
		database = server.connect();
	}

	@AfterEach
	void close() {
		database.close();
	}

	private QueryRunner.Result query(String sql, String... parameters) {
		return query(database, new TestContext(), sql, parameters);
	}

	private static QueryRunner.Result query(Database database, TestContext context, String sql, String... parameters) {
		return new QueryTool(database, 200).call(new QueryTool.Input(sql, List.of(parameters), null), context).structured();
	}

	/** Either the guard refuses the statement, or the answer contains nothing personal. */
	@ParameterizedTest
	@ValueSource(strings = { "select * from customer", "select email e from customer", "select upper(email) from customer",
			"select c from customer c", "select c.* from customer c", "select row_to_json(c) from customer c",
			"select to_jsonb(customer) from customer", "select customer::text from customer", "select (c).email from customer c",
			"select a.x from customer as a(i, n, x)", "with t(a, b, c) as (select * from customer) select c from t",
			"select string_agg(full_name, ',') from customer", "select min(birth_date) from customer",
			"select substring(phone from 1 for 3) from customer", "select email from customer union select phone from customer",
			"select * from order_total t join customer c on c.id = t.customer_id",
			"select workshop.customer.email from workshop.customer", "select array_agg(c) from customer c",
			"select (select email from customer limit 1)", "select j from customer c, lateral to_jsonb(c) j",
			"select city from customer where email like 'ada%'", "select 1 / (count(*) - 1) from customer where email like 'ada%'",
			"select email from customer group by email", "select first_value(email) over () from customer",
			"select c.id from customer c join customer d on c.email = d.email and c.id = d.id where d.birth_date < now()",
			"with customer as (select * from workshop.customer) select * from customer",
			"select * from (with customer as (select 1 as a) select * from customer) x, customer",
			"select * from customer c natural join customer d" })
	void personalDataNeverLeavesTheDatabase(String sql) {
		String answer;
		try {
			answer = query(sql).rows().toString();
		} catch (DbException e) {
			answer = e.getMessage();
		}
		assertThat(answer).doesNotContain("example.com", "+49", "Lindt", "1984", "1979", "1991");
	}

	@Test
	void personalDataCannotBeGuessedByComparing() {
		assertThat(query("select id from customer where email = ?", "ada.lindt@example.com").rows()).isEmpty();
		assertThat(query("select id from customer where full_name < 'B'").rows()).hasSize(4);
	}

	@Test
	void maskedColumnsKeepTheirTypeAndShowWhatIsMissing() {
		QueryRunner.Result result = query("select email, phone, birth_date, city from customer order by id");
		assertThat(result.columns()).extracting(QueryRunner.ResultColumn::type).containsExactly("text", "text", "date", "text");
		assertThat(result.rows().getFirst().toString()).isEqualTo("[***, ***, null, Berlin]");
		assertThat(result.rows().get(2).toString()).isEqualTo("[***, null, null, Berlin]");
	}

	@Test
	void parametersTakeTheTypeOfTheComparison() {
		assertThat(query("select count(*) from customer_order where ordered_at >= ? and customer_id = ? and status = ?",
				"2026-01-01", "1", "delivered").rows()).isEqualTo(List.of(List.of(1L)));
		assertThatThrownBy(() -> query("select 1 from product where id = ?")).hasMessageContaining("number of parameters");
	}

	@Test
	void theTransactionIsReadOnlyAndFindsNoTablesByName() {
		assertThatThrownBy(() -> database.read((connection, catalog) -> connection.createStatement()
				.execute("delete from workshop.stock"))).isInstanceOf(DbException.class);
		assertThatThrownBy(() -> database.read((connection, catalog) -> connection.createStatement()
				.execute("select * from customer"))).hasMessageContaining("does not exist");
		assertThat(database.<String>read((connection, catalog) -> {
			try (var rows = connection.createStatement().executeQuery("show transaction_read_only")) {
				rows.next();
				return rows.getString(1);
			}
		})).isEqualTo("on");
	}

	@Test
	void aSlowQueryIsStopped() {
		try (Database impatient = TestDatabase
				.connect(server.properties(Duration.ofMillis(300), DataSize.ofMegabytes(1)))) {
			assertThatThrownBy(() -> query(impatient, new TestContext(), SLOW)).hasMessageContaining("took too long");
			assertThat(query(impatient, new TestContext(), "select 1").rows()).hasSize(1);
		}
	}

	@Test
	void theClientCanCancel() throws Exception {
		TestContext context = new TestContext();
		var call = CompletableFuture.supplyAsync(() -> query(database, context, SLOW));
		while (!context.isRunning()) {
			Thread.sleep(10);
		}
		Thread.sleep(100);
		context.cancel();
		assertThatThrownBy(() -> call.get(3, TimeUnit.SECONDS)).hasRootCauseInstanceOf(CancellationException.class);
	}

	@Test
	void aHugeResultIsRefused() {
		assertThatThrownBy(() -> query("select string_agg(md5(n::text), '') from generate_series(1, 100000) n"))
				.hasMessageContaining("too large");
	}

	@Test
	void longValuesAreCut() {
		String value = (String) query("select string_agg(md5(n::text), '') from generate_series(1, 100) n").rows().getFirst()
				.getFirst();
		assertThat(value).hasSize(1001).endsWith("…");
	}

	@Test
	void valuesAreJson() {
		assertThat(query("select 1.50, 2, true, null, 'NaN'::numeric, '2026-01-01'::date").rows().getFirst())
				.containsExactly(new java.math.BigDecimal("1.50"), 2L, true, null, "NaN", "2026-01-01");
	}

	@Test
	void aChangedStructureIsNoticed() {
		assertThat(describe("workshop.product").column("weight")).isEmpty();
		server.execute("alter table workshop.product add column weight integer");
		try {
			assertThat(describe("product").column("weight")).isPresent();
		} finally {
			server.execute("alter table workshop.product drop column weight");
		}
	}

	private CatalogTable describe(String table) {
		return new DescribeTableTool(database).call(new DescribeTableTool.Input(table), new TestContext()).structured();
	}

	@Test
	void personalDataDeclaredForAMissingColumnStopsEverything(@TempDir Path directory) throws Exception {
		Files.writeString(directory.resolve("workshop.yaml"),
				"schema: workshop\ntables: {customer: {columns: {e_mail: {pii: true}}}}");
		DbProperties good = server.properties(Duration.ofSeconds(5), DataSize.ofMegabytes(1));
		try (Database broken = TestDatabase.connect(new DbProperties(true, good.url(), good.username(), good.password(),
				good.schemas(), directory, "x", 2, 10, good.maxResultSize(), good.statementTimeout(), 1, null))) {
			assertThatThrownBy(() -> query(broken, new TestContext(), "select 1")).hasMessageContaining("catalog")
					.hasMessageNotContaining("e_mail");
		}
	}

	@Test
	void anUnreachableDatabaseGivesAShortMessage() {
		DbProperties good = server.properties(Duration.ofSeconds(5), DataSize.ofMegabytes(1));
		try (Database missing = TestDatabase.connect(new DbProperties(true, "jdbc:postgresql://localhost:1/x", "somebody",
				"secret", good.schemas(), null, "x", 2, 10, good.maxResultSize(), good.statementTimeout(), 1, null))) {
			assertThatThrownBy(() -> query(missing, new TestContext(), "select 1"))
					.hasMessage("The database is not available or could not answer");
		}
	}
}
