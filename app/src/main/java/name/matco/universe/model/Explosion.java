package name.matco.universe.model;

/**
 * Represents an explosion effect that occurs when bodies collide.
 * The explosion expands from nothing to its maximum radius over a duration expressed in universe time,
 * so it ages with the simulation: it freezes when the simulation is paused and fades faster when the simulation is sped up.
 */
public record Explosion(Coordinate origin, double maxRadius, double duration, double startTime) {

	/**
	 * Returns how far the explosion has progressed, from 0 (just started) to 1 (fully expanded), given the universe's current age.
	 */
	public double getProgress(double universeAge) {
		return Math.clamp((universeAge - startTime) / duration, 0.0, 1.0);
	}

	public double getRadius(double universeAge) {
		return maxRadius * getProgress(universeAge);
	}

	public boolean isFinished(double universeAge) {
		return universeAge - startTime >= duration;
	}
}
