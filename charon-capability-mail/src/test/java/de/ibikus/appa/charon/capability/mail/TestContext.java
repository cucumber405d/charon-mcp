package de.ibikus.appa.charon.capability.mail;

import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import de.ibikus.appa.charon.api.tool.CancellationToken;
import de.ibikus.appa.charon.api.tool.LogLevel;
import de.ibikus.appa.charon.api.tool.ProgressReporter;
import de.ibikus.appa.charon.api.tool.ToolContext;

/** A caller who may do everything and can cancel. */
final class TestContext implements ToolContext, CancellationToken {

	private final List<Runnable> actions = new CopyOnWriteArrayList<>();
	private volatile boolean cancelled;

	void cancel() {
		cancelled = true;
		actions.forEach(Runnable::run);
	}

	boolean isRunning() {
		return !actions.isEmpty();
	}

	@Override
	public boolean isCancelled() {
		return cancelled;
	}

	@Override
	public void onCancel(Runnable action) {
		actions.add(action);
	}

	@Override
	public Optional<Principal> principal() {
		return Optional.empty();
	}

	@Override
	public boolean hasScope(String scope) {
		return true;
	}

	@Override
	public ProgressReporter progress() {
		return (progress, total, message) -> {
		};
	}

	@Override
	public CancellationToken cancellation() {
		return this;
	}

	@Override
	public void log(LogLevel level, String logger, Object data) {
	}
}
