package de.ibikus.appa.charon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import de.ibikus.appa.charon.config.SandboxProperties;

@SpringBootApplication
@EnableConfigurationProperties(SandboxProperties.class)
public class CharonApplication {

	public static void main(String[] args) {
		SpringApplication.run(CharonApplication.class, args);
	}

}
