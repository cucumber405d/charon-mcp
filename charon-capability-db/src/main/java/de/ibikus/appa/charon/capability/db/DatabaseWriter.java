package de.ibikus.appa.charon.capability.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;

import com.zaxxer.hikari.HikariDataSource;

import de.ibikus.appa.charon.api.tool.CancellationToken;

/**
 * Changes data, one statement per transaction, with a role and connections of its own: the role of {@link Database}
 * keeps only the right to read. {@link SqlGuard#checkWrite} must have released the statement.
 */
final class DatabaseWriter implements AutoCloseable {

	private final HikariDataSource connections;
	private final Duration timeout;
	private final int maxRows;

	DatabaseWriter(DbProperties properties) {
		DbProperties.Write write = properties.write();
		if (write.username() == null || write.username().isBlank()) {
			throw new IllegalArgumentException("charon.capabilities.db.write.username is missing");
		}
		if (write.username().equals(properties.username())) {
			throw new IllegalArgumentException(
					"charon.capabilities.db.write.username must not be the role that only reads");
		}
		this.connections = Database.pool("charon-db-write", properties, write.username(), write.password(), false);
		this.timeout = properties.statementTimeout();
		this.maxRows = write.maxRows();
	}

	/** @return the number of changed rows */
	long update(String checkedSql, List<String> parameters, CancellationToken cancellation) {
		try (Connection connection = connections.getConnection()) {
			try {
				Database.setLimits(connection, timeout);
				long rows = QueryRunner.update(connection, checkedSql, parameters, cancellation);
				if (rows > maxRows) {
					throw new DbException("Nothing was changed: the statement affects " + rows + " rows, allowed are " + maxRows);
				}
				connection.commit();
				return rows;
			} finally {
				// Does nothing after the commit
				Database.rollback(connection);
			}
		} catch (SQLException e) {
			throw Database.translate(e);
		}
	}

	@Override
	public void close() {
		connections.close();
	}
}
