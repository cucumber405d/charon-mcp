package de.ibikus.appa.charon.config;

import de.ibikus.appa.charon.dto.ResourceTemplateDto;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConfigurationProperties(prefix = "mcp")
public class ResourceTemplateProperties {
	private List<ResourceTemplateDto> resourceTemplates;

	public List<ResourceTemplateDto> getResourceTemplates() {
		return resourceTemplates;
	}

	public void setResourceTemplates(List<ResourceTemplateDto> resourceTemplates) {
		this.resourceTemplates = resourceTemplates;
	}
}
