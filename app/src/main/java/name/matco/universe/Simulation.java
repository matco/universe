package name.matco.universe;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Supplier;

import kotlinx.coroutines.flow.MutableStateFlow;
import kotlinx.coroutines.flow.StateFlow;
import kotlinx.coroutines.flow.StateFlowKt;

import name.matco.universe.model.Body;
import name.matco.universe.model.Explosion;
import name.matco.universe.model.PhysicsEngine;
import name.matco.universe.model.Universe;

/**
 * Owns the running simulation: the universe, the physics engine and the lock guarding both.
 * Also, the single source of truth for the interaction state shared between the drawing thread and the UI.
 */
public class Simulation implements PhysicsEngine.Listener {

	/**
	 * Reacts to both model events (inherited from {@link Universe.Listener}) and simulation-level UI events.
	 */
	public interface Listener extends Universe.Listener, PhysicsEngine.Listener {
		default void onUniverseChanged(@NonNull Universe universe) {}

		default void onReferenceBodyChanged(@Nullable Body previousReferenceBody, @Nullable Body referenceBody) {}
	}

	/**
	 * A simulation-level UI event.
	 */
	public sealed interface Event {
		void dispatch(@NonNull Listener listener);

		record UniverseChanged(@NonNull Universe universe) implements Event {
			@Override
			public void dispatch(@NonNull Listener listener) {
				listener.onUniverseChanged(universe);
			}
		}

		record ReferenceBodyChanged(@Nullable Body previousReferenceBody, @Nullable Body referenceBody) implements Event {
			@Override
			public void dispatch(@NonNull Listener listener) {
				listener.onReferenceBodyChanged(previousReferenceBody, referenceBody);
			}
		}
	}

	private final ReentrantLock lock = new ReentrantLock();
	private final List<Listener> listeners = new CopyOnWriteArrayList<>();

	@Nullable
	private Universe universe;
	@Nullable
	private PhysicsEngine physicsEngine;
	//the body used as the frame of reference for display; belongs to the simulation because it is a view concern, not physics
	@Nullable
	private Body referenceBody;
	//maps between universe and screen coordinates; a view concern guarded by the same lock as the model it reads
	@Nullable
	private CoordinateMapper mapper;

	private final MutableStateFlow<Boolean> editing = StateFlowKt.MutableStateFlow(false);
	private final MutableStateFlow<Body> selectedBody = StateFlowKt.MutableStateFlow(null);
	private final MutableStateFlow<Double> elapsedTime = StateFlowKt.MutableStateFlow(0d);

	/**
	 * Runs the given action while holding the simulation lock, so callers never touch the raw monitor.
	 * Use this to keep a critical section consistent with the physics thread (for instance while reading bodies).
	 */
	public void runLocked(@NonNull Runnable action) {
		try(var _ = lock()) {
			action.run();
		}
	}

	/**
	 * Computes and returns a value while holding the simulation lock.
	 */
	public <T> T callLocked(@NonNull Supplier<T> action) {
		try(var _ = lock()) {
			return action.get();
		}
	}

	/**
	 * Acquires the simulation lock for use with try-with-resources, releasing it automatically on scope exit.
	 * Prefer this for blocks that need early returns or that read several values while staying consistent with the physics thread.
	 */
	@NonNull
	public LockScope lock() {
		lock.lock();
		return lock::unlock;
	}

	/**
	 * A held simulation lock, released when closed.
	 */
	public interface LockScope extends AutoCloseable {
		@Override
		void close();
	}

	public void addListener(@NonNull Listener listener) {
		listeners.add(listener);
	}

	public void removeListener(@NonNull Listener listener) {
		listeners.remove(listener);
	}

	@Nullable
	public Universe getUniverse() {
		return callLocked(() -> universe);
	}

	public void setUniverse(@NonNull Universe universe) {
		try(var _ = lock()) {
			if(physicsEngine != null) {
				physicsEngine.shutdown();
			}
			this.universe = universe;
			this.referenceBody = null;
			this.mapper = null;
			physicsEngine = new PhysicsEngine(universe, lock);
			physicsEngine.addListener(this);
		}
		setEditing(false);
		setSelectedBody(null);
		publishElapsedTime();
		dispatch(new Event.UniverseChanged(universe));
	}

	public boolean isRunning() {
		PhysicsEngine engine = currentEngine();
		return engine != null && engine.isRunning();
	}

	public void setRunning(boolean running) {
		PhysicsEngine engine = currentEngine();
		if(engine != null) {
			engine.setRunning(running);
		}
	}

	public float getSpeed() {
		PhysicsEngine engine = currentEngine();
		return engine != null ? engine.getSpeed() : 1f;
	}

	public void setSpeed(float speed) {
		PhysicsEngine engine = currentEngine();
		if(engine != null) {
			engine.setSpeed(speed);
		}
	}

	//snapshots the engine reference under the lock; the engine has its own synchronization, so it is then used off the lock
	@Nullable
	private PhysicsEngine currentEngine() {
		return callLocked(() -> physicsEngine);
	}

	@NonNull
	public StateFlow<Boolean> getEditing() {
		return editing;
	}

	public boolean isEditing() {
		return editing.getValue();
	}

	public void setEditing(boolean editing) {
		this.editing.setValue(editing);
		if(editing) {
			setRunning(false);
		}
	}

	@NonNull
	public StateFlow<Body> getSelectedBody() {
		return selectedBody;
	}

	@Nullable
	public Body getSelectedBodyValue() {
		return selectedBody.getValue();
	}

	public void setSelectedBody(@Nullable Body selectedBody) {
		this.selectedBody.setValue(selectedBody);
	}

	/**
	 * Advances the simulation by a single physics step, pausing it first.
	 */
	public void step() {
		setRunning(false);
		List<Universe.Event> events = callLocked(() -> universe != null ? universe.update() : List.of());
		//dispatch outside the lock, like the physics thread does
		dispatchModelEvents(events);
	}

	@NonNull
	public StateFlow<Double> getElapsedTime() {
		return elapsedTime;
	}

	public double getElapsedTimeValue() {
		return elapsedTime.getValue();
	}

	//publishes the universe's current elapsed time so observers refresh only when it actually advances
	private void publishElapsedTime() {
		runLocked(() -> elapsedTime.setValue(universe != null ? universe.getElapsedTime() : 0d));
	}

	/**
	 * Returns a snapshot of the bodies, safe to use outside the lock: the live list is mutated by the physics thread on collisions.
	 */
	@NonNull
	public List<Body> getBodies() {
		return callLocked(() -> universe != null ? List.copyOf(universe.getBodies()) : List.of());
	}

	@Nullable
	public Body getReferenceBody() {
		return callLocked(() -> referenceBody);
	}

	public void setReferenceBody(@Nullable Body referenceBody) {
		Event.ReferenceBodyChanged event = callLocked(() -> {
			Body previousReferenceBody = this.referenceBody;
			this.referenceBody = referenceBody;
			return new Event.ReferenceBodyChanged(previousReferenceBody, referenceBody);
		});
		dispatch(event);
		Log.i(getClass().getName(), referenceBody != null ? String.format("Body %s set as reference", referenceBody.getName()) : "Reference body unselected");
	}

	/**
	 * Returns the current coordinate mapper, or {@code null} until the surface is sized and a universe is loaded.
	 */
	@Nullable
	public CoordinateMapper getMapper() {
		return callLocked(() -> mapper);
	}

	/**
	 * Rebuilds the coordinate mapper for the given surface size, discarding any current pan, zoom and rotation.
	 */
	public void createMapper(int width, int height) {
		runLocked(() -> mapper = new CoordinateMapper(this, width, height));
	}

	/**
	 * Keeps the mapper in sync with the surface size: resizes the existing mapper to preserve the current view,
	 * or builds a new one once both a universe and the surface dimensions are available.
	 */
	public void resizeOrCreateMapper(int width, int height) {
		runLocked(() -> {
			if(mapper != null) {
				mapper.resize(width, height);
			}
			else if(universe != null) {
				mapper = new CoordinateMapper(this, width, height);
			}
		});
	}

	/**
	 * Runs the given action with the mapper while holding the lock, skipping it when no mapper exists yet.
	 * Keeps mapper reads and mutations consistent with the physics and drawing threads.
	 */
	public void runWithMapper(@NonNull Consumer<CoordinateMapper> action) {
		runLocked(() -> {
			if(mapper != null) {
				action.accept(mapper);
			}
		});
	}

	public void shutdown() {
		runLocked(() -> {
			if(physicsEngine != null) {
				physicsEngine.shutdown();
				physicsEngine = null;
			}
		});
	}

	@Override
	public void onUniverseEvents(@NonNull List<Universe.Event> events) {
		dispatchModelEvents(events);
	}

	@Override
	public void onRunningChanged(boolean running) {
		listeners.forEach(listener -> listener.onRunningChanged(running));
	}

	@Override
	public void onSpeedChanged(float speed) {
		listeners.forEach(listener -> listener.onSpeedChanged(speed));
	}

	//delivers the model events produced by a physics step to the listeners
	//called off the simulation lock, so listeners are free to do real work
	private void dispatchModelEvents(@NonNull List<Universe.Event> events) {
		for(Universe.Event event : events) {
			if(event instanceof Universe.Event.Collision(Body destroyedBody, Body survivingBody, Explosion explosion)) {
				//keep the selection consistent when the selected body is absorbed by a collision
				if(destroyedBody.equals(getSelectedBodyValue())) {
					setSelectedBody(null);
				}
				//the survivor inherits the frame of reference so the view does not stay anchored to a body that no longer exists
				if(destroyedBody.equals(getReferenceBody())) {
					setReferenceBody(survivingBody);
				}
			}
			dispatch(event);
		}
		//the universe advanced, so refresh the elapsed time observers
		publishElapsedTime();
	}

	//each event knows which listener method it triggers, so dispatch is a single generic loop per event type
	private void dispatch(@NonNull Universe.Event event) {
		for(Listener listener : listeners) {
			event.dispatch(listener);
		}
	}

	private void dispatch(@NonNull Event event) {
		for(Listener listener : listeners) {
			event.dispatch(listener);
		}
	}
}
