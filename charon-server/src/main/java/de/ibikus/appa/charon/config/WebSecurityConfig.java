package de.ibikus.appa.charon.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

/** Everything besides {@code /mcp} and OAuth, which the security module protects: probes, error pages
 * and the actuator, which listens on its own port of the local machine. */
@Configuration(proxyBeanMethods = false)
class WebSecurityConfig {

	/** Matches every request and must therefore come after the chains of the security module. */
	@Bean
	@Order(100)
	SecurityFilterChain appSecurityFilterChain(HttpSecurity http) throws Exception {
		return http.csrf(AbstractHttpConfigurer::disable)
				.authorizeHttpRequests(requests -> requests.anyRequest().permitAll()).build();
	}
}
