package de.ibikus.appa.charon.sandbox;

/** The file does not exist or is not a regular file. */
public class SandboxFileNotFoundException extends SandboxFileException {

	private static final long serialVersionUID = 1L;

	public SandboxFileNotFoundException(String path) {
		super("File not found: " + path);
	}
}
