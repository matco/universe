package name.matco.universe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import name.matco.universe.model.Body;
import name.matco.universe.model.Coordinate;
import name.matco.universe.model.Explosion;
import name.matco.universe.model.Universe;
import name.matco.universe.model.Vector;

/**
 * Verifies the simulation facade: event dispatch to listeners, single-step advancement, editing/selection state and universe swapping.
 * The physics engine is exercised indirectly through {@link Simulation#step()} to keep the tests deterministic (no reliance on the scheduled physics thread).
 */
public class SimulationTest {

	private Simulation simulation;
	private RecordingListener listener;

	@Before
	public void setUp() {
		simulation = new Simulation();
		listener = new RecordingListener();
		simulation.addListener(listener);
	}

	private Universe universeWithTwoBodies() {
		Universe universe = new Universe();
		universe.setGravityConstant(0);
		universe.addBody(new Body("Heavy", 1, 100, 0), new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(new Body("Light", 1, 1, 0), new Coordinate(1, 0), Vector.VECTOR_NULL);
		return universe;
	}

	@Test
	public void setUniverseNotifiesAndResetsUiState() {
		Universe universe = new Universe();
		simulation.setUniverse(universe);

		assertSame(universe, simulation.getUniverse());
		assertSame(universe, listener.changedUniverse);
		//editing and selection are reset when a new universe is loaded
		assertFalse(simulation.isEditing());
		assertNull(simulation.getSelectedBodyValue());
	}

	@Test
	public void setEditingPausesAndPublishesState() {
		simulation.setUniverse(new Universe());
		simulation.setRunning(true);
		assertTrue(simulation.isRunning());

		simulation.setEditing(true);

		assertTrue(simulation.isEditing());
		//the editing state is published through the observable flow
		assertTrue(simulation.getEditing().getValue());
		//entering edit mode pauses the simulation
		assertFalse(simulation.isRunning());
	}

	@Test
	public void setSelectedBodyPublishesState() {
		Body body = new Body("A", 1, 1, 0);
		simulation.setSelectedBody(body);

		assertSame(body, simulation.getSelectedBodyValue());
		//the selection is published through the observable flow
		assertSame(body, simulation.getSelectedBody().getValue());
	}

	@Test
	public void setReferenceBodyDispatchesModelEvent() {
		Universe universe = universeWithTwoBodies();
		simulation.setUniverse(universe);
		Body reference = universe.getBodies().getFirst();

		simulation.setReferenceBody(reference);

		assertSame(reference, simulation.getReferenceBody());
		assertSame(reference, listener.lastReferenceBody);
	}

	@Test
	public void collisionTransfersReferenceBodyToSurvivor() {
		Universe universe = universeWithTwoBodies();
		simulation.setUniverse(universe);
		Body heavy = universe.getBodies().stream().filter(body -> body.getName().equals("Heavy")).findFirst().orElseThrow();
		Body light = universe.getBodies().stream().filter(body -> body.getName().equals("Light")).findFirst().orElseThrow();
		simulation.setReferenceBody(light);

		simulation.step();

		//the light body is absorbed, so the reference moves to the surviving heavy body
		assertSame(heavy, simulation.getReferenceBody());
		assertSame(heavy, listener.lastReferenceBody);
	}

	@Test
	public void setUniverseClearsReferenceBody() {
		Universe universe = universeWithTwoBodies();
		simulation.setUniverse(universe);
		simulation.setReferenceBody(universe.getBodies().getFirst());

		simulation.setUniverse(universeWithTwoBodies());

		assertNull(simulation.getReferenceBody());
	}

	@Test
	public void stepAdvancesUniverseAndPauses() {
		Universe universe = new Universe();
		universe.setTimeUnit(0.5);
		simulation.setUniverse(universe);
		simulation.setRunning(true);

		simulation.step();

		assertFalse("Stepping pauses the simulation", simulation.isRunning());
		assertEquals(0.5, simulation.getElapsedTimeValue(), 1e-9);
		//the advanced time is published through the observable flow
		assertEquals(0.5, simulation.getElapsedTime().getValue(), 1e-9);
	}

	@Test
	public void stepDispatchesCollisionEventsToListeners() {
		simulation.setUniverse(universeWithTwoBodies());

		simulation.step();

		assertEquals(1, listener.destroyedBodies.size());
		assertEquals("Light", listener.destroyedBodies.getFirst().getName());
		assertEquals(1, listener.explosions.size());
	}

	@Test
	public void destroyingSelectedBodyClearsSelection() {
		Universe universe = universeWithTwoBodies();
		simulation.setUniverse(universe);
		Body light = universe.getBodies().stream().filter(body -> body.getName().equals("Light")).findFirst().orElseThrow();
		simulation.setSelectedBody(light);

		simulation.step();

		//selection is cleared, and the cleared value is published through the observable flow
		assertNull("Selection is cleared when the selected body is absorbed", simulation.getSelectedBodyValue());
		assertNull(simulation.getSelectedBody().getValue());
	}

	@Test
	public void stepReportsOverflowToListeners() {
		Universe universe = new Universe();
		universe.setGravityConstant(0);
		universe.addBody(new Body("Runaway", 1, 1, 0), new Coordinate(2e30, 0), Vector.VECTOR_NULL);
		simulation.setUniverse(universe);

		simulation.step();

		assertTrue(listener.overflowCount > 0);
	}

	@Test
	public void removedListenerReceivesNoFurtherEvents() {
		simulation.setUniverse(new Universe());
		listener.changedUniverse = null;
		simulation.removeListener(listener);

		simulation.setUniverse(new Universe());

		assertNull(listener.changedUniverse);
	}

	private static final class RecordingListener implements Simulation.Listener {

		private final List<Body> destroyedBodies = new ArrayList<>();
		private final List<Explosion> explosions = new ArrayList<>();
		private Universe changedUniverse;
		private Body lastReferenceBody;
		private int overflowCount;

		@Override
		public void onCollision(Body destroyedBody, Body survivingBody, Explosion explosion) {
			destroyedBodies.add(destroyedBody);
			explosions.add(explosion);
		}

		@Override
		public void onReferenceBodyChanged(Body previousReferenceBody, Body referenceBody) {
			lastReferenceBody = referenceBody;
		}

		@Override
		public void onOverflow() {
			overflowCount++;
		}

		@Override
		public void onUniverseChanged(Universe universe) {
			changedUniverse = universe;
		}
	}
}
