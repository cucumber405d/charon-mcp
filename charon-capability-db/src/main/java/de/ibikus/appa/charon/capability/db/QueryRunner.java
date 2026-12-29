package de.ibikus.appa.charon.capability.db;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.tool.CancellationToken;

/** Runs statements that {@link SqlGuard} has released. */
final class QueryRunner {

	private static final Logger log = LoggerFactory.getLogger(QueryRunner.class);
	private static final int MAX_CELL = 1_000;

	record ResultColumn(String name, String type) {
	}

	/** @param truncated whether there are more rows */
	record Result(List<ResultColumn> columns, List<List<Object>> rows, boolean truncated) {
	}

	private QueryRunner() {
	}

	static Result run(Connection connection, String sql, List<String> parameters, int maxRows,
			CancellationToken cancellation) throws SQLException {
		try (PreparedStatement statement = prepare(connection, sql, parameters)) {
			statement.setMaxRows(maxRows + 1);
			cancellation.onCancel(() -> cancel(statement));
			try (ResultSet rows = statement.executeQuery()) {
				return read(rows, maxRows);
			} finally {
				cancellation.throwIfCancelled();
			}
		}
	}

	/** @return the number of changed rows */
	static long update(Connection connection, String sql, List<String> parameters, CancellationToken cancellation)
			throws SQLException {
		try (PreparedStatement statement = prepare(connection, sql, parameters)) {
			cancellation.onCancel(() -> cancel(statement));
			try {
				return statement.executeLargeUpdate();
			} finally {
				cancellation.throwIfCancelled();
			}
		}
	}

	private static PreparedStatement prepare(Connection connection, String sql, List<String> parameters)
			throws SQLException {
		PreparedStatement statement = connection.prepareStatement(sql);
		try {
			if (statement.getParameterMetaData().getParameterCount() != parameters.size()) {
				throw new DbException("The number of parameters does not match the number of ? in the statement");
			}
			for (int i = 0; i < parameters.size(); i++) {
				// The type is left to the database, which knows what the value is compared with
				statement.setObject(i + 1, parameters.get(i), Types.OTHER);
			}
			return statement;
		} catch (SQLException | RuntimeException e) {
			statement.close();
			throw e;
		}
	}

	private static void cancel(PreparedStatement statement) {
		try {
			statement.cancel();
		} catch (SQLException e) {
			log.debug("Nothing to cancel: {}", e.getMessage());
		}
	}

	private static Result read(ResultSet rows, int maxRows) throws SQLException {
		ResultSetMetaData metadata = rows.getMetaData();
		List<ResultColumn> columns = new ArrayList<>();
		for (int i = 1; i <= metadata.getColumnCount(); i++) {
			columns.add(new ResultColumn(metadata.getColumnLabel(i), metadata.getColumnTypeName(i)));
		}
		List<List<Object>> result = new ArrayList<>();
		while (rows.next()) {
			if (result.size() == maxRows) {
				return new Result(columns, result, true);
			}
			List<Object> row = new ArrayList<>();
			for (int i = 1; i <= columns.size(); i++) {
				row.add(value(rows, i, metadata.getColumnType(i)));
			}
			result.add(row);
		}
		return new Result(columns, result, false);
	}

	private static Object value(ResultSet rows, int index, int type) throws SQLException {
		return switch (type) {
		case Types.BIT, Types.BOOLEAN -> {
			boolean value = rows.getBoolean(index);
			yield rows.wasNull() ? null : value;
		}
		case Types.SMALLINT, Types.INTEGER, Types.BIGINT -> {
			long value = rows.getLong(index);
			yield rows.wasNull() ? null : value;
		}
		case Types.NUMERIC -> number(rows.getString(index));
		case Types.BINARY -> {
			byte[] value = rows.getBytes(index);
			yield value == null ? null : "(" + value.length + " bytes)";
		}
		default -> shorten(rows.getString(index));
		};
	}

	/** {@code numeric} also knows NaN and Infinity, which JSON does not. */
	private static Object number(String value) {
		return value == null || !Character.isDigit(value.charAt(value.length() - 1)) ? value : new BigDecimal(value);
	}

	private static String shorten(String value) {
		return value == null || value.length() <= MAX_CELL ? value : value.substring(0, MAX_CELL) + "…";
	}
}
