package name.matco.universe.model;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs the physics simulation in a separate thread, updating the universe at a fixed rate.
 * The simulation can be paused and resumed, and the speed can be adjusted.
 */
public class PhysicsEngine {

	/**
	 * Notified from the physics thread, so implementations must not assume they run on the main thread.
	 * Callbacks are invoked without holding any engine or simulation lock.
	 */
	public interface Listener {
		default void onRunningChanged(boolean running) {}

		default void onSpeedChanged(float speed) {}

		/**
		 * Delivers the events produced by a physics tick, after the simulation lock has been released.
		 * Numerical instability (or a failure in the update itself) is reported here as a {@link Universe.Event.Overflow}.
		 */
		default void onUniverseEvents(List<Universe.Event> events) {}
	}

	private static final Logger LOGGER = Logger.getLogger(PhysicsEngine.class.getName());

	public static final int PHYSICS_HERTZ = 60;

	private final Universe universe;
	private final List<Listener> listeners = new CopyOnWriteArrayList<>();
	private final Lock simulationLock;

	private final ScheduledExecutorService executor;
	private ScheduledFuture<?> scheduledTask;

	private boolean running = false;
	private float speed = 1f;

	public PhysicsEngine(Universe universe, Lock simulationLock) {
		this.universe = Objects.requireNonNull(universe);
		this.simulationLock = Objects.requireNonNull(simulationLock);
		this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
			Thread thread = new Thread(runnable, PhysicsEngine.class.getName());
			thread.setDaemon(true);
			return thread;
		});
	}

	public void addListener(Listener listener) {
		listeners.add(Objects.requireNonNull(listener));
	}

	public void removeListener(Listener listener) {
		listeners.remove(listener);
	}

	public synchronized float getSpeed() {
		return speed;
	}

	public void setSpeed(float speed) {
		synchronized(this) {
			this.speed = speed;
			if(running) {
				reschedule();
			}
		}
		//notify outside the monitor so listener callbacks can safely re-enter the engine
		for(Listener listener : listeners) {
			listener.onSpeedChanged(speed);
		}
	}

	public synchronized boolean isRunning() {
		return running;
	}

	public void setRunning(boolean running) {
		synchronized(this) {
			this.running = running;
			if(running) {
				reschedule();
			}
			else {
				cancelTask();
			}
		}
		//notify outside the monitor so listener callbacks can safely re-enter the engine
		for(Listener listener : listeners) {
			listener.onRunningChanged(running);
		}
	}

	public synchronized void shutdown() {
		running = false;
		cancelTask();
		executor.shutdownNow();
	}

	private void reschedule() {
		cancelTask();
		//clamp to at least 1 microsecond
		long period = Math.max(1L, (long) (1_000_000f / (speed * PHYSICS_HERTZ)));
		//first tick after a full period so a speed change does not schedule an immediate burst on top of an in-flight tick
		scheduledTask = executor.scheduleWithFixedDelay(this::tick, period, period, TimeUnit.MICROSECONDS);
	}

	private void cancelTask() {
		if(scheduledTask != null) {
			scheduledTask.cancel(false);
			scheduledTask = null;
		}
	}

	private void tick() {
		try {
			List<Universe.Event> events;
			//advance the simulation under the lock, then release it before delivering the events
			simulationLock.lock();
			try {
				events = universe.update();
			}
			finally {
				simulationLock.unlock();
			}

			boolean overflow = events.stream().anyMatch(event -> event instanceof Universe.Event.Overflow);
			if(overflow) {
				//overflow detected, stop the simulation before delivering the event so the user is notified
				setRunning(false);
			}
			for(Listener listener : listeners) {
				listener.onUniverseEvents(events);
			}
		}
		catch(Throwable throwable) {
			//the executor silently cancels all future executions when a task throws, which would freeze the
			//simulation without any trace: stop through the normal path instead and report it as an overflow
			LOGGER.log(Level.SEVERE, "Physics update failed", throwable);
			setRunning(false);
			for(Listener listener : listeners) {
				listener.onUniverseEvents(List.of(new Universe.Event.Overflow()));
			}
		}
	}

}
