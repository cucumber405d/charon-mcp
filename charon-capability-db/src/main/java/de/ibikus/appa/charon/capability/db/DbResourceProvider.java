package de.ibikus.appa.charon.capability.db;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.resource.ResourceTemplate;
import de.ibikus.appa.charon.capability.db.catalog.Catalog;
import de.ibikus.appa.charon.capability.db.catalog.CatalogMarkdown;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;
import tools.jackson.databind.json.JsonMapper;

/** The catalog as resources, each as Markdown and as JSON. */
final class DbResourceProvider implements ResourceProvider {

	private static final Logger log = LoggerFactory.getLogger(DbResourceProvider.class);
	private static final String MARKDOWN = "text/markdown";
	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final Database database;

	DbResourceProvider(Database database) {
		this.database = database;
	}

	@Override
	public String uriPrefix() {
		return DbUris.PREFIX;
	}

	@Override
	public Set<String> requiredScopes() {
		return Set.of(DbTool.READ_SCOPE);
	}

	@Override
	public List<ResourceDescriptor> list() {
		Catalog catalog;
		try {
			catalog = database.catalog();
		} catch (DbException e) {
			// The resources of the other capabilities must remain visible
			log.warn("The tables are missing in resources/list: {}", e.getMessage());
			return List.of();
		}
		List<ResourceDescriptor> resources = new ArrayList<>();
		catalog.schemas().forEach(schema -> resources.add(
				new ResourceDescriptor(DbUris.toUri(schema), schema, null, "Tables of the schema " + schema, MARKDOWN, null)));
		catalog.tables().forEach(table -> resources.add(new ResourceDescriptor(DbUris.toUri(table.schema(), table.name()),
				table.qualifiedName(), null, table.description(), MARKDOWN, null)));
		return resources;
	}

	@Override
	public List<ResourceTemplate> templates() {
		return List.of(
				new ResourceTemplate(DbUris.SCHEMA_TEMPLATE, "schema", "Database schema", "The tables of a schema", MARKDOWN),
				new ResourceTemplate(DbUris.TABLE_TEMPLATE, "table", "Database table",
						"Structure and meaning of a table or view", MARKDOWN));
	}

	@Override
	public List<ResourceContents> read(String uri) {
		List<String> names = DbUris.toNames(uri);
		Catalog catalog = catalog();
		if (names.size() == 2) {
			CatalogTable table = catalog.find(names.getFirst(), names.getLast())
					.orElseThrow(() -> McpException.resourceNotFound(uri));
			return contents(uri, CatalogMarkdown.table(table), table);
		}
		if (!catalog.schemas().contains(names.getFirst())) {
			throw McpException.resourceNotFound(uri);
		}
		List<CatalogTable> tables = catalog.tables().stream().filter(table -> table.schema().equals(names.getFirst()))
				.toList();
		return contents(uri, CatalogMarkdown.overview(tables), tables.stream().map(ListTablesTool.Table::of).toList());
	}

	private Catalog catalog() {
		try {
			return database.catalog();
		} catch (DbException e) {
			throw new McpException(McpException.INTERNAL_ERROR, e.getMessage());
		}
	}

	private static List<ResourceContents> contents(String uri, String markdown, Object value) {
		return List.of(ResourceContents.text(uri, MARKDOWN, markdown),
				ResourceContents.text(uri, "application/json", MAPPER.writeValueAsString(value)));
	}
}
