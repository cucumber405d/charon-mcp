package de.ibikus.appa.charon.capability.db;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.completion.CompletionRequest;
import de.ibikus.appa.charon.capability.db.catalog.Catalog;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;

/** Suggests schemas and tables for the resource templates and the prompt {@code db.explain_table}. */
final class DbCompletion implements CompletionProvider {

	private final Database database;

	DbCompletion(Database database) {
		this.database = database;
	}

	@Override
	public Set<String> requiredScopes() {
		return Set.of(DbTool.READ_SCOPE);
	}

	@Override
	public List<String> complete(CompletionRequest request) {
		boolean isOurs = switch (request.reference()) {
		case CompletionRequest.Prompt prompt -> prompt.name().equals(DbPrompts.EXPLAIN_TABLE);
		case CompletionRequest.ResourceTemplate template -> template.uriTemplate().startsWith(DbUris.PREFIX);
		};
		if (!isOurs) {
			return List.of();
		}
		try {
			return candidates(database.catalog(), request)
					.filter(name -> name.regionMatches(true, 0, request.value(), 0, request.value().length())).sorted()
					.distinct().toList();
		} catch (DbException e) {
			return List.of();
		}
	}

	private static Stream<String> candidates(Catalog catalog, CompletionRequest request) {
		if (request.argument().equals("schema")) {
			return catalog.schemas().stream();
		}
		if (request.reference() instanceof CompletionRequest.Prompt) {
			return catalog.tables().stream().map(CatalogTable::qualifiedName);
		}
		String schema = request.context().get("schema");
		return catalog.tables().stream().filter(table -> schema == null || table.schema().equals(schema))
				.map(CatalogTable::name);
	}
}
