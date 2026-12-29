package de.ibikus.appa.charon.service;

import de.ibikus.appa.charon.dto.ResourceDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Resolves derived parameters for prompt invocation.
 *
 * Behavior:
 * - If arguments contains "uri" (mcp://...), reads resourceService.readAsText(uri) -> adds "resourceText".
 * - If arguments contains "path" (relative path), builds fs uri and reads resourceService.readAsText(uri) -> adds "fileContent".
 * - If includeList==true and arguments contains "listPath" or "path" -> calls resourceService.listResources(path) -> adds "resources" (List<ResourceDto>).
 *
 * The method returns a merged map (original entries + derived entries). It does not modify the input map.
 */
@Component
public class PromptParamResolver {

    private static final Logger log = LoggerFactory.getLogger(PromptParamResolver.class);

    private static final String FS_URI_PREFIX = "mcp://fs/";

    private final ResourceService resourceService;

    public PromptParamResolver(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    /**
     * Resolve derived parameters and return merged map.
     */
    public Map<String, Object> resolve(Map<String, Object> arguments) {
        Map<String, Object> result = new HashMap<>();
        if (arguments != null) {
            result.putAll(arguments);
        }

        if (arguments == null || arguments.isEmpty()) {
            return result;
        }

        // 1) uri -> resourceText
        Object uriObj = arguments.get("uri");
        if (uriObj != null) {
            String uri = Objects.toString(uriObj, null);
            if (uri != null && !uri.isBlank()) {
                try {
                    String text = resourceService.readAsText(uri);
                    result.put("resourceText", text);
                } catch (RuntimeException ex) {
                    log.warn("Failed to read resource by uri {}: {}", uri, ex.getMessage());
                }
            }
        }

        // 2) path -> fileContent (construct fs uri)
        Object pathObj = arguments.get("path");
        String normalizedPath = null;
        if (pathObj != null) {
            normalizedPath = normalizePath(Objects.toString(pathObj, ""));
            if (!normalizedPath.isBlank()) {
                String fsUri = FS_URI_PREFIX + normalizedPath;
                try {
                    String fileContent = resourceService.readAsText(fsUri);
                    result.put("fileContent", fileContent);
                } catch (RuntimeException ex) {
                    log.warn("Failed to read file content for path {} (uri {}): {}", normalizedPath, fsUri, ex.getMessage());
                }
            }
        }

        // 3) listPath or path + includeList=true -> resources
        boolean includeList = Boolean.TRUE.equals(arguments.get("includeList"));
        Object listPathObj = arguments.get("listPath");
        if (includeList) {
            String listPath = null;
            if (listPathObj != null) {
                listPath = normalizePath(Objects.toString(listPathObj, ""));
            } else if (normalizedPath != null && !normalizedPath.isBlank()) {
                listPath = normalizedPath;
            }

            if (listPath != null && !listPath.isBlank()) {
                try {
                    List<ResourceDto> resources = resourceService.listResources(listPath);
                    result.put("resources", resources);
                } catch (RuntimeException ex) {
                    log.warn("Failed to list resources for path {}: {}", listPath, ex.getMessage());
                }
            }
        }

        return result;
    }

    private String normalizePath(String p) {
        if (p == null) return "";
        String s = p.trim();
        s = s.replace('\\', '/');
        // remove leading slashes
        while (s.startsWith("/")) s = s.substring(1);
        return s;
    }
}
