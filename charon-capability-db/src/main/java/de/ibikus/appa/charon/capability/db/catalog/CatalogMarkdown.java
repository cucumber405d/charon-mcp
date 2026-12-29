package de.ibikus.appa.charon.capability.db.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** The catalog as text for people and models. */
public final class CatalogMarkdown {

	private CatalogMarkdown() {
	}

	/** One line per table. */
	public static String overview(List<CatalogTable> tables) {
		return tables.stream()
				.map(table -> "- `" + table.qualifiedName() + "` (" + table.kind() + ")"
						+ (table.description() == null ? "" : ": " + line(table.description())))
				.collect(Collectors.joining("\n"));
	}

	public static String table(CatalogTable table) {
		StringBuilder text = new StringBuilder("## ").append(table.qualifiedName()).append("\n\n");
		if (table.description() != null) {
			text.append(line(table.description())).append("\n\n");
		}
		List<String> facts = new ArrayList<>();
		facts.add("Kind: " + table.kind());
		if (!table.synonyms().isEmpty()) {
			facts.add("Also called: " + line(String.join(", ", table.synonyms())));
		}
		if (table.estimatedRows() != null) {
			facts.add("Rows: about " + table.estimatedRows());
		}
		if (!table.primaryKey().isEmpty()) {
			facts.add("Primary key: " + String.join(", ", table.primaryKey()));
		}
		table.joins().forEach(join -> facts.add("Join with " + join.table() + ": `" + join.condition() + "`"));
		facts.forEach(fact -> text.append("- ").append(fact).append('\n'));
		text.append("\n| Column | Type | Meaning |\n|---|---|---|\n");
		table.columns().forEach(column -> text.append("| ").append(cell(column.name())).append(" | ")
				.append(cell(column.type())).append(" | ").append(cell(meaning(column))).append(" |\n"));
		if (!table.samples().isEmpty()) {
			text.append("\nSample rows:\n\n");
			table.samples().forEach(row -> text.append("- ").append(line(row.toString())).append('\n'));
		}
		return text.toString();
	}

	private static String meaning(CatalogColumn column) {
		List<String> parts = new ArrayList<>();
		if (column.pii()) {
			parts.add("PERSONAL DATA, masked");
		}
		if (column.description() != null) {
			parts.add(column.description());
		}
		if (!column.synonyms().isEmpty()) {
			parts.add("also called " + String.join(", ", column.synonyms()));
		}
		if (column.unit() != null) {
			parts.add("in " + column.unit());
		}
		if (!column.allowedValues().isEmpty()) {
			parts.add("one of " + String.join(", ", column.allowedValues()));
		} else if (column.statistics() != null && !column.statistics().frequentValues().isEmpty()) {
			parts.add("often " + String.join(", ", column.statistics().frequentValues()));
		}
		if (column.nullable()) {
			parts.add("can be empty");
		}
		return String.join("; ", parts);
	}

	private static String cell(String text) {
		return line(text).replace("|", "\\|");
	}

	private static String line(String text) {
		return text.replaceAll("\\s+", " ").strip();
	}
}
