package de.ibikus.appa.charon.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

import tools.jackson.core.JacksonException;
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

	public JsonNode loadSchema(String classpathLocation) {
        Resource resource = resourceLoader.getResource("classpath:" + classpathLocation);
        if (!resource.exists()) {
            throw new IllegalStateException("Schema not found: " + classpathLocation);
        }
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readTree(is);
        } catch (IOException | JacksonException e) {
            throw new IllegalStateException("Failed to read schema: " + classpathLocation, e);
        }
    }
}
