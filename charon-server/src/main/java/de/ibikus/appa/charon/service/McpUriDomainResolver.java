package de.ibikus.appa.charon.service;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

public final class McpUriDomainResolver {

    private McpUriDomainResolver() {}

    public enum Domain { FS, DB, OTHER }

    public record Resolved(Domain domain, String normalizedUri) {}

    /**
     * Resolves MCP domain and normalizes nested/encoded MCP URIs like:
     * - mcp://fs/%20mcp%3A%2F%2Ffs%2Frandom.txt -> mcp://fs/random.txt
     * - mcp://db/mcp%3A%2F%2Fdb%2Fdual         -> mcp://db/dual
     * Keeps already-normal URIs unchanged.
     */
    public static Resolved resolve(String uri) {
        if (uri == null || uri.isBlank()) {
            throw new IllegalArgumentException("uri is blank");
        }
        if (!uri.startsWith("mcp://")) {
            return new Resolved(Domain.OTHER, uri);
        }

        int slash = uri.indexOf('/', "mcp://".length());
        if (slash < 0) {
            // e.g. "mcp://fs" (no trailing slash) - treat as OTHER
            return new Resolved(Domain.OTHER, uri);
        }

        String domainStr = uri.substring("mcp://".length(), slash); // "fs" / "db"
        Domain domain = switch (domainStr) {
            case "fs" -> Domain.FS;
            case "db" -> Domain.DB;
            default -> Domain.OTHER;
        };

        String prefix = "mcp://" + domainStr + "/";
        String tail = uri.substring(prefix.length()); // part after domain

        // If tail contains encoded stuff, decode + trim (handles leading %20)
        String decodedTail = URLDecoder.decode(tail, StandardCharsets.UTF_8).trim();

        // If decoded tail is a nested MCP URI of same domain, unwrap it
        // example: decodedTail = "mcp://fs/random.txt" -> return that
        // example: decodedTail = "mcp://db/dual"      -> return that
        if (decodedTail.startsWith(prefix)) {
            return new Resolved(domain, decodedTail);
        }

        // If decoded tail is nested MCP URI but without authority style (rare), keep simple:
        // "mcp:/fs/random.txt" => turn into "mcp://fs/random.txt"
        String altPrefix = "mcp:/" + domainStr + "/";
        if (decodedTail.startsWith(altPrefix)) {
            return new Resolved(domain, prefix + decodedTail.substring(altPrefix.length()));
        }

        // Otherwise just rebuild a normalized URI (e.g. "random.txt" -> "mcp://fs/random.txt")
        return new Resolved(domain, prefix + decodedTail);
    }
}
