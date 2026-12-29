package de.ibikus.appa.charon.capability.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import de.ibikus.appa.charon.capability.db.catalog.Catalog;
import de.ibikus.appa.charon.capability.db.catalog.CatalogBuilder;
import de.ibikus.appa.charon.capability.db.catalog.InvalidCatalogException;

/**
 * The connection to the database. All work runs in a read-only transaction with a time limit and an empty search path
 * and is rolled back at the end.
 * <p>
 * This is the second line of defence behind {@link SqlGuard}; the third is a role that has only the right to read. The
 * server starts without the database and connects at the first use.
 */
final class Database implements AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(Database.class);
	private static final String LIMITS = """
			select set_config('search_path', '', true), set_config('statement_timeout', ?, true),
			       set_config('lock_timeout', '2s', true), set_config('standard_conforming_strings', 'on', true)
			""";
	private static final String TOO_POWERFUL = """
			select r.rolsuper or r.rolcreaterole or exists (
			         select 1 from pg_class c join pg_namespace n on n.oid = c.relnamespace
			         where c.relkind in ('r', 'p') and n.nspname not in ('pg_catalog', 'information_schema')
			               and has_table_privilege(c.oid, 'insert, update, delete, truncate'))
			from pg_roles r where r.rolname = current_user
			""";

	/** Work in one transaction. */
	interface Work<T> {
		T run(Connection connection, Catalog catalog) throws SQLException;
	}

	private final HikariDataSource connections;
	private final CatalogBuilder catalogs;
	private final Duration timeout;
	private final AtomicBoolean roleChecked = new AtomicBoolean();

	Database(DbProperties properties, CatalogBuilder catalogs) {
		if (properties.url() == null || !properties.url().startsWith("jdbc:postgresql:")) {
			throw new IllegalArgumentException("charon.capabilities.db.url must start with jdbc:postgresql:");
		}
		this.connections = pool("charon-db", properties, properties.username(), properties.password(), true);
		this.catalogs = catalogs;
		this.timeout = properties.statementTimeout();
	}

	static HikariDataSource pool(String name, DbProperties properties, String username, String password,
			boolean readOnly) {
		HikariConfig config = new HikariConfig();
		config.setPoolName(name);
		config.setJdbcUrl(properties.url());
		config.setUsername(username);
		config.setPassword(password);
		config.setMaximumPoolSize(properties.poolSize());
		config.setMinimumIdle(0);
		config.setReadOnly(readOnly);
		config.setAutoCommit(false);
		config.setConnectionTimeout(5_000);
		config.setInitializationFailTimeout(-1);
		config.addDataSourceProperty("ApplicationName", "charon");
		config.addDataSourceProperty("maxResultBuffer", String.valueOf(properties.maxResultSize().toBytes()));
		return new HikariDataSource(config);
	}

	<T> T read(Work<T> work) {
		try (Connection connection = connections.getConnection()) {
			try {
				setLimits(connection, timeout);
				checkRole(connection);
				Catalog catalog = catalogs.current(connection);
				return work.run(connection, catalog);
			} finally {
				rollback(connection);
			}
		} catch (SQLException e) {
			throw translate(e);
		} catch (InvalidCatalogException e) {
			log.error("No data is given out until the catalog is corrected: {}", e.getMessage());
			throw new DbException("The catalog of the database is invalid; the operator finds the reason in the log", e);
		}
	}

	/** A failure here must not hide the error of the query, for example when it has ended the connection. */
	static void rollback(Connection connection) {
		try {
			connection.rollback();
		} catch (SQLException e) {
			log.debug("Rollback failed: {}", e.getMessage());
		}
	}

	Catalog catalog() {
		return read((connection, catalog) -> catalog);
	}

	static void setLimits(Connection connection, Duration timeout) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(LIMITS)) {
			statement.setString(1, timeout.toMillis() + "ms");
			statement.execute();
		}
	}

	private void checkRole(Connection connection) throws SQLException {
		if (roleChecked.get()) {
			return;
		}
		try (PreparedStatement statement = connection.prepareStatement(TOO_POWERFUL);
				ResultSet row = statement.executeQuery()) {
			if (row.next() && row.getBoolean(1)) {
				log.warn("The role in charon.capabilities.db.username may change data. Use one that has only SELECT");
			}
			roleChecked.set(true);
		}
	}

	/** Only what PostgreSQL says about the statement; messages about the connection name hosts and users. */
	static DbException translate(SQLException e) {
		ServerErrorMessage server = e instanceof PSQLException error ? error.getServerErrorMessage() : null;
		String state = e.getSQLState() == null ? "" : e.getSQLState();
		if (state.equals("57014")) {
			return new DbException("The query was cancelled: it took too long or the client gave up", e);
		}
		// Class 23, a violated constraint, names it; the values are in the detail, which is left out
		if (server != null && (state.startsWith("22") || state.startsWith("23") || state.startsWith("42") || state.startsWith("21"))) {
			String hint = server.getHint() == null ? "" : ". " + server.getHint();
			return new DbException("The database refused the query: " + server.getMessage() + hint, e);
		}
		if (isTooLarge(e)) {
			return new DbException("The result is too large; select fewer columns or rows", e);
		}
		log.warn("Database error, state {}: {}", state, e.getMessage());
		return new DbException("The database is not available or could not answer", e);
	}

	/** The driver has no state of its own for this and wraps the error. */
	private static boolean isTooLarge(SQLException e) {
		return Stream.iterate((Throwable) e, Objects::nonNull, Throwable::getCause)
				.anyMatch(cause -> String.valueOf(cause.getMessage()).contains("maxResultBuffer"));
	}

	@Override
	public void close() {
		connections.close();
	}
}
