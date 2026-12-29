package de.ibikus.appa.charon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import de.ibikus.appa.charon.config.SandboxProperties;
import de.ibikus.appa.charon.config.ToolPolicyProperties;

@SpringBootApplication
@EnableConfigurationProperties({ SandboxProperties.class, ToolPolicyProperties.class })
public class CharonApplication {

	public static void main(String[] args) {

		System.out.println("=== STDOUT BEFORE SPRING ===");
		System.err.println("=== STDERR BEFORE SPRING ===");
		SpringApplication.run(CharonApplication.class, args);
		System.out.println("=== STDOUT AFTER SPRING ===");
		System.err.println("=== STDERR AFTER SPRING ===");

	}

}
