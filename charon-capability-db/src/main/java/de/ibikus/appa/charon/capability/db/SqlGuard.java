package de.ibikus.appa.charon.capability.db;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import de.ibikus.appa.charon.capability.db.catalog.Catalog;
import de.ibikus.appa.charon.capability.db.catalog.CatalogColumn;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.AnalyticExpression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.parser.Node;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.AllTableColumns;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.ParenthesedFromItem;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.WithItem;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.update.UpdateSet;

/**
 * Turns a statement of a client into one that is safe to run, or refuses it.
 * <ol>
 * <li>Syntax that this parser and PostgreSQL could read differently is refused: comments, {@code E''} and
 * {@code $$} strings.</li>
 * <li>There must be exactly one {@code SELECT}. Every element of it must be of a known kind and every function on a
 * list; what is unknown is refused, not ignored.</li>
 * <li>Every table must be in the catalog. It gets its schema, and one with personal data is replaced by a subquery
 * that delivers masked values. So the values cannot leave through an expression, an alias, a condition or a whole
 * row: no part of the statement ever sees them.</li>
 * </ol>
 * {@link #checkWrite} does the same for one {@code INSERT}, {@code UPDATE} or {@code DELETE}. The changed table cannot be
 * replaced by a subquery, so there the statement must not read its personal data at all; it may set new values.
 * <p>
 * The database gets the statement as written by the parser, never the text of the client. {@link Database} adds a
 * read-only transaction with an empty search path: a table that this class overlooked would not be found.
 */
final class SqlGuard {

	private static final String MASK = "***";
	private static final int MAX_LENGTH = 20_000;

	/** Kinds of syntax elements; classes of the parser by their simple name. */
	private static final Set<String> ELEMENTS = Set.of("PlainSelect", "ParenthesedSelect", "SetOperationList", "UnionOp",
			"IntersectOp", "ExceptOp", "Values", "WithItem", "SelectItem", "Alias", "AliasColumn", "AllColumns",
			"AllTableColumns", "Distinct", "Table", "Column", "Join", "ParenthesedFromItem", "LateralSubSelect",
			"TableFunction", "GroupByElement", "OrderByElement", "OrderByClause", "Limit", "Offset", "Fetch", "AllValue",
			"Function", "AnalyticExpression", "WindowDefinition", "WindowElement", "WindowOffset", "WindowRange",
			"PartitionByClause", "FilterOverImpl", "ExpressionList", "ParenthesedExpressionList", "NamedExpressionList",
			"RowConstructor", "RowGetExpression", "Parenthesis", "CaseExpression", "WhenClause", "CastExpression",
			"ColDataType", "ExtractExpression", "TrimFunction", "IntervalExpression", "DateTimeLiteralExpression",
			"TimeKeyExpression", "TimezoneExpression", "CollateExpression", "StringValue", "LongValue", "DoubleValue",
			"BooleanValue", "NullValue", "JdbcParameter", "SignedExpression", "NotExpression", "AndExpression",
			"OrExpression", "Addition", "Subtraction", "Multiplication", "Division", "Modulo", "Concat", "EqualsTo",
			"NotEqualsTo", "GreaterThan", "GreaterThanEquals", "MinorThan", "MinorThanEquals", "Between", "InExpression",
			"ExistsExpression", "AnyComparisonExpression", "IsNullExpression", "IsBooleanExpression",
			"IsDistinctExpression", "LikeExpression", "SimilarToExpression", "RegExpMatchOperator", "ArrayConstructor",
			"ArrayExpression", "RangeExpression", "JsonExpression", "JsonOperator", "DoubleAnd", "Contains", "ContainedBy");

	/**
	 * Not here on purpose: functions that run SQL given as text ({@code query_to_xml}), change settings
	 * ({@code set_config}), read files, wait, take locks, or build huge strings ({@code repeat}, {@code lpad},
	 * {@code format}).
	 */
	private static final Set<String> FUNCTIONS = Set.of(
			// aggregates
			"count", "sum", "avg", "min", "max", "bool_and", "bool_or", "every", "string_agg", "array_agg", "json_agg",
			"jsonb_agg", "stddev", "stddev_pop", "stddev_samp", "variance", "var_pop", "var_samp", "corr", "mode",
			"percentile_cont", "percentile_disc", "grouping", "rollup", "cube",
			// windows
			"row_number", "rank", "dense_rank", "percent_rank", "cume_dist", "ntile", "lag", "lead", "first_value",
			"last_value", "nth_value",
			// values
			"coalesce", "nullif", "greatest", "least", "any", "some", "all", "row",
			// numbers
			"abs", "ceil", "ceiling", "floor", "round", "trunc", "mod", "power", "sqrt", "exp", "ln", "log", "sign",
			"width_bucket", "random",
			// text
			"lower", "upper", "initcap", "length", "char_length", "substring", "substr", "left", "right", "trim", "btrim",
			"ltrim", "rtrim", "replace", "translate", "position", "strpos", "split_part", "concat", "concat_ws", "reverse",
			"starts_with", "regexp_replace", "regexp_count", "regexp_like", "regexp_substr", "to_char", "to_number", "md5",
			// time
			"now", "date", "date_trunc", "date_part", "date_bin", "age", "to_date", "to_timestamp", "make_date",
			"make_interval", "extract", "isfinite", "justify_days", "justify_hours", "justify_interval",
			// arrays and JSON
			"unnest", "array_length", "cardinality", "array_position", "array_to_string", "string_to_array",
			"generate_series", "to_json", "to_jsonb", "row_to_json", "json_build_object", "jsonb_build_object",
			"jsonb_array_elements", "jsonb_array_elements_text", "jsonb_array_length", "jsonb_each", "jsonb_each_text",
			"jsonb_extract_path_text", "jsonb_object_keys", "jsonb_typeof");

	private static final Set<Class<?>> WRITES = Set.of(Insert.class, Update.class, Delete.class);

	private SqlGuard() {
	}

	/** @throws SqlRefusedException if the statement is not allowed */
	static String check(String sql, Catalog catalog) {
		Statement statement = parse(sql);
		if (!(statement instanceof Select)) {
			throw new SqlRefusedException("Only SELECT is allowed");
		}
		new Check(catalog, null).run(statement);
		return statement.toString();
	}

	/** @throws SqlRefusedException if the statement is not allowed */
	static String checkWrite(String sql, Catalog catalog) {
		Statement statement = parse(sql);
		if (!WRITES.contains(statement.getClass())) {
			throw new SqlRefusedException("Only INSERT, UPDATE and DELETE are allowed");
		}
		new Check(catalog, statement).run(statement);
		return statement.toString();
	}

	/** All rows of a table, personal data masked. */
	static String selectAll(CatalogTable table) {
		return "SELECT * FROM " + new MaskedTable(table, null);
	}

	/**
	 * Refuses everything that could make the parser and PostgreSQL disagree on where a string begins and ends.
	 * Afterwards {@code '} and {@code "} are the only quotes, and doubling them the only way to escape.
	 */
	private static void checkText(String sql) {
		if (sql.length() > MAX_LENGTH) {
			throw new SqlRefusedException("The statement is longer than " + MAX_LENGTH + " characters");
		}
		char quote = 0;
		for (int i = 0; i < sql.length(); i++) {
			char c = sql.charAt(i);
			char next = i + 1 < sql.length() ? sql.charAt(i + 1) : 0;
			if (c == 0) {
				throw new SqlRefusedException("The statement contains a NUL character");
			}
			if (quote != 0) {
				if (c == quote) {
					quote = 0;
				}
			} else if (c == '\'' || c == '"') {
				char before = i == 0 ? ' ' : sql.charAt(i - 1);
				if (before == '&' || c == '\'' && (Character.isLetterOrDigit(before) || before == '_')) {
					throw new SqlRefusedException("Strings with a prefix such as E'…' are not allowed");
				}
				quote = c;
			} else if (c == '-' && next == '-' || c == '/' && (next == '*' || next == '/')) {
				throw new SqlRefusedException("Comments are not allowed");
			} else if (c == '$' || c == '`' || c == '\\') {
				throw new SqlRefusedException("The character " + c + " is allowed only inside quotes");
			}
		}
	}

	private static Statement parse(String sql) {
		checkText(sql);
		Statements statements;
		try {
			statements = CCJSqlParserUtil.parseStatements(sql, parser -> parser.withBackslashEscapeCharacter(false)
					.withSquareBracketQuotation(false).withUnsupportedStatements(false).withErrorRecovery(false));
		} catch (JSQLParserException e) {
			String reason = String.valueOf(e.getMessage()).lines().findFirst().orElse("");
			throw new SqlRefusedException("The statement cannot be read: " + reason.replaceFirst("^[\\w.]+Exception: ", ""));
		}
		if (statements == null || statements.size() != 1) {
			throw new SqlRefusedException("Exactly one statement is allowed");
		}
		return statements.get(0);
	}

	/** The name as PostgreSQL sees it: without quotes, or in lower case. */
	private static String name(String identifier) {
		return identifier.startsWith("\"") ? identifier.substring(1, identifier.length() - 1)
				: identifier.toLowerCase(Locale.ROOT);
	}

	private static String quote(String name) {
		return '"' + name.replace("\"", "\"\"") + '"';
	}

	private static final class Check {

		private final Catalog catalog;
		private final Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		private final Set<String> commonTables = new HashSet<>();
		/** The statement that writes, {@code null} for a query. */
		private final Statement write;
		/** Names that must not be read: columns with personal data of the changed table, and its rows as a whole. */
		private final Set<String> unreadable = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		/** Columns that get a new value. */
		private final Set<Object> assigned = Collections.newSetFromMap(new IdentityHashMap<>());

		Check(Catalog catalog, Statement write) {
			this.catalog = catalog;
			this.write = write;
		}

		void run(Statement statement) {
			// First all names of WITH, because a table is told apart from them
			visit(statement, null, node -> {
				if (node instanceof WithItem<?> item) {
					String name = name(item.getAlias().getName());
					if (name.startsWith("pg_")) {
						throw new SqlRefusedException("A name in WITH must not start with pg_: " + name);
					}
					commonTables.add(name);
				}
			});
			visited.clear();
			visit(statement, null, node -> {
				checkReading(node);
				replaceTables(node);
				checkFunction(node);
			});
		}

		/**
		 * Visits every object the parser has created, by reflection: the visitors of the library leave out some
		 * elements without saying so, and here an overlooked element would be a hole.
		 */
		private void visit(Object value, Object parent, Consumer<Object> action) {
			if (value == null || value instanceof Node || value instanceof Enum || value instanceof MaskedTable) {
				return;
			}
			if (value instanceof Collection<?> values && !isElement(value)) {
				values.forEach(entry -> visit(entry, parent, action));
				return;
			}
			if (value instanceof Object[] values) {
				List.of(values).forEach(entry -> visit(entry, parent, action));
				return;
			}
			if (!isElement(value) || !visited.add(value)) {
				return;
			}
			boolean writes = write != null && (value == write || parent == write && value instanceof UpdateSet);
			if (!writes && !ELEMENTS.contains(value.getClass().getSimpleName())) {
				throw new SqlRefusedException("Not allowed in a query: " + value.getClass().getSimpleName());
			}
			if (value instanceof Table && !isTablePosition(parent)) {
				throw new SqlRefusedException("A table is not allowed here: " + value);
			}
			action.accept(value);
			if (value instanceof Collection<?> values) {
				values.forEach(entry -> visit(entry, value, action));
			}
			for (Class<?> type = value.getClass(); type != null && isElement(type); type = type.getSuperclass()) {
				for (Field field : type.getDeclaredFields()) {
					if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
						visit(read(field, value), value, action);
					}
				}
			}
		}

		private static boolean isElement(Object value) {
			return isElement(value.getClass());
		}

		private static boolean isElement(Class<?> type) {
			return type.getName().startsWith("net.sf.jsqlparser.");
		}

		/** Below FROM, or as the qualifier of a column. */
		private boolean isTablePosition(Object parent) {
			return parent != null && parent == write || parent instanceof PlainSelect || parent instanceof Join || parent instanceof ParenthesedFromItem
					|| parent instanceof Column || parent instanceof AllTableColumns;
		}

		private static Object read(Field field, Object owner) {
			try {
				field.setAccessible(true);
				return field.get(owner);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}

		private void replaceTables(Object node) {
			switch (node) {
			case Insert insert -> qualify(insert.getTable());
			case Update update -> {
				protect(qualify(update.getTable()), update.getTable());
				update.getUpdateSets().forEach(set -> assigned.addAll(set.getColumns()));
				update.setFromItem(replace(update.getFromItem()));
			}
			case Delete delete -> {
				if (notEmpty(delete.getUsingFromItemList()) || notEmpty(delete.getTables())
						|| notEmpty(delete.getJoins())) {
					throw new SqlRefusedException("USING is not allowed; use a subquery");
				}
				protect(qualify(delete.getTable()), delete.getTable());
			}
			case PlainSelect select -> {
				if (select.getIntoTables() != null && !select.getIntoTables().isEmpty()) {
					throw new SqlRefusedException("SELECT INTO is not allowed");
				}
				if (select.getForMode() != null) {
					throw new SqlRefusedException("Locking rows is not allowed");
				}
				select.setFromItem(replace(select.getFromItem()));
			}
			case Join join -> join.setFromItem(replace(join.getFromItem()));
			case ParenthesedFromItem item -> item.setFromItem(replace(item.getFromItem()));
			// schema.table.column would not find the subquery; the name of the table is enough
			case Column column when column.getTable() != null -> dropSchema(column.getTable());
			case AllTableColumns columns -> dropSchema(columns.getTable());
			default -> {
				// contains no table itself
			}
			}
		}

		private static boolean notEmpty(Collection<?> values) {
			return values != null && !values.isEmpty();
		}

		/** The changed table keeps its place and gets its schema. A name of WITH does not hide it, as in PostgreSQL. */
		private CatalogTable qualify(Table target) {
			CatalogTable found = find(target);
			target.setSchemaName(quote(found.schema()));
			target.setName(quote(found.name()));
			return found;
		}

		private void protect(CatalogTable table, Table target) {
			if (table.containsPii()) {
				table.columns().stream().filter(CatalogColumn::pii).map(CatalogColumn::name).forEach(unreadable::add);
				unreadable.add(table.name());
				if (target.getAlias() != null) {
					unreadable.add(name(target.getAlias().getName()));
				}
			}
		}

		/** Compares only the names, also in subqueries: it refuses too much rather than too little. */
		private void checkReading(Object node) {
			String read = switch (node) {
			case Column column when !assigned.contains(column) -> name(column.getColumnName());
			case AllTableColumns all -> name(all.getTable().getName());
			default -> null;
			};
			if (read != null && unreadable.contains(read)) {
				throw new SqlRefusedException("Personal data of the changed table cannot be read: " + read);
			}
		}

		private static void dropSchema(Table qualifier) {
			if (qualifier.getNameParts().size() > 1) {
				qualifier.setNameParts(List.of(qualifier.getName()));
			}
		}

		private FromItem replace(FromItem item) {
			if (!(item instanceof Table table)) {
				return item;
			}
			if (table.getSchemaName() == null && commonTables.contains(name(table.getName()))) {
				checkPlain(table);
				return table;
			}
			return new MaskedTable(find(table), table.getAlias());
		}

		private static void checkPlain(Table table) {
			String alias = table.getAlias() == null ? "" : table.getAlias().toString();
			if (!table.toString().equals(table.getFullyQualifiedName() + alias)) {
				throw new SqlRefusedException("Only the name and an alias are allowed for a table: " + table);
			}
		}

		private CatalogTable find(Table table) {
			checkPlain(table);
			String schema = table.getSchemaName() == null ? null : name(table.getSchemaName());
			return Optional.of(name(table.getName())).filter(_ -> table.getNameParts().size() <= 2)
					.flatMap(name -> catalog.find(schema, name)).orElseThrow(
							() -> new SqlRefusedException("Unknown table: " + table.getFullyQualifiedName()));
		}

		private void checkFunction(Object node) {
			String function = switch (node) {
			case Function call -> call.getName();
			case AnalyticExpression call -> call.getName();
			default -> null;
			};
			if (function == null) {
				return;
			}
			String name = function.toLowerCase(Locale.ROOT);
			if (name.startsWith("pg_catalog.")) {
				name = name.substring("pg_catalog.".length());
			}
			if (!FUNCTIONS.contains(name)) {
				throw new SqlRefusedException("The function " + function + " is not allowed");
			}
		}
	}

	/** Writes a table of the catalog; one with personal data as a subquery that delivers masked values. */
	private static final class MaskedTable extends ParenthesedSelect {

		private static final long serialVersionUID = 1L;

		private final String sql;

		MaskedTable(CatalogTable table, Alias alias) {
			String from = quote(table.schema()) + "." + quote(table.name());
			String name = alias == null ? " AS " + quote(table.name()) : alias.toString();
			this.sql = (table.containsPii()
					? "(SELECT " + table.columns().stream().map(MaskedTable::column).collect(Collectors.joining(", "))
							+ " FROM " + from + ")"
					: from) + name;
		}

		private static String column(CatalogColumn column) {
			String name = quote(column.name());
			if (!column.pii()) {
				return name;
			}
			boolean text = column.type().equals("text") || column.type().startsWith("character varying");
			return (text ? "CASE WHEN " + name + " IS NOT NULL THEN '" + MASK + "' END" : "NULL::" + column.type()) + " AS "
					+ name;
		}

		@Override
		public String toString() {
			return sql;
		}

		@Override
		public StringBuilder appendTo(StringBuilder builder) {
			return builder.append(sql);
		}
	}
}
