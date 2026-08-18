package name.matco.universe.model;

import java.util.Locale;

/**
 * Represents a bound vector, which is a combination of a vector and a point of application.
 */
public record BoundVector(Coordinate origin, Vector vector) {

	@Override
	public String toString() {
		return String.format(Locale.getDefault(), "Origin %s | Vector %s", origin, vector);
	}

	public Coordinate getEnd() {
		return origin.withTranslation(vector);
	}
}
