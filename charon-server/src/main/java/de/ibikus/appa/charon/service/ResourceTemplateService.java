package de.ibikus.appa.charon.service;

import de.ibikus.appa.charon.config.ResourceTemplateProperties;
import de.ibikus.appa.charon.dto.ResourceTemplateDto;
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
