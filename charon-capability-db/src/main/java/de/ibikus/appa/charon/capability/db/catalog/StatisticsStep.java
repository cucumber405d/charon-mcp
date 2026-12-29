package de.ibikus.appa.charon.capability.db.catalog;

import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Step 3: what ANALYZE has found out. It must run after the classification of personal data, because the frequent values
 * of a column are data.
 */
public final class StatisticsStep implements EnrichmentStep {

	/** With more different values than this, frequent ones say little and could point to single people. */
	private static final int FEW_VALUES = 20;

	private static final String ROWS = """
			select n.nspname, c.relname, c.reltuples::bigint as rows
			from pg_class c join pg_namespace n on n.oid = c.relnamespace
			where n.nspname = any(?) and c.relkind in ('r', 'p', 'm') and c.reltuples >= 0
			""";
	/** A negative number of distinct values is a share of the rows. */
	private static final String COLUMNS = """
			select s.schemaname, s.tablename, s.attname, round(s.null_frac * 100)::int as null_percent,
			       case when s.n_distinct >= 0 then s.n_distinct else -s.n_distinct * greatest(c.reltuples, 0) end::bigint
			         as distinct_values,
			       s.most_common_vals::text::text[] as frequent
			from pg_stats s join pg_namespace n on n.nspname = s.schemaname
			     join pg_class c on c.relnamespace = n.oid and c.relname = s.tablename
			where s.schemaname = any(?) and not s.inherited
			""";

	private record Key(String schema, String table, String column) {
	}

	private record Entry(int nullPercent, long distinctValues, List<String> frequentValues) {
	}

	@Override
	public Catalog enrich(Catalog catalog, Connection connection) throws SQLException {
		Map<Key, Long> rows = new HashMap<>();
		Map<Key, Entry> columns = new HashMap<>();
		Array schemas = connection.createArrayOf("text", catalog.schemas().toArray());
		try (PreparedStatement statement = connection.prepareStatement(ROWS)) {
			statement.setArray(1, schemas);
			try (ResultSet row = statement.executeQuery()) {
				while (row.next()) {
					rows.put(new Key(row.getString(1), row.getString(2), null), row.getLong("rows"));
				}
			}
		}
		try (PreparedStatement statement = connection.prepareStatement(COLUMNS)) {
			statement.setArray(1, schemas);
			try (ResultSet row = statement.executeQuery()) {
				while (row.next()) {
					Array frequent = row.getArray("frequent");
					columns.put(new Key(row.getString(1), row.getString(2), row.getString(3)),
							new Entry(row.getInt("null_percent"), row.getLong("distinct_values"), frequent == null ? List.of()
									: Arrays.stream((String[]) frequent.getArray()).filter(Objects::nonNull).toList()));
				}
			}
		}
		return catalog.withTables(catalog.tables().stream()
				.map(table -> table.withEstimatedRows(rows.get(new Key(table.schema(), table.name(), null)))
						.withColumns(table.columns().stream()
								.map(column -> enrich(column, columns.get(new Key(table.schema(), table.name(), column.name()))))
								.toList()))
				.toList());
	}

	private static CatalogColumn enrich(CatalogColumn column, Entry entry) {
		if (entry == null) {
			return column;
		}
		boolean showValues = !column.pii() && entry.distinctValues() <= FEW_VALUES;
		return column.withStatistics(new CatalogColumn.Statistics(entry.nullPercent(), entry.distinctValues(),
				showValues ? entry.frequentValues() : List.of()));
	}
}
