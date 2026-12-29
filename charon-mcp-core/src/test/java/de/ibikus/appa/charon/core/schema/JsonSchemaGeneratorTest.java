package de.ibikus.appa.charon.core.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import de.ibikus.appa.charon.core.TestTools;
import tools.jackson.databind.JsonNode;

class JsonSchemaGeneratorTest {

	record Empty() {
	}

	private final JsonSchemaGenerator generator = new JsonSchemaGenerator();

	@Test
	void inputSchemaCarriesConstraintsAndDescriptions() {
		JsonNode schema = generator.inputSchema(TestTools.Input.class);

		assertThat(schema.at("/$schema").asString()).contains("2020-12");
		assertThat(schema.at("/type").asString()).isEqualTo("object");
		assertThat(schema.at("/additionalProperties").asBoolean(true)).isFalse();
		assertThat(schema.at("/required").toString()).isEqualTo("[\"text\"]");
		assertThat(schema.at("/properties/text/minLength").asInt()).isEqualTo(1);
		assertThat(schema.at("/properties/text/description").asString()).isEqualTo("Text to repeat");
		assertThat(schema.at("/properties/times/type").asString()).isEqualTo("integer");
		assertThat(schema.at("/properties/times/maximum").asInt()).isEqualTo(5);
	}

	@Test
	void outputSchemaRequiresPrimitivesAndAllowsAdditionalProperties() {
		JsonNode schema = generator.outputSchema(TestTools.Output.class);

		assertThat(schema.at("/required").toString()).isEqualTo("[\"length\"]");
		assertThat(schema.has("additionalProperties")).isFalse();
	}

	@Test
	void emptyRecordIsAnObjectWithoutProperties() {
		assertThat(generator.inputSchema(Empty.class).at("/type").asString()).isEqualTo("object");
	}

	@Test
	void typesThatAreNotObjectsAreRejected() {
		assertThatThrownBy(() -> generator.inputSchema(String.class)).isInstanceOf(IllegalArgumentException.class);
	}
}
