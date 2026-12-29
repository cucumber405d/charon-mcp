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
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record CatalogColumn(String name, String type, boolean nullable, String description, List<String> synonyms,
		String unit, List<String> allowedValues, boolean pii) {

	public CatalogColumn {
		synonyms = List.copyOf(synonyms);
		allowedValues = List.copyOf(allowedValues);
	}
}
