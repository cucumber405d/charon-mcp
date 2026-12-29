package de.ibikus.mcpserver.service;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

public final class McpFsUriNormalizer {
    private static final String PREFIX = "mcp://fs/";

    private McpFsUriNormalizer() {}

    public static String normalize(String uri) {
        if (uri == null) return null;
        if (uri.startsWith(PREFIX) && !uri.contains("%")) { // быстрый путь
            return uri;
        }
        if (!uri.startsWith(PREFIX)) {
            return uri; // не наш домен — не трогаем
        }

        String tail = uri.substring(PREFIX.length());                 // "%20mcp%3A%2F%2Ffs%2Frandom.txt"
        tail = URLDecoder.decode(tail, StandardCharsets.UTF_8).trim(); // "mcp://fs/random.txt"

        if (tail.startsWith(PREFIX)) {
            return tail; // уже нормальный полный URI
        }
        return PREFIX + tail; // "random.txt" -> "mcp://fs/random.txt"
    }
}

