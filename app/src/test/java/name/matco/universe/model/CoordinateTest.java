package name.matco.universe.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;

import org.junit.Test;

public class CoordinateTest {

	private static final double DELTA = 1e-9;

	@Test
	public void originIsAtZero() {
		assertEquals(0d, Coordinate.ORIGIN.x(), DELTA);
		assertEquals(0d, Coordinate.ORIGIN.y(), DELTA);
	}

	@Test
	public void componentsAreExposed() {
		Coordinate coordinate = new Coordinate(3.5, -2.25);
		assertEquals(3.5, coordinate.x(), DELTA);
		assertEquals(-2.25, coordinate.y(), DELTA);
	}

	@Test
	public void distanceToSelfIsZero() {
		Coordinate coordinate = new Coordinate(10, -5);
		assertEquals(0d, coordinate.getDistanceTo(coordinate), DELTA);
	}

	@Test
	public void distanceIsEuclidean() {
		Coordinate a = new Coordinate(0, 0);
		Coordinate b = new Coordinate(3, 4);
		assertEquals(5d, a.getDistanceTo(b), DELTA);
		assertEquals(5d, b.getDistanceTo(a), DELTA);
	}

	@Test
	public void distanceHandlesNegativeCoordinates() {
		Coordinate a = new Coordinate(-1, -1);
		Coordinate b = new Coordinate(2, 3);
		assertEquals(5d, a.getDistanceTo(b), DELTA);
	}

	@Test
	public void translationAddsVectorComponents() {
		Coordinate start = new Coordinate(1, 2);
		Vector vector = new Vector(3, 4);
		Coordinate translated = start.withTranslation(vector);
		assertEquals(4d, translated.x(), DELTA);
		assertEquals(6d, translated.y(), DELTA);
	}

	@Test
	public void translationReturnsNewInstance() {
		Coordinate start = new Coordinate(1, 2);
		Coordinate translated = start.withTranslation(new Vector(1, 1));
		assertNotSame(start, translated);
		//original is not mutated
		assertEquals(1d, start.x(), DELTA);
		assertEquals(2d, start.y(), DELTA);
	}

	@Test
	public void translationByNullVectorLeavesCoordinateUnchanged() {
		Coordinate start = new Coordinate(1.5, -2.5);
		Coordinate translated = start.withTranslation(Vector.VECTOR_NULL);
		assertEquals(start, translated);
	}

	@Test
	public void toStringContainsBothComponents() {
		String rendered = new Coordinate(1.234, -5.678).toString();
		//formatting depends on default locale but must contain both integer parts
		if(!rendered.contains("1") || !rendered.contains("5")) {
			throw new AssertionError("Unexpected format: " + rendered);
		}
	}

	@Test
	public void recordEquality() {
		assertEquals(new Coordinate(1, 2), new Coordinate(1, 2));
	}
}
