package name.matco.universe.model;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BoundVectorTest {

	private static final double DELTA = 1e-9;

	@Test
	public void exposesOriginAndVector() {
		Coordinate origin = new Coordinate(1, 2);
		Vector vector = new Vector(3, 4);
		BoundVector bound = new BoundVector(origin, vector);
		assertEquals(origin, bound.origin());
		assertEquals(vector, bound.vector());
	}

	@Test
	public void endEqualsOriginTranslatedByVector() {
		BoundVector bound = new BoundVector(new Coordinate(1, 2), new Vector(3, 4));
		Coordinate end = bound.getEnd();
		assertEquals(4d, end.x(), DELTA);
		assertEquals(6d, end.y(), DELTA);
	}

	@Test
	public void endWithNullVectorEqualsOrigin() {
		Coordinate origin = new Coordinate(5, -1);
		BoundVector bound = new BoundVector(origin, Vector.VECTOR_NULL);
		assertEquals(origin, bound.getEnd());
	}

	@Test
	public void toStringContainsMarkers() {
		String rendered = new BoundVector(new Coordinate(1, 2), new Vector(3, 4)).toString();
		if(!rendered.contains("Origin") || !rendered.contains("Vector")) {
			throw new AssertionError("Unexpected format: " + rendered);
		}
	}

	@Test
	public void recordEquality() {
		BoundVector a = new BoundVector(new Coordinate(1, 2), new Vector(3, 4));
		BoundVector b = new BoundVector(new Coordinate(1, 2), new Vector(3, 4));
		assertEquals(a, b);
	}
}
