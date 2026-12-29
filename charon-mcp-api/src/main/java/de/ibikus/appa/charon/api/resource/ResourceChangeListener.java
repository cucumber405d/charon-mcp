package de.ibikus.appa.charon.api.resource;

/** Receives the changes a {@link ResourceProvider} notices. */
public interface ResourceChangeListener {

	/** {@link ResourceProvider#list()} may give another result than before. */
	void listChanged();

	/** @param uri the changed resource, in the form of {@link ResourceProvider#canonicalUri} */
	void updated(String uri);
}
