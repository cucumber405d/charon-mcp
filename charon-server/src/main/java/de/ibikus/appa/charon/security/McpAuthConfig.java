package de.ibikus.appa.charon.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@EnableConfigurationProperties(McpAuthProperties.class)
@Configuration
class McpAuthConfig {
}
