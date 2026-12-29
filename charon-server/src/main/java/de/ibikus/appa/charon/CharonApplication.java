package de.ibikus.appa.charon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The runnable server. Only its own packages are scanned: the modules share the root package, but their beans come
 * from the auto-configuration, as in any other application that uses the starter.
 */
@SpringBootApplication(scanBasePackages = { "de.ibikus.appa.charon.apidocs", "de.ibikus.appa.charon.capability.ping",
		"de.ibikus.appa.charon.config", "de.ibikus.appa.charon.prompt" })
public class CharonApplication {

	public static void main(String[] args) {
		SpringApplication.run(CharonApplication.class, args);
	}

}
