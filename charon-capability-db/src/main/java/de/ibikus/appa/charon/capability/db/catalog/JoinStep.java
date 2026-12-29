package de.ibikus.appa.charon.capability.db.catalog;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.capability.db.catalog.CatalogTable.ForeignKey;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable.Join;

/** Step 4: turns references into join conditions, visible from both tables. */
public final class JoinStep implements EnrichmentStep {

	private static final Logger log = LoggerFactory.getLogger(JoinStep.class);

	@Override
	public Catalog enrich(Catalog catalog, Connection connection) {
		Map<String, List<Join>> joins = new HashMap<>();
		for (CatalogTable table : catalog.tables()) {
			for (ForeignKey reference : table.foreignKeys()) {
				CatalogTable other = catalog.find(reference.references()).orElse(null);
				if (other == null) {
					// The client cannot read the other table
					continue;
				}
				if (!exists(table, reference.columns()) || !exists(other, reference.referencedColumns())
						|| reference.columns().size() != reference.referencedColumns().size()) {
					log.warn("A join between {} and {} names unknown columns", table.qualifiedName(), other.qualifiedName());
					continue;
				}
				String condition = IntStream.range(0, reference.columns().size())
						.mapToObj(i -> table.name() + "." + reference.columns().get(i) + " = " + other.name() + "."
								+ reference.referencedColumns().get(i))
						.collect(Collectors.joining(" AND "));
				add(joins, table, other, condition);
				if (!other.qualifiedName().equals(table.qualifiedName())) {
					add(joins, other, table, condition);
				}
			}
		}
		return catalog.withTables(catalog.tables().stream()
				.map(table -> table.withJoins(joins.getOrDefault(table.qualifiedName(), List.of()))).toList());
	}

	private static boolean exists(CatalogTable table, List<String> columns) {
		return columns.stream().allMatch(column -> table.column(column).isPresent());
	}

	private static void add(Map<String, List<Join>> joins, CatalogTable from, CatalogTable to, String condition) {
		joins.computeIfAbsent(from.qualifiedName(), name -> new ArrayList<>()).add(new Join(to.qualifiedName(), condition));
	}
}
