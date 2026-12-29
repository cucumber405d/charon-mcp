package de.ibikus.appa.charon.capability.db.catalog;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.capability.db.catalog.CatalogTable.ForeignKey;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Step 2: the meaning of the data from YAML files, one per schema, and the classification of personal data.
 * <p>
 * Masking depends on this step, so mistakes are not forgiven: an unknown property, or personal data declared for a
 * column that does not exist in its table, makes the catalog invalid.
 */
public final class BusinessStep implements EnrichmentStep {

	private static final Logger log = LoggerFactory.getLogger(BusinessStep.class);

	/** The content of one file. */
	record SchemaFile(String schema, Map<String, TableEntry> tables) {
	}

	/** @param joins references that the database does not know, for example those of a view */
	record TableEntry(String description, List<String> synonyms, String owner, Map<String, ColumnEntry> columns,
			List<ForeignKey> joins) {
	}

	/** @param pii {@code null} leaves the decision to the pattern for column names */
	record ColumnEntry(String description, List<String> synonyms, String unit, List<String> values, Boolean pii) {
	}

	private final List<SchemaFile> files;
	private final Pattern piiNames;

	/**
	 * @param directory {@code null} if there are no files
	 * @param piiNames  names of columns that contain personal data unless a file says {@code pii: false}
	 */
	public BusinessStep(Path directory, Pattern piiNames) {
		this.files = directory == null ? List.of() : read(directory);
		this.piiNames = piiNames;
	}

	private static List<SchemaFile> read(Path directory) {
		YAMLMapper mapper = YAMLMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
				.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
		List<SchemaFile> files = new ArrayList<>();
		try (DirectoryStream<Path> paths = Files.newDirectoryStream(directory, "*.{yaml,yml}")) {
			for (Path path : paths) {
				try {
					SchemaFile file = mapper.readValue(Files.readAllBytes(path), SchemaFile.class);
					if (file == null || file.schema() == null || file.tables() == null) {
						throw new InvalidCatalogException("'schema' or 'tables' is missing in " + path);
					}
					files.add(file);
				} catch (JacksonException e) {
					throw new InvalidCatalogException("Cannot read the catalog file " + path, e);
				}
			}
		} catch (IOException e) {
			throw new InvalidCatalogException("Cannot read the catalog directory " + directory, e);
		}
		return files;
	}

	@Override
	public Catalog enrich(Catalog catalog, Connection connection) {
		for (SchemaFile file : files) {
			file.tables().keySet().stream().filter(name -> catalog.find(file.schema(), name).isEmpty())
					.forEach(name -> log.warn("The catalog describes {}.{}, which the server cannot read", file.schema(), name));
		}
		return catalog.withTables(catalog.tables().stream().map(this::enrich).toList());
	}

	private CatalogTable enrich(CatalogTable table) {
		TableEntry entry = files.stream().filter(file -> file.schema().equals(table.schema()))
				.map(file -> file.tables().get(table.name())).filter(found -> found != null).findFirst()
				.orElse(new TableEntry(null, null, null, null, null));
		Map<String, ColumnEntry> columns = entry.columns() == null ? Map.of() : entry.columns();
		checkNames(table, columns);
		List<ForeignKey> references = new ArrayList<>(table.foreignKeys());
		references.addAll(list(entry.joins()));
		return table.withMeaning(or(entry.description(), table.description()), list(entry.synonyms()), entry.owner())
				.withColumns(table.columns().stream().map(column -> enrich(column, columns.get(column.name()))).toList())
				.withForeignKeys(references);
	}

	/** A renamed column would otherwise silently lose its mask. */
	private static void checkNames(CatalogTable table, Map<String, ColumnEntry> columns) {
		for (String name : new TreeSet<>(columns.keySet())) {
			if (table.column(name).isPresent()) {
				continue;
			}
			ColumnEntry entry = columns.get(name);
			if (entry != null && Boolean.TRUE.equals(entry.pii())) {
				throw new InvalidCatalogException("The catalog declares personal data in the column " + name + " of "
						+ table.qualifiedName() + ", which does not exist or cannot be read");
			}
			log.warn("The catalog describes the unknown column {} of {}", name, table.qualifiedName());
		}
	}

	private CatalogColumn enrich(CatalogColumn column, ColumnEntry entry) {
		boolean piiByName = piiNames.matcher(column.name()).matches();
		if (entry == null) {
			return column.withPii(piiByName);
		}
		return new CatalogColumn(column.name(), column.type(), column.nullable(),
				or(entry.description(), column.description()), list(entry.synonyms()), entry.unit(), list(entry.values()),
				entry.pii() == null ? piiByName : entry.pii(), column.statistics());
	}

	private static String or(String first, String second) {
		return first == null ? second : first;
	}

	private static <T> List<T> list(List<T> values) {
		return values == null ? List.of() : values;
	}
}
