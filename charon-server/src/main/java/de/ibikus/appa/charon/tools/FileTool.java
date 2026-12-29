package de.ibikus.appa.charon.tools;

/**
 * Schnittstelle für Werkzeuge mit Name, Beschreibung und Risikostufe.
 */
public interface FileTool<T> {
	/**
	 * Gibt den Namen des Werkzeugs zurück.
	 * 
	 * @return Name des Werkzeugs
	 */
	String getName();

	/**
	 * Gibt die Beschreibung des Werkzeugs zurück.
	 * 
	 * @return Beschreibung des Werkzeugs
	 */
	String getDescription();

	/**
	 * Gibt das Risikoniveau des Werkzeugs zurück.
	 * 
	 * @return Risikostufe als {@link ToolRiskLevel}
	 */
	ToolRiskLevel getRiskLevel();
	
	 /**
     * Gibt zurück, ob das Werkzeug nur lesend arbeitet.
     *
     * @return true, wenn read-only, sonst false
     */
    boolean isReadOnly();
    
	/**
	* Gibt den Typ der Eingabewerte zurück.
	* @return Klasse der Eingabewerte
	*/
    Class<T> getInputType();

    /**
     * Führt das Werkzeug mit den angegebenen Eingabewerten aus.
     *
     * @param input Eingabewerte als Map
     * @return Ergebnis der Ausführung
     */
    Object execute(T input);
}
