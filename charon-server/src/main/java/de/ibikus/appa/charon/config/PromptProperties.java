package de.ibikus.appa.charon.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;

@Component
@ConfigurationProperties(prefix = "mcp.sandbox.prompts")
@Validated
public class PromptProperties {

	/**
	 * Pfad zum Verzeichnis mit YAML-Prompts.
	 */
	@NotEmpty
	private String dir;

	/**
	 * Soll das Verzeichnis automatisch neu geladen werden?
	 */
	private boolean reload = false;

	/**
	 * Bei Fehlern sofort abbrechen?
	 */
	private boolean failFast = true;

	/**
	 * Интервал периодической перезагрузки в секундах.
	 */
	@Min(1)
	private int reloadIntervalSeconds = 5;

	public String getDir() {
		return dir;
	}

	public void setDir(String dir) {
		this.dir = dir;
	}

	public boolean isReload() {
		return reload;
	}

	public void setReload(boolean reload) {
		this.reload = reload;
	}

	public boolean isFailFast() {
		return failFast;
	}

	public void setFailFast(boolean failFast) {
		this.failFast = failFast;
	}

	public int getReloadIntervalSeconds() {
		return reloadIntervalSeconds;
	}

	public void setReloadIntervalSeconds(int reloadIntervalSeconds) {
		this.reloadIntervalSeconds = reloadIntervalSeconds;
	}
}