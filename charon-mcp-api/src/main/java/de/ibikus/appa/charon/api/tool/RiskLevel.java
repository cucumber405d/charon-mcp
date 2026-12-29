package de.ibikus.appa.charon.api.tool;

/** What a tool can do to the outside world. */
public enum RiskLevel {

	/** Reads only: no state changes, no side effects. */
	READ,

	/** Adds or changes data in a controlled way. */
	WRITE,

	/** Can destroy data or act irreversibly. */
	DESTRUCTIVE
}
