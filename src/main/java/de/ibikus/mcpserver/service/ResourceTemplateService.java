package de.ibikus.mcpserver.service;

import de.ibikus.mcpserver.config.ResourceTemplateProperties;
import de.ibikus.mcpserver.dto.ResourceTemplateDto;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ResourceTemplateService {

	private final ResourceTemplateProperties properties;

	public ResourceTemplateService(ResourceTemplateProperties properties) {
		this.properties = properties;
	}

	public List<ResourceTemplateDto> listResourceTemplates() {
		return properties.getResourceTemplates();
	}
}
