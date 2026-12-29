package de.ibikus.mcpserver.service;

import org.springframework.stereotype.Service;

import de.ibikus.mcpserver.config.ToolPolicyProperties;

import java.util.Set;
import java.util.HashSet;

@Service
public class ToolPolicyService {

    private final Set<String> allowed;
    private final Set<String> denied;

    public ToolPolicyService(ToolPolicyProperties props) {
        this.allowed = new HashSet<>(props.getAllowed());
        this.denied = new HashSet<>(props.getDenied());
    }

    public boolean isAllowed(String toolName) {
        if (!allowed.isEmpty() && !allowed.contains(toolName)) {
            return false;
        }
        return !denied.contains(toolName);
    }
}

