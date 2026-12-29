package de.ibikus.appa.charon.capability.db.catalog;

/** The YAML files do not fit the database, or cannot be read. Without a reliable catalog no data is given out. */
public class InvalidCatalogException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public InvalidCatalogException(String message) {
		super(message);
	}

	public InvalidCatalogException(String message, Throwable cause) {
		super(message, cause);
	}
}
