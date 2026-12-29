package de.ibikus.appa.charon.capability.fs;

/** Scopes of the file capability. Every way to file contents or names needs {@link #READ}. */
final class FsScopes {

	static final String READ = "files:read";
	/** Create, change and delete. */
	static final String WRITE = "files:write";

	private FsScopes() {
	}
}
