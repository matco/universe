package name.matco.universe.model;

import java.util.Locale;

/**
 * Represents a 2D vector with x and y components.
 */
public record Vector(double xComponent, double yComponent) {

	public static final Vector VECTOR_NULL = new Vector(0, 0);

	public Vector(final Coordinate startPosition, final Coordinate stopPosition) {
		this(stopPosition.x() - startPosition.x(), stopPosition.y() - startPosition.y());
	}

	@Override
	public String toString() {
		return String.format(Locale.getDefault(), "(%.1f,%.1f)", xComponent, yComponent);
	}

	public boolean isNull() {
		return xComponent == 0 && yComponent == 0;
	}

	public double getNorm() {
		return Math.hypot(xComponent, yComponent);
	}

	public Vector withNorm(final double norm) {
		double currentNorm = getNorm();
		if(currentNorm == 0) {
			throw new ArithmeticException("Cannot set norm on a zero vector");
		}
		double factor = norm / currentNorm;
		return new Vector(xComponent * factor, yComponent * factor);
	}

	public Vector withMultiplication(final double factor) {
		return new Vector(xComponent * factor, yComponent * factor);
	}

	public Vector withAddition(final Vector vector) {
		return new Vector(xComponent + vector.xComponent, yComponent + vector.yComponent);
	}

	public Vector withRotation(final double angle) {
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		return new Vector(xComponent * cos - yComponent * sin, xComponent * sin + yComponent * cos);
	}

	public Vector withInversion() {
		return new Vector(-xComponent, -yComponent);
	}
}
