package name.matco.universe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Parcel;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import name.matco.universe.model.Body;
import name.matco.universe.model.Coordinate;
import name.matco.universe.model.Universe;
import name.matco.universe.model.Vector;

@RunWith(RobolectricTestRunner.class)
public class SavedUniverseTest {

	private static final double DELTA = 1e-9;

	private SavedUniverse roundTrip(SavedUniverse saved) {
		Parcel parcel = Parcel.obtain();
		try {
			saved.writeToParcel(parcel, 0);
			parcel.setDataPosition(0);
			return SavedUniverse.CREATOR.createFromParcel(parcel);
		}
		finally {
			parcel.recycle();
		}
	}

	private Universe roundTrip(Universe universe) {
		return roundTrip(new SavedUniverse(universe, null)).universe();
	}

	@Test
	public void restoresUniverseSettings() {
		Universe universe = new Universe();
		universe.setGravityConstant(1.5);
		universe.setTimeUnit(0.5f);
		universe.addBody(new Body("A", 1, 2, 0), Coordinate.ORIGIN, Vector.VECTOR_NULL);
		universe.update();

		Universe restored = roundTrip(universe);
		assertEquals(1.5, restored.getGravityConstant(), DELTA);
		assertEquals(0.5f, restored.getTimeUnit(), 0f);
		assertEquals(universe.getElapsedTime(), restored.getElapsedTime(), DELTA);
	}

	@Test
	public void restoresBodiesWithTheirKinematics() {
		Universe universe = new Universe();
		Body body = new Body("Mars", 3.389e6, 6.39e23, 0xFFFF0000);
		universe.addBody(body, new Coordinate(1, 2), new Vector(3, 4));
		body.setAcceleration(new Vector(5, 6));

		Body restored = roundTrip(universe).getBodies().getFirst();
		assertEquals("Mars", restored.getName());
		assertEquals(3.389e6, restored.getRadius(), DELTA);
		assertEquals(6.39e23, restored.getMass(), DELTA);
		assertEquals(0xFFFF0000, restored.getColor());
		assertEquals(new Coordinate(1, 2), restored.getPosition());
		assertEquals(new Vector(3, 4), restored.getVelocity());
		assertEquals(new Vector(5, 6), restored.getAcceleration());
	}

	@Test
	public void restoresReferenceBody() {
		Universe universe = new Universe();
		universe.addBody(new Body("A", 1, 2, 0), new Coordinate(1, 1), Vector.VECTOR_NULL);
		Body reference = new Body("B", 1, 3, 0);
		universe.addBody(reference, new Coordinate(1e6, 1e6), Vector.VECTOR_NULL);

		SavedUniverse restored = roundTrip(new SavedUniverse(universe, reference));
		assertNotNull(restored.referenceBody());
		assertEquals("B", restored.referenceBody().getName());
	}

	@Test
	public void restoresMissingReferenceBodyAsNull() {
		assertNull(roundTrip(new SavedUniverse(new Universe(), null)).referenceBody());
	}

	@Test
	public void doesNotSaveTrails() {
		Universe universe = new Universe();
		Body body = new Body("A", 1, 2, 0);
		universe.addBody(body, Coordinate.ORIGIN, Vector.VECTOR_NULL);
		universe.update();
		assertFalse(body.getHistory().isEmpty());

		assertTrue(roundTrip(universe).getBodies().getFirst().getHistory().isEmpty());
	}
}
