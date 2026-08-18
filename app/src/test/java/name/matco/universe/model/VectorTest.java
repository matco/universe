package name.matco.universe.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VectorTest {

	private static final double DELTA = 1e-9;

	@Test
	public void nullVectorHasZeroComponents() {
		assertEquals(0d, Vector.VECTOR_NULL.xComponent(), DELTA);
		assertEquals(0d, Vector.VECTOR_NULL.yComponent(), DELTA);
		assertTrue(Vector.VECTOR_NULL.isNull());
	}

	@Test
	public void nonNullVectorReportsNotNull() {
		assertFalse(new Vector(1, 0).isNull());
		assertFalse(new Vector(0, 1).isNull());
	}

	@Test
	public void constructorFromTwoPointsComputesDifference() {
		Vector vector = new Vector(new Coordinate(1, 2), new Coordinate(4, 6));
		assertEquals(3d, vector.xComponent(), DELTA);
		assertEquals(4d, vector.yComponent(), DELTA);
	}

	@Test
	public void normIsEuclidean() {
		assertEquals(5d, new Vector(3, 4).getNorm(), DELTA);
		assertEquals(0d, Vector.VECTOR_NULL.getNorm(), DELTA);
	}

	@Test
	public void withNormRescalesVector() {
		Vector rescaled = new Vector(3, 4).withNorm(10);
		assertEquals(10d, rescaled.getNorm(), DELTA);
		assertEquals(6d, rescaled.xComponent(), DELTA);
		assertEquals(8d, rescaled.yComponent(), DELTA);
	}

	@Test
	public void withNormRejectsZeroVector() {
		assertThrows(ArithmeticException.class, () -> Vector.VECTOR_NULL.withNorm(1));
	}

	@Test
	public void withNormZeroYieldsZeroVector() {
		Vector rescaled = new Vector(3, 4).withNorm(0);
		assertEquals(0d, rescaled.getNorm(), DELTA);
	}

	@Test
	public void withMultiplicationScalesBothComponents() {
		Vector scaled = new Vector(2, -3).withMultiplication(2.5);
		assertEquals(5d, scaled.xComponent(), DELTA);
		assertEquals(-7.5, scaled.yComponent(), DELTA);
	}

	@Test
	public void withMultiplicationByZeroYieldsNullVector() {
		assertTrue(new Vector(5, -3).withMultiplication(0).isNull());
	}

	@Test
	public void withAdditionAddsComponents() {
		Vector sum = new Vector(1, 2).withAddition(new Vector(3, -1));
		assertEquals(4d, sum.xComponent(), DELTA);
		assertEquals(1d, sum.yComponent(), DELTA);
	}

	@Test
	public void withAdditionOfInverseIsNull() {
		Vector vector = new Vector(2.5, -3.75);
		assertTrue(vector.withAddition(vector.withInversion()).isNull());
	}

	@Test
	public void withInversionNegatesBothComponents() {
		Vector inverted = new Vector(2, -3).withInversion();
		assertEquals(-2d, inverted.xComponent(), DELTA);
		assertEquals(3d, inverted.yComponent(), DELTA);
	}

	@Test
	public void withRotationByZeroIsIdentity() {
		Vector rotated = new Vector(1, 0).withRotation(0);
		assertEquals(1d, rotated.xComponent(), DELTA);
		assertEquals(0d, rotated.yComponent(), DELTA);
	}

	@Test
	public void withRotationByHalfPi() {
		Vector rotated = new Vector(1, 0).withRotation(Math.PI / 2);
		assertEquals(0d, rotated.xComponent(), 1e-9);
		assertEquals(1d, rotated.yComponent(), 1e-9);
	}

	@Test
	public void withRotationByPiInvertsVector() {
		Vector rotated = new Vector(2, 3).withRotation(Math.PI);
		assertEquals(-2d, rotated.xComponent(), 1e-9);
		assertEquals(-3d, rotated.yComponent(), 1e-9);
	}

	@Test
	public void withRotationPreservesNorm() {
		Vector vector = new Vector(3, 4);
		Vector rotated = vector.withRotation(1.234);
		assertEquals(vector.getNorm(), rotated.getNorm(), 1e-9);
	}

	@Test
	public void toStringContainsBothComponents() {
		String rendered = new Vector(1.2, 3.4).toString();
		if(!rendered.contains("1") || !rendered.contains("3")) {
			throw new AssertionError("Unexpected format: " + rendered);
		}
	}
}
