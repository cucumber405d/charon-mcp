package de.ibikus.appa.charon.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "mcp.tools")
@Validated
public class ToolPolicyProperties {

    private List<String> allowed = new ArrayList<>();
    private List<String> denied = new ArrayList<>();

    public List<String> getAllowed() { return allowed; }
    public void setAllowed(List<String> allowed) { this.allowed = allowed; }

    public List<String> getDenied() { return denied; }
    public void setDenied(List<String> denied) { this.denied = denied; }
}
