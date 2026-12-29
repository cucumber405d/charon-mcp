package de.ibikus.appa.charon.apidocs;

import java.io.IOException;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** The files of Swagger UI. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = ApiDocsController.SWITCH, havingValue = "true")
class ApiDocsConfiguration implements WebMvcConfigurer {

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		registry.addResourceHandler("/swagger-ui/**").addResourceLocations("classpath:/api-docs/swagger-ui/",
				"classpath:/META-INF/resources/webjars/swagger-ui/" + swaggerUiVersion() + "/");
	}

	private static String swaggerUiVersion() {
		try {
			return PropertiesLoaderUtils
					.loadProperties(new ClassPathResource("META-INF/maven/org.webjars/swagger-ui/pom.properties"))
					.getProperty("version");
		} catch (IOException e) {
			throw new IllegalStateException("Swagger UI is missing", e);
		}
	}
}
