package de.ibikus.appa.charon.capability.db;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;

class DbAutoConfigurationTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(DbAutoConfiguration.class));

	@Test
	void isOffByDefault() {
		runner.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(McpTool.class)
				.doesNotHaveBean(Database.class));
	}

	@Test
	void startsWithoutTheDatabaseAndOffersOnlyReadingTools() {
		runner.withPropertyValues("charon.capabilities.db.enabled=true",
				"charon.capabilities.db.url=jdbc:postgresql://localhost:1/none").run(context -> {
					assertThat(context).hasNotFailed();
					assertThat(context.getBeansOfType(McpTool.class).values()).hasSize(7).allSatisfy(tool -> {
						assertThat(tool.descriptor().risk()).isEqualTo(RiskLevel.READ);
						assertThat(tool.descriptor().requiredScopes()).containsExactly("db:read");
					});
				});
	}

	@Test
	void writingNeedsItsOwnSwitchRoleAndScope() {
		var writing = runner.withPropertyValues("charon.capabilities.db.enabled=true",
				"charon.capabilities.db.url=jdbc:postgresql://localhost:1/none", "charon.capabilities.db.username=reader",
				"charon.capabilities.db.write.enabled=true");
		writing.withPropertyValues("charon.capabilities.db.write.username=writer").run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context.getBeansOfType(McpTool.class).values())
					.filteredOn(tool -> tool.descriptor().risk() == RiskLevel.DESTRUCTIVE).singleElement()
					.satisfies(tool -> assertThat(tool.descriptor().requiredScopes()).containsExactly("db:write"));
		});
		writing.run(context -> assertThat(context).hasFailed());
		writing.withPropertyValues("charon.capabilities.db.write.username=reader")
				.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void settingsArePrintedWithoutPasswords() {
		runner.withPropertyValues("charon.capabilities.db.enabled=true",
				"charon.capabilities.db.url=jdbc:postgresql://localhost:1/none?password=secret-url",
				"charon.capabilities.db.password=secret-read", "charon.capabilities.db.write.password=secret-write")
				.run(context -> {
					DbProperties properties = context.getBean(DbProperties.class);
					assertThat(properties.toString()).contains("enabled=true", "public").doesNotContain("secret");
					assertThat(properties.write().toString()).contains("enabled=false").doesNotContain("secret");
				});
	}

	@Test
	void otherDatabasesAreRefused() {
		runner.withPropertyValues("charon.capabilities.db.enabled=true", "charon.capabilities.db.url=jdbc:mysql://x/y")
				.run(context -> assertThat(context).hasFailed());
	}
}
