package de.ibikus.appa.charon.core.rpc;

import com.fasterxml.jackson.annotation.JsonInclude;

/** How the server introduces itself. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ServerInfo(String name, String title, String version) {
}
