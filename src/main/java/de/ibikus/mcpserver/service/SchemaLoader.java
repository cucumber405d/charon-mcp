package de.ibikus.mcpserver.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@Service
public class SchemaLoader {
	
	private final ObjectMapper objectMapper;
    private final ResourceLoader resourceLoader;

    public SchemaLoader(ObjectMapper objectMapper, ResourceLoader resourceLoader) {
        this.objectMapper = objectMapper;
        this.resourceLoader = resourceLoader;
    }

	public String loadSchemaJson(String classpathLocation) {
		Resource resource = new ClassPathResource(classpathLocation);
		if (!resource.exists()) {
			throw new IllegalStateException("Ressource nicht gefunden: " + classpathLocation);
		}
		try {
			byte[] bytes = resource.getInputStream().readAllBytes();
			return new String(bytes, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException("Fehler beim Lesen der Ressource: " + classpathLocation, e);
		}
	}
	
	public JsonNode loadSchema(String classpathLocation) {
        Resource resource = resourceLoader.getResource("classpath:" + classpathLocation);
        if (!resource.exists()) {
            throw new IllegalStateException("Schema not found: " + classpathLocation);
        }
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readTree(is);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read schema: " + classpathLocation, e);
        }
    }
}
