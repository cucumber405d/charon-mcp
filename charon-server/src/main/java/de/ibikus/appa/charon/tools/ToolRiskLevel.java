package de.ibikus.appa.charon.tools;

/**
 * Enum zur Klassifizierung des Risikoniveaus eines Tools.
 * <p>
 * Jeder Wert steht für eine bestimmte Risikostufe:
 * <ul>
 * <li>{@link #SAFE} – Nur Leseoperationen, keine Zustandsänderungen oder
 * Seiteneffekte.</li>
 * <li>{@link #CONTROLLED} – Kontrollierte Zustandsänderungen innerhalb einer
 * Sandbox, erfordert strikte Validierung und Protokollierung.</li>
 * <li>{@link #DANGEROUS} – Potenziell gefährliche Operationen, standardmäßig
 * deaktiviert, erfordert explizite Freischaltung.</li>
 * </ul>
 */
public enum ToolRiskLevel {
	/**
	 * Nur Leseoperationen. Keine Zustandsänderungen, keine Seiteneffekte.
	 */
	SAFE("Sicher"),

	/**
	 * Kontrollierte Zustandsänderungen innerhalb einer Sandbox. Erfordert strikte
	 * Validierung und Protokollierung.
	 */
	CONTROLLED("Kontrolliert"),

	/**
	 * Potenziell gefährliche Operationen. Standardmäßig deaktiviert, erfordert
	 * explizite Freischaltung.
	 */
	DANGEROUS("Gefährlich");

	private final String description;

	/**
	 * Erstellt eine neue Risikostufe mit Beschreibung.
	 * 
	 * @param description Beschreibung der Risikostufe
	 */
	ToolRiskLevel(String description) {
		this.description = description;
	}

	/**
	 * Gibt die Beschreibung der Risikostufe zurück.
	 * 
	 * @return Beschreibung
	 */
	public String getDescription() {
		return description;
	}

}
