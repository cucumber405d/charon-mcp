package de.ibikus.appa.charon.capability.db;

/** The guard did not let the statement through; the database has not seen it. */
class SqlRefusedException extends DbException {

	private static final long serialVersionUID = 1L;

	SqlRefusedException(String message) {
		super(message);
	}
}
