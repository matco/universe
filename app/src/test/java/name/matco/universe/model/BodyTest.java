package name.matco.universe.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BodyTest {

	private static final double DELTA = 1e-9;
	private static final int BLUE = 0xFF0000FF;

	private Body newBody() {
		return new Body("Earth", 6.371e6, 5.972e24, BLUE);
	}

	@Test
	public void constructorStoresValues() {
		Body body = newBody();
		assertEquals("Earth", body.getName());
		assertEquals(6.371e6, body.getRadius(), DELTA);
		assertEquals(5.972e24, body.getMass(), DELTA);
		assertEquals(BLUE, body.getColor());
	}

	@Test
	public void defaultsToOriginWithNoMotion() {
		Body body = newBody();
		assertEquals(Coordinate.ORIGIN, body.getPosition());
		assertEquals(Vector.VECTOR_NULL, body.getVelocity());
		assertEquals(Vector.VECTOR_NULL, body.getAcceleration());
		assertTrue(body.getHistory().isEmpty());
	}

	@Test
	public void emptyNameIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> new Body("", 1, 1, 0));
		assertThrows(IllegalArgumentException.class, () -> new Body("   ", 1, 1, 0));
	}

	@Test
	public void nonPositiveRadiusIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> new Body("x", 0, 1, 0));
		assertThrows(IllegalArgumentException.class, () -> new Body("x", -1, 1, 0));
	}

	@Test
	public void nonPositiveMassIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> new Body("x", 1, 0, 0));
		assertThrows(IllegalArgumentException.class, () -> new Body("x", 1, -1, 0));
	}

	@Test
	public void settersUpdateProperties() {
		Body body = newBody();
		body.setRadius(1);
		body.setMass(2);
		body.setPosition(new Coordinate(3, 4));
		body.setVelocity(new Vector(5, 6));
		body.setAcceleration(new Vector(7, 8));
		assertEquals(1d, body.getRadius(), DELTA);
		assertEquals(2d, body.getMass(), DELTA);
		assertEquals(new Coordinate(3, 4), body.getPosition());
		assertEquals(new Vector(5, 6), body.getVelocity());
		assertEquals(new Vector(7, 8), body.getAcceleration());
	}

	@Test
	public void distanceToOtherBody() {
		Body a = newBody();
		Body b = newBody();
		a.setPosition(new Coordinate(0, 0));
		b.setPosition(new Coordinate(3, 4));
		assertEquals(5d, a.getDistanceTo(b), DELTA);
	}

	@Test
	public void isOverReturnsTrueWithinRadius() {
		Body body = new Body("x", 10, 1, 0);
		body.setPosition(new Coordinate(0, 0));
		assertTrue(body.isOver(new Coordinate(5, 0)));
		assertTrue(body.isOver(new Coordinate(0, 0)));
	}

	@Test
	public void isOverReturnsFalseBeyondRadius() {
		Body body = new Body("x", 10, 1, 0);
		body.setPosition(new Coordinate(0, 0));
		assertFalse(body.isOver(new Coordinate(20, 0)));
		//strictly less than radius, so a point exactly on the surface is not "over"
		assertFalse(body.isOver(new Coordinate(10, 0)));
	}

	@Test
	public void updateVelocityAppliesAccelerationOverTime() {
		Body body = new Body("x", 1, 1, 0);
		body.setVelocity(new Vector(1, 2));
		body.setAcceleration(new Vector(3, 4));
		body.updateVelocity(2f);
		assertEquals(new Vector(7, 10), body.getVelocity());
	}

	@Test
	public void updatePositionAppliesVelocityOverTimeAndRecordsHistory() {
		Body body = new Body("x", 1, 1, 0);
		body.setPosition(new Coordinate(1, 1));
		body.setVelocity(new Vector(2, 3));
		body.updatePosition(2f);
		assertEquals(new Coordinate(5, 7), body.getPosition());
		assertEquals(1, body.getHistory().size());
		assertEquals(new Coordinate(5, 7), body.getHistory().peekFirst());
	}

	@Test
	public void addToHistoryKeepsNewestAtFrontAndDropsOldestBeyondCap() {
		Body body = new Body("x", 1, 1, 0);
		for(int i = 0; i < Body.HISTORY_SIZE + 5; i++) {
			body.addToHistory(new Coordinate(i, 0));
		}
		assertEquals(Body.HISTORY_SIZE, body.getHistory().size());
		//newest point is at the front
		assertEquals(new Coordinate(Body.HISTORY_SIZE + 4, 0), body.getHistory().peekFirst());
		//only the HISTORY_SIZE newest points are kept, so the oldest kept is the 6th point added (index 5)
		assertEquals(new Coordinate(5, 0), body.getHistory().peekLast());
	}

	@Test
	public void addToHistoryDropsOldestBeyondCap() {
		Body body = new Body("x", 1, 1, 0);
		for(int i = 0; i < Body.HISTORY_SIZE + 5; i++) {
			body.addToHistory(new Coordinate(i, 0));
		}
		assertEquals(Body.HISTORY_SIZE, body.getHistory().size());
		//newest is at the front
		assertEquals(new Coordinate(Body.HISTORY_SIZE + 4, 0), body.getHistory().peekFirst());
	}

	@Test
	public void clearHistoryEmptiesTheDeque() {
		Body body = new Body("x", 1, 1, 0);
		body.addToHistory(new Coordinate(1, 2));
		body.addToHistory(new Coordinate(3, 4));
		body.clearHistory();
		assertTrue(body.getHistory().isEmpty());
	}

	@Test
	public void toStringContainsName() {
		Body body = newBody();
		assertTrue(body.toString().contains("Earth"));
	}

	@Test
	public void bodiesAreDistinctInstances() {
		Body a = newBody();
		Body b = newBody();
		assertNotEquals(a, b);
	}
}
