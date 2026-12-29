package de.ibikus.appa.charon.capability.db.catalog;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Adds one kind of knowledge to the catalog. The steps are beans and run in their {@code @Order}; each gets the result
 * of the one before. A new source of knowledge is a new step.
 */
@FunctionalInterface
public interface EnrichmentStep {

	/** @param connection in a read-only transaction, which the step neither ends nor closes */
	Catalog enrich(Catalog catalog, Connection connection) throws SQLException;
}
