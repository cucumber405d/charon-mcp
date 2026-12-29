package de.ibikus.appa.charon.capability.fs;

/** The file or the root does not exist. */
class FsNotFoundException extends FsException {

	private static final long serialVersionUID = 1L;

	FsNotFoundException(String message) {
		super(message);
	}

	FsNotFoundException(String message, Throwable cause) {
		super(message, cause);
	}
}
