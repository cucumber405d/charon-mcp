package de.ibikus.appa.charon.capability.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import de.ibikus.appa.charon.capability.db.catalog.Catalog;
import de.ibikus.appa.charon.capability.db.catalog.CatalogColumn;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;

class SqlGuardTest {

	private static final String MASKED = "(SELECT \"id\", CASE WHEN \"email\" IS NOT NULL THEN '***' END AS \"email\", "
			+ "NULL::date AS \"born\" FROM \"shop\".\"customer\")";

	private final Catalog catalog = new Catalog(List.of("shop", "other"),
			List.of(table("shop", "customer", column("id", "bigint", false), column("email", "text", true),
					column("born", "date", true)), table("shop", "orders", column("id", "bigint", false)),
					table("other", "orders", column("id", "bigint", false)),
					table("other", "Odd Name", column("id", "bigint", false))));

	private static CatalogColumn column(String name, String type, boolean pii) {
		return new CatalogColumn(name, type, true, null).withPii(pii);
	}

	private static CatalogTable table(String schema, String name, CatalogColumn... columns) {
		return new CatalogTable(schema, name, "table", null, List.of(columns), List.of(), List.of(), List.of());
	}

	private String check(String sql) {
		return SqlGuard.check(sql, catalog);
	}

	@Test
	void tablesGetTheirSchema() {
		assertThat(check("select o.id from orders o")).isEqualTo("SELECT o.id FROM \"shop\".\"orders\" o");
		assertThat(check("select * from OTHER.Orders")).isEqualTo("SELECT * FROM \"other\".\"orders\" AS \"orders\"");
		assertThat(check("select * from \"Odd Name\"")).isEqualTo("SELECT * FROM \"other\".\"Odd Name\" AS \"Odd Name\"");
	}

	@Test
	void personalDataIsReplacedBeforeTheQuerySeesIt() {
		assertThat(check("select upper(email) from customer"))
				.isEqualTo("SELECT upper(email) FROM " + MASKED + " AS \"customer\"");
		assertThat(check("select shop.customer.email from shop.customer"))
				.isEqualTo("SELECT customer.email FROM " + MASKED + " AS \"customer\"");
		assertThat(check("with x as (select * from customer c) select * from x"))
				.isEqualTo("WITH x AS (SELECT * FROM " + MASKED + " c) SELECT * FROM x");
	}

	@ParameterizedTest
	@ValueSource(strings = { "select 1 from orders where exists (select 1 from customer)",
			"select (select max(email) from customer)", "select * from orders o join customer c on c.id = o.id",
			"select * from orders o, lateral (select * from customer c where c.id = o.id) x",
			"select * from (orders o join customer c on true)", "select id from orders union select id from customer",
			"select * from ((select * from customer)) x", "select 1 order by (select email from customer)",
			"select case when id in (select id from customer) then 1 end from orders",
			"select count(*) filter (where id = any(select id from customer)) from orders",
			"select sum(id) over (partition by (select email from customer limit 1)) from orders",
			"select id from orders group by id having id > (select count(*) from customer)",
			"select id from orders limit (select count(*) from customer)",
			"select array(select email from customer)", "select * from (values ((select email from customer))) v(a)" })
	void everyPlaceOfATableIsFound(String sql) {
		String checked;
		try {
			checked = check(sql);
		} catch (SqlRefusedException e) {
			return;
		}
		assertThat(checked).contains(MASKED);
		assertThat(checked.replace(MASKED, "")).doesNotContainPattern("(from|join|,) *\\(* *\"?(shop\"?\\.)?\"?customer");
	}

	@ParameterizedTest
	@ValueSource(strings = { "delete from orders", "update orders set id = 1", "insert into orders values (1)",
			"drop table orders", "truncate orders", "select 1; select 2", "select 1; drop table orders", "", ";",
			"with d as (delete from orders returning *) select * from d", "select * into copy from orders",
			"select * from orders for update", "explain select 1", "table customer", "copy orders to stdout", "vacuum",
			"set statement_timeout = 0", "call something()", "do 'x'", "begin", "from customer |> where id = 1" })
	void onlyOneSelect(String sql) {
		assertThatThrownBy(() -> check(sql)).isInstanceOf(SqlRefusedException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "select query_to_xml('select * from shop.customer', true, true, '')",
			"select * from query_to_xml('select 1', true, true, '')", "select set_config('statement_timeout', '0', false)",
			"select pg_sleep(100)", "select pg_read_file('/etc/passwd')", "select pg_catalog.pg_sleep(1)",
			"select \"pg_sleep\"(1)", "select shop.lower('a')", "select repeat('a', 1000000000)",
			"select sum(id) over () , pg_sleep(1) from orders", "select id from orders order by pg_sleep(1)",
			"select lo_get(1)", "select dblink('x', 'y')", "select nextval('s')", "select database_to_xml(true, true, '')" })
	void onlyKnownFunctions(String sql) {
		assertThatThrownBy(() -> check(sql)).isInstanceOf(SqlRefusedException.class).hasMessageContaining("not allowed");
	}

	@ParameterizedTest
	@ValueSource(strings = { "select * from pg_shadow", "select * from pg_catalog.pg_stats",
			"select * from information_schema.tables", "select * from missing", "select * from secret.customer",
			"select * from db.shop.customer", "select * from customer tablesample system (1)" })
	void onlyTablesOfTheCatalog(String sql) {
		assertThatThrownBy(() -> check(sql)).isInstanceOf(SqlRefusedException.class);
	}

	@Test
	void aNameInWithCannotHideASystemTable() {
		assertThatThrownBy(() -> check("select (with pg_stats as (select 1) select 1), s.* from pg_stats s"))
				.hasMessageContaining("must not start with pg_");
	}

	@ParameterizedTest
	@ValueSource(strings = { "select E'a\\'' || (select email from customer) || E'x'", "select e'x'", "select U&'x'",
			"select date E'x'", "select $$a$$", "select $a$'$a$, email, $a$'$a$ from customer", "select 1 -- comment",
			"select /* a */ 1", "select /*+ hint */ 1", "select `'`, email, `'` from customer", "select 1 // x" })
	void textThatCouldBeReadDifferentlyIsRefused(String sql) {
		assertThatThrownBy(() -> check(sql)).isInstanceOf(SqlRefusedException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "select 'it''s -- no /* comment */ $1 `x`'", "select id from orders where id = ? and id < ?",
			"select 'a\\'", "select id \"a'b\" from orders", "select date '2026-01-01' - interval '1 day'",
			"select extract(year from now()), current_date, now() at time zone 'utc', trim(both ' ' from 'a')",
			"select date_trunc('month', now()), count(*), sum(id) over (order by id rows between 1 preceding and current row) from orders group by id",
			"select id::text || 'x', -id, not true, id between 1 and 2, id is null, id in (1, 2), 'a' like 'b%', 'a' ~ 'b' from orders",
			"with recursive r(n) as (select 1 union all select n + 1 from r where n < 5) select n from r",
			"select percentile_cont(0.5) within group (order by id), string_agg(distinct id::text, ',') from orders",
			"select id from orders order by id desc nulls last limit 5 offset 2", "select id from orders fetch first 5 rows only",
			"select o.* from orders o left join other.orders p using (id) cross join orders q natural join orders r",
			"select case when id > 1 then 'a' else 'b' end, coalesce(null, 1), (id, 1) = (1, 1), array[1, 2] from orders",
			"select distinct on (id) id from orders", "select id from orders group by rollup (id)",
			"select sum(id) over w from orders window w as (order by id)", "select '{}'::jsonb ->> 'a', '{}'::jsonb @> '{}'" })
	void ordinaryQueriesPass(String sql) {
		assertThat(check(sql)).isNotBlank();
	}

	private String checkWrite(String sql) {
		return SqlGuard.checkWrite(sql, catalog);
	}

	@Test
	void aChangedTableGetsItsSchemaAndOthersAreMasked() {
		assertThat(checkWrite("insert into orders (id) values (?)"))
				.isEqualTo("INSERT INTO \"shop\".\"orders\" (id) VALUES (?)");
		assertThat(checkWrite("insert into orders select id from customer"))
				.isEqualTo("INSERT INTO \"shop\".\"orders\" SELECT id FROM " + MASKED + " AS \"customer\"");
		assertThat(checkWrite("update orders o set id = c.id from customer c where c.id = o.id"))
				.isEqualTo("UPDATE \"shop\".\"orders\" o SET id = c.id FROM " + MASKED + " c WHERE c.id = o.id");
		assertThat(checkWrite("delete from other.orders where id in (select id from customer)")).isEqualTo(
				"DELETE FROM \"other\".\"orders\" WHERE id IN (SELECT id FROM " + MASKED + " AS \"customer\")");
		assertThat(checkWrite("with customer as (select 1 as id) update orders set id = 2 where id in (select id from customer)"))
				.contains("UPDATE \"shop\".\"orders\"").doesNotContain("email");
	}

	@Test
	void personalDataCanBeSet() {
		assertThat(checkWrite("update customer set email = ? where id = 1"))
				.isEqualTo("UPDATE \"shop\".\"customer\" SET email = ? WHERE id = 1");
		assertThat(checkWrite("insert into customer (id, email) values (1, 'a@example.com')")).contains("\"customer\"");
	}

	@ParameterizedTest
	@ValueSource(strings = { "update customer set id = length(email)", "update customer set id = 1 where email = 'a'",
			"update customer set id = 1 where \"email\" like 'a%'", "update customer set email = email",
			"update customer set id = 1 where shop.customer.email = 'a'", "update customer c set id = 1 where c.email = 'a'",
			"update customer set id = length(to_json(customer))", "update customer c set id = length(to_json(c))",
			"update customer c set id = (select length(to_json(c.*)))", "update customer set id = (select length(email))",
			"update customer c set id = 1 where (c).email = 'a'", "update customer set (id, email) = (1, lower(EMAIL))",
			"delete from customer where email = 'a'", "delete from customer where born < now()",
			"delete from customer where exists (select 1 where email = 'a')",
			"update customer set id = 1 where U&\"em\\0061il\" = 'a'" })
	void personalDataOfTheChangedTableCannotBeRead(String sql) {
		assertThatThrownBy(() -> checkWrite(sql)).isInstanceOf(SqlRefusedException.class).hasMessageMatching(".*(cannot be read|with a prefix).*");
	}

	@ParameterizedTest
	@ValueSource(strings = { "select 1", "truncate orders", "drop table orders", "merge into orders using customer on true "
			+ "when matched then delete", "delete from orders; delete from orders", "delete from unknown", "delete from pg_class",
			"delete from orders returning *", "insert into orders values (1) returning id",
			"insert into orders values (1) on conflict do nothing",
			"insert into orders values (1) on conflict (id) do update set id = 2",
			"with d as (delete from orders returning id) insert into orders select id from d",
			"with d as (update orders set id = 1) delete from orders", "delete from orders using customer c where c.id = 1",
			"update orders set id = pg_sleep(1)", "update orders set id = nextval('s')", "delete from a.b.orders",
			"replace into orders values (1)", "delete from orders -- all" })
	void onlyOneChange(String sql) {
		assertThatThrownBy(() -> checkWrite(sql)).isInstanceOf(SqlRefusedException.class);
	}
}
