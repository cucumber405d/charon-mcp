package de.ibikus.appa.charon.service;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Representation of a prompt definition loaded from YAML.
 * Fields:
 * - name
 * - description
 * - inputSchema (arbitrary map)
 * - messagesTemplate (list of MessageTemplate)
 * - version (optional, can be String or Integer)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class PromptDefinition {

    private String name;
    private String description;
    private Map<String, Object> inputSchema;
    private List<MessageTemplate> messagesTemplate;

    /**
     * Version can be String or Integer in YAML; use Object to accept both.
     */
    private Object version;

    public PromptDefinition() {
        // default ctor for Jackson
    }

    @JsonCreator
    public PromptDefinition(
            @JsonProperty("name") String name,
            @JsonProperty("description") String description,
            @JsonProperty("inputSchema") Map<String, Object> inputSchema,
            @JsonProperty("messagesTemplate") List<MessageTemplate> messagesTemplate,
            @JsonProperty("version") Object version
    ) {
        this.name = name;
        this.description = description;
        this.inputSchema = inputSchema;
        this.messagesTemplate = messagesTemplate;
        this.version = version;
    }

    @JsonProperty("name")
    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    @JsonProperty("description")
    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    @JsonProperty("inputSchema")
    public Map<String, Object> getInputSchema() {
        return inputSchema;
    }

    public void setInputSchema(Map<String, Object> inputSchema) {
        this.inputSchema = inputSchema;
    }

    @JsonProperty("messagesTemplate")
    public List<MessageTemplate> getMessagesTemplate() {
        return messagesTemplate;
    }

    public void setMessagesTemplate(List<MessageTemplate> messagesTemplate) {
        this.messagesTemplate = messagesTemplate;
    }

    @JsonProperty("version")
    public Object getVersion() {
        return version;
    }

    public void setVersion(Object version) {
        this.version = version;
    }

    @Override
    public String toString() {
        return "PromptDefinition{" +
                "name='" + name + '\'' +
                ", description='" + description + '\'' +
                ", inputSchema=" + inputSchema +
                ", messagesTemplate=" + messagesTemplate +
                ", version=" + version +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PromptDefinition that = (PromptDefinition) o;
        return Objects.equals(name, that.name) && Objects.equals(description, that.description) && Objects.equals(inputSchema, that.inputSchema) && Objects.equals(messagesTemplate, that.messagesTemplate) && Objects.equals(version, that.version);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, description, inputSchema, messagesTemplate, version);
    }
}
