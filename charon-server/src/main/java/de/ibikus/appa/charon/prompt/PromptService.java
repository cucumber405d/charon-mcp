package de.ibikus.appa.charon.prompt;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.prompt.ArgumentResolver;
import de.ibikus.appa.charon.api.prompt.PromptArgument;
import de.ibikus.appa.charon.api.prompt.PromptDescriptor;
import de.ibikus.appa.charon.api.prompt.PromptProvider;
import de.ibikus.appa.charon.api.prompt.PromptResult;

/** Prompts from YAML files: validates the arguments, derives further values from them and renders the messages. */
@Service
public class PromptService implements PromptProvider {

	private static final Logger log = LoggerFactory.getLogger(PromptService.class);

	private final PromptLoader loader;
	private final List<ArgumentResolver> resolvers;
	private final PromptTemplateRenderer renderer;
	private final PromptArgumentsValidator validator;

	public PromptService(PromptLoader loader, List<ArgumentResolver> resolvers, PromptTemplateRenderer renderer,
			PromptArgumentsValidator validator) {
		this.loader = loader;
		this.resolvers = resolvers;
		this.renderer = renderer;
		this.validator = validator;
	}

	@Override
	public List<PromptDescriptor> list() {
		return loader.getAll().values().stream()
				.map(prompt -> new PromptDescriptor(prompt.getName(), null, prompt.getDescription(),
						arguments(prompt.getInputSchema())))
				.toList();
	}

	@Override
	public Optional<PromptResult> get(String name, Map<String, String> arguments, Caller caller) {
		PromptDefinition prompt = loader.getByName(name);
		if (prompt == null) {
			return Optional.empty();
		}
		log.debug("Rendering prompt '{}' version={}", name, prompt.getVersion());
		Map<String, Object> converted = validator.convertAndValidate(prompt.getInputSchema(), arguments);
		Map<String, Object> variables = new HashMap<>(converted);
		resolvers.stream().filter(resolver -> caller.hasScopes(resolver.requiredScopes()))
				.forEach(resolver -> variables.putAll(resolver.resolve(converted)));
		return Optional.of(new PromptResult(prompt.getDescription(),
				renderer.render(prompt.getMessagesTemplate(), variables)));
	}

	@Override
	public void onChange(Runnable listener) {
		loader.onChange(listener);
	}

	/** MCP describes arguments as a flat list, not as a JSON Schema. */
	private static List<PromptArgument> arguments(Map<String, Object> schema) {
		Collection<?> required = schema.get("required") instanceof Collection<?> names ? names : List.of();
		Map<?, ?> properties = schema.get("properties") instanceof Map<?, ?> map ? map : Map.of();
		return properties.entrySet().stream().map(property -> {
			Object description = property.getValue() instanceof Map<?, ?> map ? map.get("description") : null;
			return new PromptArgument(property.getKey().toString(), description == null ? null : description.toString(),
					required.contains(property.getKey()));
		}).toList();
	}
}
