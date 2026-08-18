package name.matco.universe.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.util.List;
import java.util.Optional;

public class UniverseTest {

	private static final double DELTA = 1e-9;

	private Universe universe;

	@Before
	public void setUp() {
		universe = new Universe();
	}

	private static boolean isOverflow(List<Universe.Event> events) {
		return events.stream().anyMatch(event -> event instanceof Universe.Event.Overflow);
	}

	@Test
	public void hasDefaultGravityAndTimeUnit() {
		assertEquals(6.6743e-11, universe.getGravityConstant(), 1e-20);
		assertEquals(1f, universe.getTimeUnit(), 0f);
		assertEquals(0d, universe.getElapsedTime(), DELTA);
	}

	@Test
	public void gravityConstantIsMutable() {
		universe.setGravityConstant(1);
		assertEquals(1d, universe.getGravityConstant(), DELTA);
	}

	@Test
	public void timeUnitIsMutable() {
		universe.setTimeUnit(2.5f);
		assertEquals(2.5f, universe.getTimeUnit(), 0f);
	}

	@Test
	public void newUniverseHasNoBodiesOrExplosions() {
		assertTrue(universe.getBodies().isEmpty());
		assertTrue(universe.getExplosions().isEmpty());
	}

	@Test
	public void addBodyStoresPositionAndVelocity() {
		Body body = new Body("A", 1, 1, 0);
		Coordinate position = new Coordinate(3, 4);
		Vector velocity = new Vector(1, 0);
		universe.addBody(body, position, velocity);

		assertEquals(1, universe.getBodies().size());
		assertSame(body, universe.getBodies().getFirst());
		assertEquals(position, body.getPosition());
		assertEquals(velocity, body.getVelocity());
	}

	@Test
	public void bodiesListIsUnmodifiable() {
		assertThrows(UnsupportedOperationException.class, () -> universe.getBodies().add(new Body("A", 1, 1, 0)));
	}

	@Test
	public void explosionsListIsUnmodifiable() {
		assertThrows(UnsupportedOperationException.class, () -> universe.getExplosions().add(new Explosion(Coordinate.ORIGIN, 1, 1f, 0d)));
	}

	@Test
	public void duplicateBodyNamesAreRejected() {
		universe.addBody(new Body("Sun", 1, 1, 0), Coordinate.ORIGIN, Vector.VECTOR_NULL);
		assertThrows(
			IllegalArgumentException.class,
			() -> universe.addBody(new Body("Sun", 1, 1, 0), Coordinate.ORIGIN, Vector.VECTOR_NULL)
		);
	}

	@Test
	public void getBodyReturnsBodyContainingPosition() {
		Body body = new Body("A", 10, 1, 0);
		universe.addBody(body, new Coordinate(0, 0), Vector.VECTOR_NULL);
		Optional<Body> found = universe.getBody(new Coordinate(5, 0));
		assertTrue(found.isPresent());
		assertSame(body, found.get());
	}

	@Test
	public void getBodyReturnsEmptyWhenNoneMatches() {
		universe.addBody(new Body("A", 10, 1, 0), Coordinate.ORIGIN, Vector.VECTOR_NULL);
		assertFalse(universe.getBody(new Coordinate(100, 100)).isPresent());
	}

	@Test
	public void getClosestBodyReturnsWithinToleranceOnly() {
		Body near = new Body("Near", 1, 1, 0);
		Body far = new Body("Far", 1, 1, 0);
		universe.addBody(near, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(far, new Coordinate(1000, 0), Vector.VECTOR_NULL);

		//tolerance 5 around a point at (3, 0): only "near" is within its radius(1) + tolerance(5) = 6
		Optional<Body> closest = universe.getClosestBody(new Coordinate(3, 0), 5);
		assertTrue(closest.isPresent());
		assertSame(near, closest.get());
	}

	@Test
	public void getClosestBodyPicksNearestOfMultipleCandidates() {
		Body a = new Body("A", 1, 1, 0);
		Body b = new Body("B", 1, 1, 0);
		universe.addBody(a, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(b, new Coordinate(10, 0), Vector.VECTOR_NULL);

		//point at (7, 0) with big tolerance: both are within tolerance, but B is closer
		Optional<Body> closest = universe.getClosestBody(new Coordinate(7, 0), 100);
		assertTrue(closest.isPresent());
		assertSame(b, closest.get());
	}

	@Test
	public void getClosestBodyReturnsEmptyWhenNothingWithinTolerance() {
		universe.addBody(new Body("A", 1, 1, 0), new Coordinate(0, 0), Vector.VECTOR_NULL);
		assertFalse(universe.getClosestBody(new Coordinate(1000, 0), 1).isPresent());
	}

	@Test
	public void gravitationalForceFollowsNewton() {
		universe.setGravityConstant(1);
		Body a = new Body("A", 1, 10, 0);
		Body b = new Body("B", 1, 20, 0);
		//place them 10 apart along the x-axis; radii sum = 2, so effective distance = 10
		universe.addBody(a, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(b, new Coordinate(10, 0), Vector.VECTOR_NULL);

		Vector force = universe.getGravitationalForce(a, b);
		//F = G*m1*m2 / r^2 = 1 * 10 * 20 / 100 = 2, pointing from a to b (positive x)
		assertEquals(2d, force.getNorm(), DELTA);
		assertEquals(2d, force.xComponent(), DELTA);
		assertEquals(0d, force.yComponent(), DELTA);
	}

	@Test
	public void gravitationalForceIsZeroWhenBodiesShareCoordinates() {
		Body a = new Body("A", 1, 1, 0);
		Body b = new Body("B", 1, 1, 0);
		universe.addBody(a, new Coordinate(5, 5), Vector.VECTOR_NULL);
		universe.addBody(b, new Coordinate(5, 5), Vector.VECTOR_NULL);
		assertEquals(Vector.VECTOR_NULL, universe.getGravitationalForce(a, b));
	}

	@Test
	public void gravitationalForceClampsToSurfaceContact() {
		//when bodies overlap, effective distance is the sum of radii
		universe.setGravityConstant(1);
		Body a = new Body("A", 5, 10, 0);
		Body b = new Body("B", 5, 20, 0);
		//distance = 1, but sum of radii = 10, so effective distance = 10 and F = 1*10*20/100 = 2
		universe.addBody(a, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(b, new Coordinate(1, 0), Vector.VECTOR_NULL);
		assertEquals(2d, universe.getGravitationalForce(a, b).getNorm(), DELTA);
	}

	@Test
	public void updateAdvancesElapsedTime() {
		universe.setTimeUnit(0.5f);
		assertFalse(isOverflow(universe.update()));
		assertEquals(0.5, universe.getElapsedTime(), DELTA);
		assertFalse(isOverflow(universe.update()));
		assertEquals(1.0, universe.getElapsedTime(), DELTA);
	}

	@Test
	public void updateAppliesVelocityToPosition() {
		//no gravity: a moving body drifts in a straight line
		universe.setGravityConstant(0);
		Body body = new Body("A", 1, 1, 0);
		universe.addBody(body, new Coordinate(0, 0), new Vector(1, 2));
		universe.update();
		assertEquals(new Coordinate(1, 2), body.getPosition());
	}

	@Test
	public void updateProducesGravitationalPull() {
		//two identical bodies attract each other symmetrically
		universe.setGravityConstant(1);
		Body a = new Body("A", 1, 1000, 0);
		Body b = new Body("B", 1, 1000, 0);
		universe.addBody(a, new Coordinate(-100, 0), Vector.VECTOR_NULL);
		universe.addBody(b, new Coordinate(100, 0), Vector.VECTOR_NULL);
		universe.update();
		//by symmetry, x-velocities must be opposite
		assertEquals(a.getVelocity().xComponent(), -b.getVelocity().xComponent(), DELTA);
		assertTrue(a.getVelocity().xComponent() > 0);
		assertTrue(b.getVelocity().xComponent() < 0);
	}

	@Test
	public void collisionDestroysLighterBodyAndCreatesExplosion() {
		Body heavy = new Body("Heavy", 1, 100, 0);
		Body light = new Body("Light", 1, 1, 0);
		universe.addBody(heavy, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(light, new Coordinate(1, 0), Vector.VECTOR_NULL);
		//neutralize gravity for this test: bodies are already overlapping (distance < sum of radii)
		universe.setGravityConstant(0);
		universe.update();

		assertEquals(1, universe.getBodies().size());
		assertSame(heavy, universe.getBodies().getFirst());
		assertEquals(1, universe.getExplosions().size());
	}

	@Test
	public void collisionGeneratesCollisionEvent() {
		universe.setGravityConstant(0);
		Body heavy = new Body("Heavy", 1, 100, 0);
		Body light = new Body("Light", 1, 1, 0);
		universe.addBody(heavy, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(light, new Coordinate(1, 0), Vector.VECTOR_NULL);

		Universe.Event.Collision collision = universe.update().stream()
				.filter(event -> event instanceof Universe.Event.Collision)
				.map(event -> (Universe.Event.Collision) event)
				.findFirst()
				.orElseThrow();

		assertSame(light, collision.destroyedBody());
		assertSame(heavy, collision.survivingBody());
		assertSame(universe.getExplosions().getFirst(), collision.explosion());
	}

	@Test
	public void collisionConservesMomentum() {
		//two equal masses moving toward each other with equal speeds: resulting velocity should be zero
		universe.setGravityConstant(0);
		Body a = new Body("A", 1, 10, 0);
		Body b = new Body("B", 1, 10, 0);
		universe.addBody(a, new Coordinate(0, 0), new Vector(1, 0));
		universe.addBody(b, new Coordinate(1, 0), new Vector(-1, 0));
		universe.update();

		assertEquals(1, universe.getBodies().size());
		Body survivor = universe.getBodies().getFirst();
		//the pre-collision positions were updated by their own velocity first; but momentum after collision balances
		//initial momentum p = 10*1 + 10*(-1) = 0, total mass = 20, so v = 0
		assertEquals(0d, survivor.getVelocity().xComponent(), DELTA);
		assertEquals(0d, survivor.getVelocity().yComponent(), DELTA);
	}

	@Test
	public void collisionIncreasesSurvivorMassAndRadius() {
		universe.setGravityConstant(0);
		Body heavy = new Body("Heavy", 3, 100, 0);
		Body light = new Body("Light", 4, 20, 0);
		universe.addBody(heavy, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(light, new Coordinate(1, 0), Vector.VECTOR_NULL);
		universe.update();

		Body survivor = universe.getBodies().getFirst();
		//COLLISION_ABSORPTION_PERCENTAGE = 0.5: new mass = 100 + 20*0.5 = 110
		assertEquals(110d, survivor.getMass(), DELTA);
		//new radius = sqrt(3^2 + 4^2 * 0.5) = sqrt(9 + 8) = sqrt(17)
		assertEquals(Math.sqrt(17), survivor.getRadius(), DELTA);
	}

	@Test
	public void collisionWithEqualMassKeepsFirstBody() {
		universe.setGravityConstant(0);
		Body first = new Body("First", 1, 10, 0);
		Body second = new Body("Second", 1, 10, 0);
		universe.addBody(first, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(second, new Coordinate(1, 0), Vector.VECTOR_NULL);
		universe.update();

		assertEquals(1, universe.getBodies().size());
		assertSame(first, universe.getBodies().getFirst());
	}

	@Test
	public void updateReturnsOverflowOnNotANumberPosition() {
		universe.setGravityConstant(0);
		Body body = new Body("Broken", 1, 1, 0);
		universe.addBody(body, new Coordinate(Double.NaN, 0), Vector.VECTOR_NULL);
		assertTrue(isOverflow(universe.update()));
	}

	@Test
	public void updateReturnsOverflowAndStopsClockOnOverflow() {
		universe.setGravityConstant(0);
		Body body = new Body("Runaway", 1, 1, 0);
		universe.addBody(body, new Coordinate(2e30, 0), Vector.VECTOR_NULL);
		//time does not advance because overflow is detected before the clock update
		double before = universe.getElapsedTime();
		assertTrue(isOverflow(universe.update()));
		assertEquals(before, universe.getElapsedTime(), DELTA);
	}

	@Test
	public void explosionsAgeAndAreRemovedWhenFinished() {
		universe.setGravityConstant(0);
		universe.setTimeUnit(1f);
		Body a = new Body("A", 1, 100, 0);
		Body b = new Body("B", 1, 1, 0);
		universe.addBody(a, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(b, new Coordinate(1, 0), Vector.VECTOR_NULL);
		//tick once: collision happens and produces an explosion (duration = 1 * 60 = 60)
		universe.update();
		assertEquals(1, universe.getExplosions().size());
		//advance until explosion is finished
		for(int i = 0; i < 60; i++) {
			universe.update();
		}
		assertTrue(universe.getExplosions().isEmpty());
	}

	@Test
	public void multipleBodiesCanCoexistBeforeCollision() {
		universe.setGravityConstant(0);
		Body a = new Body("A", 1, 1, 0);
		Body b = new Body("B", 1, 1, 0);
		Body c = new Body("C", 1, 1, 0);
		universe.addBody(a, new Coordinate(-100, 0), Vector.VECTOR_NULL);
		universe.addBody(b, new Coordinate(0, 0), Vector.VECTOR_NULL);
		universe.addBody(c, new Coordinate(100, 0), Vector.VECTOR_NULL);
		universe.update();

		List<Body> bodies = universe.getBodies();
		assertEquals(3, bodies.size());
	}
}
