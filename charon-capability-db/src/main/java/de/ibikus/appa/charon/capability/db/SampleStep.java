package de.ibikus.appa.charon.capability.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.tool.CancellationToken;
import de.ibikus.appa.charon.capability.db.catalog.Catalog;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;
import de.ibikus.appa.charon.capability.db.catalog.EnrichmentStep;

/** Step 5: a few rows of each table, personal data masked. Views are left out, because reading them can take long. */
final class SampleStep implements EnrichmentStep {

	private static final Logger log = LoggerFactory.getLogger(SampleStep.class);
	private static final CancellationToken NEVER = new CancellationToken() {
		@Override
		public boolean isCancelled() {
			return false;
		}

		@Override
		public void onCancel(Runnable action) {
			// nobody can cancel the catalog
		}
	};

	private final int rows;

	/** @param rows {@code 0} for no samples */
	SampleStep(int rows) {
		this.rows = rows;
	}

	@Override
	public Catalog enrich(Catalog catalog, Connection connection) throws SQLException {
		if (rows == 0) {
			return catalog;
		}
		List<CatalogTable> tables = new ArrayList<>();
		for (CatalogTable table : catalog.tables()) {
			tables.add(table.kind().equals("table") ? table.withSamples(samples(table, connection)) : table);
		}
		return catalog.withTables(tables);
	}

	private List<Map<String, Object>> samples(CatalogTable table, Connection connection) throws SQLException {
		// A table that fails must not end the transaction for the others
		Savepoint savepoint = connection.setSavepoint();
		try {
			QueryRunner.Result result = QueryRunner.run(connection, SqlGuard.selectAll(table), List.of(), rows, NEVER);
			return result.rows().stream().map(row -> byName(result.columns(), row)).toList();
		} catch (SQLException e) {
			connection.rollback(savepoint);
			log.warn("No sample rows of {}: {}", table.qualifiedName(), e.getMessage());
			return List.of();
		}
	}

	private static Map<String, Object> byName(List<QueryRunner.ResultColumn> columns, List<Object> row) {
		Map<String, Object> values = new LinkedHashMap<>();
		for (int i = 0; i < row.size(); i++) {
			values.put(columns.get(i).name(), row.get(i));
		}
		return Collections.unmodifiableMap(values);
	}
}
