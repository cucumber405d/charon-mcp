package de.ibikus.appa.charon.capability.db;

import java.util.regex.Pattern;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.capability.db.catalog.BusinessStep;
import de.ibikus.appa.charon.capability.db.catalog.CatalogBuilder;
import de.ibikus.appa.charon.capability.db.catalog.EnrichmentStep;
import de.ibikus.appa.charon.capability.db.catalog.StructureStep;

/** Adds the database capability if {@code charon.capabilities.db.enabled=true}. */
@AutoConfiguration(beforeName = "de.ibikus.appa.charon.autoconfigure.CharonMcpAutoConfiguration")
@ConditionalOnProperty(name = "charon.capabilities.db.enabled", havingValue = "true")
@EnableConfigurationProperties(DbProperties.class)
public class DbAutoConfiguration {

	@Bean
	@Order(100)
	EnrichmentStep dbStructureStep() {
		return new StructureStep();
	}

	@Bean
	@Order(200)
	EnrichmentStep dbBusinessStep(DbProperties properties) {
		return new BusinessStep(properties.catalogDirectory(), Pattern.compile(properties.piiPattern()));
	}

	@Bean
	Database database(DbProperties properties, ObjectProvider<EnrichmentStep> steps) {
		return new Database(properties, new CatalogBuilder(properties.schemas(), steps.orderedStream().toList()));
	}

	@Bean
	McpTool<?, ?> dbListSchemas(Database database) {
		return new ListSchemasTool(database);
	}

	@Bean
	McpTool<?, ?> dbListTables(Database database) {
		return new ListTablesTool(database);
	}

	@Bean
	McpTool<?, ?> dbDescribeTable(Database database) {
		return new DescribeTableTool(database);
	}

	@Bean
	McpTool<?, ?> dbQuery(Database database, DbProperties properties) {
		return new QueryTool(database, properties.maxRows());
	}

	@Bean
	McpTool<?, ?> dbExplain(Database database) {
		return new ExplainTool(database);
	}

	@Bean
	McpTool<?, ?> dbSampleRows(Database database) {
		return new SampleRowsTool(database);
	}
}
