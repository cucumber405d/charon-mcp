package de.ibikus.appa.charon.capability.db.catalog;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs the enrichment steps and keeps the result until the structure of the database changes,
 * but not longer than an hour, because statistics and samples age. */
public final class CatalogBuilder {

	private static final Logger log = LoggerFactory.getLogger(CatalogBuilder.class);

	/** {@code xmin} changes with every DDL statement and every GRANT, but not with ANALYZE or VACUUM. */
	private static final String FINGERPRINT = """
			with t as (select c.oid, c.xmin::text as version from pg_class c join pg_namespace n on n.oid = c.relnamespace
			           where n.nspname = any(?))
			select md5(coalesce(string_agg(entry, ',' order by entry), '')) from (
			  select 't' || oid || ':' || version as entry from t
			  union all select 'a' || a.attrelid || ':' || a.attnum || ':' || a.xmin::text
			            from pg_attribute a join t on t.oid = a.attrelid
			  union all select 'k' || k.oid || ':' || k.xmin::text from pg_constraint k join t on t.oid = k.conrelid
			  union all select 'd' || d.objoid || ':' || d.objsubid || ':' || d.xmin::text
			            from pg_description d join t on t.oid = d.objoid) entries
			""";

	private static final Duration MAX_AGE = Duration.ofHours(1);

	private record Cached(String fingerprint, Catalog catalog, long createdAt) {
	}

	private final List<String> schemas;
	private final List<EnrichmentStep> steps;
	private volatile Cached cached;

	/** @param steps in the order in which they run */
	public CatalogBuilder(List<String> schemas, List<EnrichmentStep> steps) {
		this.schemas = List.copyOf(schemas);
		this.steps = List.copyOf(steps);
	}

	/** @throws InvalidCatalogException if the YAML files do not fit the database */
	public Catalog current(Connection connection) throws SQLException {
		String fingerprint = fingerprint(connection);
		Cached last = cached;
		if (last != null && last.fingerprint().equals(fingerprint)
				&& System.nanoTime() - last.createdAt() < MAX_AGE.toNanos()) {
			return last.catalog();
		}
		Catalog catalog = new Catalog(schemas, List.of());
		for (EnrichmentStep step : steps) {
			catalog = step.enrich(catalog, connection);
		}
		log.info("The catalog has {} tables", catalog.tables().size());
		cached = new Cached(fingerprint, catalog, System.nanoTime());
		return catalog;
	}

	private String fingerprint(Connection connection) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(FINGERPRINT)) {
			statement.setArray(1, connection.createArrayOf("text", schemas.toArray()));
			try (ResultSet row = statement.executeQuery()) {
				row.next();
				return row.getString(1);
			}
		}
	}
}
