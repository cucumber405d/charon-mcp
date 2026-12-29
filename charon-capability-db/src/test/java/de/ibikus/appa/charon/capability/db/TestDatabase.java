package de.ibikus.appa.charon.capability.db;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.flywaydb.core.Flyway;
import org.springframework.util.unit.DataSize;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ibikus.appa.charon.capability.db.catalog.BusinessStep;
import de.ibikus.appa.charon.capability.db.catalog.CatalogBuilder;
import de.ibikus.appa.charon.capability.db.catalog.JoinStep;
import de.ibikus.appa.charon.capability.db.catalog.StatisticsStep;
import de.ibikus.appa.charon.capability.db.catalog.StructureStep;

/**
 * The demo database in a real PostgreSQL: in a container, or in the server that the environment variable
 * {@code CHARON_TEST_POSTGRES} names (JDBC URL of a superuser). Without both the tests are skipped, except in CI.
 */
final class TestDatabase {

	static final Path DEMO = Path.of("../demo/workshop");
	private static TestDatabase instance;

	final String url;
	private final String adminUrl;

	private TestDatabase(String adminUrl, String url) {
		this.adminUrl = adminUrl;
		this.url = url;
		Flyway.configure().dataSource(adminUrl, null, null).locations("filesystem:" + DEMO.resolve("migrations")).load()
				.migrate();
	}

	static synchronized TestDatabase get() {
		if (instance == null) {
			String server = System.getenv("CHARON_TEST_POSTGRES");
			instance = server == null ? container() : existing(server);
		}
		return instance;
	}

	@SuppressWarnings("resource") // Testcontainers removes the container at the end
	private static TestDatabase container() {
		assumeTrue(System.getenv("CI") != null || DockerClientFactory.instance().isDockerAvailable(),
				"needs Docker or CHARON_TEST_POSTGRES");
		PostgreSQLContainer container = new PostgreSQLContainer("postgres:17-alpine");
		container.start();
		String url = "jdbc:postgresql://" + container.getHost() + ":" + container.getMappedPort(5432) + "/"
				+ container.getDatabaseName();
		return new TestDatabase(url + "?user=" + container.getUsername() + "&password=" + container.getPassword(), url);
	}

	private static TestDatabase existing(String server) {
		String name = "charon_" + UUID.randomUUID().toString().replace("-", "");
		execute(server, "create database " + name);
		Runtime.getRuntime().addShutdownHook(new Thread(() -> execute(server, "drop database " + name + " with (force)")));
		String admin = server.replaceFirst("/[^/?]*(\\?|$)", "/" + name + "$1");
		return new TestDatabase(admin, admin.replaceFirst("\\?.*", ""));
	}

	/** As the owner of the tables. */
	void execute(String sql) {
		execute(adminUrl, sql);
	}

	private static void execute(String url, String sql) {
		try (Connection connection = DriverManager.getConnection(url); Statement statement = connection.createStatement()) {
			statement.execute(sql);
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	DbProperties properties(Duration timeout, DataSize maxResult) {
		return new DbProperties(true, url, "charon_reader", "charon-demo", List.of("workshop"), DEMO.resolve("catalog"),
				".*mail.*", 2, 200, maxResult, timeout, 2,
				new DbProperties.Write(true, "charon_writer", "charon-demo", 2));
	}

	Database connect() {
		return connect(properties(Duration.ofSeconds(5), DataSize.ofMegabytes(1)));
	}

	static Database connect(DbProperties properties) {
		return new Database(properties,
				new CatalogBuilder(properties.schemas(), List.of(new StructureStep(),
						new BusinessStep(properties.catalogDirectory(), Pattern.compile(properties.piiPattern())),
						new StatisticsStep(), new JoinStep(), new SampleStep(properties.samples()))));
	}
}
