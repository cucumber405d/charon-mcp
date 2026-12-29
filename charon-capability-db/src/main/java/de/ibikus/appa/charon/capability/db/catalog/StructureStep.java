package de.ibikus.appa.charon.capability.db.catalog;

import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import de.ibikus.appa.charon.capability.db.catalog.CatalogTable.ForeignKey;

/** Step 1: tables, columns, keys, indexes and comments, as far as the role of the server may read them. */
public final class StructureStep implements EnrichmentStep {

	private static final String TABLES = """
			select c.oid, n.nspname, c.relname, obj_description(c.oid, 'pg_class') as description,
			       case c.relkind when 'v' then 'view' when 'm' then 'materialized view' when 'f' then 'foreign table'
			            else 'table' end as kind
			from pg_class c join pg_namespace n on n.oid = c.relnamespace
			where n.nspname = any(?) and c.relkind in ('r', 'p', 'v', 'm', 'f') and not c.relispartition
			      and has_schema_privilege(n.oid, 'usage') and has_any_column_privilege(c.oid, 'select')
			order by n.nspname, c.relname
			""";
	/** Columns the role may not read are left out. */
	private static final String COLUMNS = """
			select a.attrelid, a.attname, format_type(a.atttypid, a.atttypmod) as type, not a.attnotnull as nullable,
			       col_description(a.attrelid, a.attnum) as description
			from pg_attribute a
			where a.attrelid = any(?) and a.attnum > 0 and not a.attisdropped
			      and has_column_privilege(a.attrelid, a.attnum, 'select')
			order by a.attrelid, a.attnum
			""";
	private static final String KEYS = """
			select k.conrelid, k.contype, rn.nspname || '.' || r.relname as referenced,
			       array(select a.attname::text from unnest(k.conkey) with ordinality u(n, i)
			             join pg_attribute a on a.attrelid = k.conrelid and a.attnum = u.n order by u.i) as columns,
			       array(select a.attname::text from unnest(k.confkey) with ordinality u(n, i)
			             join pg_attribute a on a.attrelid = k.confrelid and a.attnum = u.n order by u.i) as referenced_columns
			from pg_constraint k left join pg_class r on r.oid = k.confrelid
			     left join pg_namespace rn on rn.oid = r.relnamespace
			where k.conrelid = any(?) and k.contype in ('p', 'f')
			order by k.conrelid, k.conname
			""";
	private static final String INDEXES = """
			select indrelid, pg_get_indexdef(indexrelid) as definition from pg_index where indrelid = any(?)
			order by indrelid, indexrelid
			""";

	@Override
	public Catalog enrich(Catalog catalog, Connection connection) throws SQLException {
		Map<Long, List<CatalogColumn>> columns = new LinkedHashMap<>();
		Map<Long, List<String>> primaryKeys = new LinkedHashMap<>();
		Map<Long, List<ForeignKey>> foreignKeys = new LinkedHashMap<>();
		Map<Long, List<String>> indexes = new LinkedHashMap<>();
		List<CatalogTable> tables = new ArrayList<>();
		Array schemas = connection.createArrayOf("text", catalog.schemas().toArray());
		List<Long> ids = new ArrayList<>();
		query(connection, TABLES, schemas, row -> ids.add(row.getLong("oid")));
		Array oids = connection.createArrayOf("oid", ids.toArray());
		query(connection, COLUMNS, oids, row -> add(columns, row.getLong("attrelid"),
				new CatalogColumn(row.getString("attname"), row.getString("type"), row.getBoolean("nullable"),
						row.getString("description"), List.of(), null, List.of(), false)));
		query(connection, KEYS, oids, row -> {
			long table = row.getLong("conrelid");
			if (row.getString("contype").equals("p")) {
				primaryKeys.put(table, strings(row, "columns"));
			} else {
				add(foreignKeys, table, new ForeignKey(strings(row, "columns"), row.getString("referenced"),
						strings(row, "referenced_columns")));
			}
		});
		query(connection, INDEXES, oids, row -> add(indexes, row.getLong("indrelid"), row.getString("definition")));
		query(connection, TABLES, schemas, row -> {
			long id = row.getLong("oid");
			tables.add(new CatalogTable(row.getString("nspname"), row.getString("relname"), row.getString("kind"),
					row.getString("description"), List.of(), null, columns.getOrDefault(id, List.of()),
					primaryKeys.getOrDefault(id, List.of()), foreignKeys.getOrDefault(id, List.of()),
					indexes.getOrDefault(id, List.of())));
		});
		return catalog.withTables(tables);
	}

	private static <V> void add(Map<Long, List<V>> map, long key, V value) {
		map.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
	}

	private static List<String> strings(ResultSet row, String column) throws SQLException {
		return List.of((String[]) row.getArray(column).getArray());
	}

	private static void query(Connection connection, String sql, Array parameter, RowReader reader) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			statement.setArray(1, parameter);
			try (ResultSet rows = statement.executeQuery()) {
				while (rows.next()) {
					reader.read(rows);
				}
			}
		}
	}

	private interface RowReader {
		void read(ResultSet row) throws SQLException;
	}
}
