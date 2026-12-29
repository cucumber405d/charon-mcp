package de.ibikus.appa.charon.capability.db;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.capability.db.catalog.Catalog;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;

/** What all database tools have in common: most of them read, and need the scope {@code db:read}. */
abstract class DbTool<I, O> implements McpTool<I, O> {

	static final String READ_SCOPE = "db:read";
	static final String TABLE = "Table or view, e.g. 'workshop.customer_order'";

	protected final Database database;
	private final ToolDescriptor descriptor;
	private final Class<I> input;
	private final Class<O> output;

	DbTool(Database database, String name, String title, String description, Class<I> input, Class<O> output) {
		this(database, new ToolDescriptor(name, title, description, RiskLevel.READ).requiring(READ_SCOPE), input, output);
	}

	/** For a tool that does more than read. */
	DbTool(Database database, ToolDescriptor descriptor, Class<I> input, Class<O> output) {
		this.database = database;
		this.descriptor = descriptor;
		this.input = input;
		this.output = output;
	}

	static CatalogTable table(Catalog catalog, String name) {
		return catalog.find(name).orElseThrow(() -> new DbException("Unknown table: " + name));
	}

	@Override
	public ToolDescriptor descriptor() {
		return descriptor;
	}

	@Override
	public Class<I> inputType() {
		return input;
	}

	@Override
	public Class<O> outputType() {
		return output;
	}
}
