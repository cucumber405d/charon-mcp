package de.ibikus.appa.charon.capability.db.catalog;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A column.
 *
 * @param type          type in PostgreSQL, e.g. {@code numeric(10,2)}
 * @param description   {@code null} if nobody has described it
 * @param synonyms      other names people use for it
 * @param unit          unit of measurement, e.g. {@code EUR}
 * @param allowedValues the possible values, if there are few
 * @param pii           personal data: clients see only masked values
 * @param statistics    {@code null} if the database has none
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record CatalogColumn(String name, String type, boolean nullable, String description, List<String> synonyms,
		String unit, List<String> allowedValues, boolean pii, Statistics statistics) {

	/**
	 * Estimates of the database.
	 *
	 * @param nullPercent    share of rows without a value
	 * @param distinctValues number of different values
	 * @param frequentValues only for a column with few different values and without personal data
	 */
	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	public record Statistics(int nullPercent, Long distinctValues, List<String> frequentValues) {

		public Statistics {
			frequentValues = List.copyOf(frequentValues);
		}
	}

	public CatalogColumn {
		synonyms = List.copyOf(synonyms);
		allowedValues = List.copyOf(allowedValues);
	}

	/** A column of which only the structure is known. */
	public CatalogColumn(String name, String type, boolean nullable, String description) {
		this(name, type, nullable, description, List.of(), null, List.of(), false, null);
	}

	public CatalogColumn withPii(boolean newPii) {
		return new CatalogColumn(name, type, nullable, description, synonyms, unit, allowedValues, newPii, statistics);
	}

	public CatalogColumn withStatistics(Statistics newStatistics) {
		return new CatalogColumn(name, type, nullable, description, synonyms, unit, allowedValues, pii, newStatistics);
	}
}
