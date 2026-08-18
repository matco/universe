package name.matco.universe.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ExplosionTest {

	private static final double DELTA = 1e-9;

	@Test
	public void newExplosionStartsAtZeroProgress() {
		Explosion explosion = new Explosion(new Coordinate(1, 2), 10, 60f, 0d);
		assertEquals(0d, explosion.getProgress(0d), DELTA);
		assertEquals(0d, explosion.getRadius(0d), DELTA);
		assertFalse(explosion.isFinished(0d));
	}

	@Test
	public void originIsExposed() {
		Coordinate origin = new Coordinate(7, -3);
		assertEquals(origin, new Explosion(origin, 5, 10f, 0d).origin());
	}

	@Test
	public void progressAdvancesWithUniverseAge() {
		Explosion explosion = new Explosion(Coordinate.ORIGIN, 10, 10f, 100d);
		assertEquals(0.5, explosion.getProgress(105d), DELTA);
		assertEquals(5d, explosion.getRadius(105d), DELTA);
		assertFalse(explosion.isFinished(105d));
	}

	@Test
	public void progressClampsToOne() {
		Explosion explosion = new Explosion(Coordinate.ORIGIN, 10, 10f, 100d);
		assertEquals(1d, explosion.getProgress(120d), DELTA);
		assertEquals(10d, explosion.getRadius(120d), DELTA);
	}

	@Test
	public void isFinishedWhenAgeReachesDuration() {
		Explosion explosion = new Explosion(Coordinate.ORIGIN, 10, 10f, 100d);
		assertTrue(explosion.isFinished(110d));
	}

	@Test
	public void radiusGrowsLinearlyWithProgress() {
		Explosion explosion = new Explosion(Coordinate.ORIGIN, 100, 10f, 100d);
		assertEquals(25d, explosion.getRadius(102.5d), DELTA);
	}
}
