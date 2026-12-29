package de.ibikus.appa.charon.capability.fs;

/** Outside the roots, a read-only root, a file type that is not allowed, or too large. */
class FsAccessException extends FsException {

	private static final long serialVersionUID = 1L;

	FsAccessException(String message) {
		super(message);
	}
}
