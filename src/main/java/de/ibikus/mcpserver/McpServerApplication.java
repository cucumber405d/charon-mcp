package de.ibikus.mcpserver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import de.ibikus.mcpserver.config.SandboxProperties;
import de.ibikus.mcpserver.config.ToolPolicyProperties;

@SpringBootApplication
@EnableConfigurationProperties({ SandboxProperties.class, ToolPolicyProperties.class })
public class McpServerApplication {

	public static void main(String[] args) {

		System.out.println("=== STDOUT BEFORE SPRING ===");
		System.err.println("=== STDERR BEFORE SPRING ===");
		SpringApplication.run(McpServerApplication.class, args);
		System.out.println("=== STDOUT AFTER SPRING ===");
		System.err.println("=== STDERR AFTER SPRING ===");

	}

}
