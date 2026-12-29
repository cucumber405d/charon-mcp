package de.ibikus.appa.charon.core.session;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.tool.CancellationToken;

/** The token of one request together with the possibility to cancel it. */
public final class CancellationSource implements CancellationToken {

	private static final Logger log = LoggerFactory.getLogger(CancellationSource.class);

	private final List<Runnable> actions = new ArrayList<>();
	private boolean cancelled;

	@Override
	public synchronized boolean isCancelled() {
		return cancelled;
	}

	@Override
	public void onCancel(Runnable action) {
		synchronized (this) {
			if (!cancelled) {
				actions.add(action);
				return;
			}
		}
		run(action);
	}

	public void cancel() {
		List<Runnable> toRun;
		synchronized (this) {
			cancelled = true;
			toRun = List.copyOf(actions);
			actions.clear();
		}
		toRun.forEach(CancellationSource::run);
	}

	private static void run(Runnable action) {
		try {
			action.run();
		} catch (RuntimeException e) {
			log.warn("A cancellation action failed", e);
		}
	}
}
