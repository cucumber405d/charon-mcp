package de.ibikus.appa.charon.api.tool;

/** Sends progress notifications for one call. */
public interface ProgressReporter {

	/**
	 * @param progress must increase with every report; other values are ignored
	 * @param total    {@code null} if unknown
	 * @param message  text for people, {@code null} if there is nothing to say
	 */
	void report(double progress, Double total, String message);
}
