package de.ibikus.appa.charon.capability.db.catalog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds tables by the words people use. Names and synonyms count more than descriptions, and words that share a long
 * beginning match, so that "orders" finds "order" and other endings do no harm in any language.
 */
public final class CatalogSearch {

	private static final Pattern NO_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
	private static final int MIN_WORD = 3;
	private static final int NAME = 10;
	private static final int COLUMN = 4;
	private static final int DESCRIPTION = 2;

	/** @param columns names of the columns that fit the question */
	public record Hit(CatalogTable table, List<String> columns, int score) {
	}

	private CatalogSearch() {
	}

	/** @return the tables that fit at least one word, best first */
	public static List<Hit> search(Catalog catalog, String question) {
		List<String> wanted = words(question).distinct().toList();
		return catalog.tables().stream().map(table -> rate(table, wanted)).filter(hit -> hit.score() > 0)
				.sorted(Comparator.comparingInt(Hit::score).reversed().thenComparing(hit -> hit.table().qualifiedName()))
				.toList();
	}

	private static Hit rate(CatalogTable table, List<String> wanted) {
		int score = count(wanted, Stream.concat(Stream.of(table.name()), table.synonyms().stream())) * NAME
				+ count(wanted, Stream.ofNullable(table.description())) * DESCRIPTION;
		List<String> columns = new ArrayList<>();
		for (CatalogColumn column : table.columns()) {
			int fit = count(wanted, Stream.of(List.of(column.name()), column.synonyms(), column.allowedValues())
					.flatMap(List::stream)) * COLUMN + count(wanted, Stream.ofNullable(column.description())) * DESCRIPTION;
			if (fit > 0) {
				columns.add(column.name());
				score += fit;
			}
		}
		return new Hit(table, List.copyOf(columns), score);
	}

	/** Number of wanted words that occur in the texts. */
	private static int count(List<String> wanted, Stream<String> texts) {
		List<String> present = texts.flatMap(CatalogSearch::words).toList();
		return (int) wanted.stream().filter(word -> present.stream().anyMatch(other -> isSame(word, other))).count();
	}

	private static Stream<String> words(String text) {
		return NO_WORD.splitAsStream(text.toLowerCase(Locale.ROOT)).filter(word -> word.length() >= MIN_WORD);
	}

	private static boolean isSame(String a, String b) {
		int common = 0;
		while (common < Math.min(a.length(), b.length()) && a.charAt(common) == b.charAt(common)) {
			common++;
		}
		// Up to two different letters at the end, and never more than a third of the word
		int longer = Math.max(a.length(), b.length());
		return common == longer || common >= MIN_WORD && longer - common <= 2 && common * 3 >= longer * 2;
	}
}
