package de.ibikus.mcpserver.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.List;

@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, McpAuthProperties props,
			@Value("#{'${mcp.security.permitAll}'.split(',')}") List<String> permitAll) throws Exception {

		http.csrf(csrf -> csrf.disable())
		.httpBasic(b -> b.disable())
		.formLogin(f -> f.disable())
		.logout(l -> l.disable());
		http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());

		http.addFilterBefore(new McpAuthFilter(props, permitAll), UsernamePasswordAuthenticationFilter.class);

		return http.build();
	}
}
