package name.matco.universe.model;

import java.util.Locale;

/**
 * Represents a 2D coordinate with x and y values.
 */
public record Coordinate(double x, double y) {

	public static final Coordinate ORIGIN = new Coordinate(0, 0);

	@Override
	public String toString() {
		return String.format(Locale.getDefault(), "(%.1f,%.1f)", x, y);
	}

	public double getDistanceTo(final Coordinate position) {
		return Math.hypot(x() - position.x(), y() - position.y());
	}

	public Coordinate withTranslation(final Vector vector) {
		return new Coordinate(x + vector.xComponent(), y + vector.yComponent());
	}
}
