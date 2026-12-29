package de.ibikus.appa.charon.capability.db;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.capability.db.catalog.CatalogSearch;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code db.search_catalog}. */
final class SearchCatalogTool extends DbTool<SearchCatalogTool.Input, SearchCatalogTool.Output> {

	private static final int MAX_RESULTS = 20;

	record Input(
			@NotBlank @Size(max = 500) @JsonPropertyDescription("Words or a question, e.g. 'revenue per customer'") String query) {
	}

	/** @param columns the columns that fit */
	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	record Match(String table, String uri, String description, List<String> columns) {
	}

	record Output(List<Match> matches) {
	}

	SearchCatalogTool(Database database) {
		super(database, "db.search_catalog", "Search catalog",
				"Finds the tables for a topic by names, synonyms and descriptions, best first. It does not search the data.",
				Input.class, Output.class);
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		return ToolResult.of(new Output(CatalogSearch.search(database.catalog(), input.query()).stream().limit(MAX_RESULTS)
				.map(hit -> new Match(hit.table().qualifiedName(), DbUris.toUri(hit.table().schema(), hit.table().name()),
						hit.table().description(), hit.columns()))
				.toList()));
	}
}
