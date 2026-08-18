package name.matco.universe.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Represents the universe, containing bodies and explosions, and handles their interactions and physics updates.
 */
public class Universe {

	/**
	 * Reacts to model events. The universe never subscribes or dispatches itself: this interface only defines
	 * the callbacks that {@link Event}s dispatch to, so the mapping between an event and the method it invokes
	 * lives next to the event definition.
	 */
	public interface Listener {
		default void onCollision(Body destroyedBody, Body survivingBody, Explosion explosion) {}

		default void onOverflow() {}
	}

	/**
	 * Something that happened during a call to {@link #update()}.
	 * The universe never dispatches events itself: it collects them and returns them so the caller can
	 * deliver them on the thread of its choice, without holding any lock guarding the simulation.
	 */
	public sealed interface Event {
		void dispatch(Listener listener);

		record Collision(Body destroyedBody, Body survivingBody, Explosion explosion) implements Event {
			@Override
			public void dispatch(Listener listener) {
				listener.onCollision(destroyedBody, survivingBody, explosion);
			}
		}

		record Overflow() implements Event {
			@Override
			public void dispatch(Listener listener) {
				listener.onOverflow();
			}
		}
	}

	private static final Logger LOGGER = Logger.getLogger(Universe.class.getName());

	private static final double MAX_COORDINATE_VALUE = 1e30;

	private static final double COLLISION_ABSORPTION_PERCENTAGE = 0.5;

	//an explosion expands up to this multiple of the combined radii of the two colliding bodies
	private static final double EXPLOSION_RADIUS_FACTOR = 3.0;
	//an explosion lives for this many simulation steps, so its lifetime scales with the time unit of the universe
	private static final double EXPLOSION_DURATION_STEPS = 60d;

	private String name = "Universe";
	private double gravityConstant = 6.6743e-11;
	private double timeUnit = 1d;

	private double elapsedTime = 0;

	private final List<Body> bodies = new ArrayList<>();
	private final List<Explosion> explosions = new ArrayList<>();

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public double getGravityConstant() {
		return gravityConstant;
	}

	public void setGravityConstant(double gravityConstant) {
		this.gravityConstant = gravityConstant;
	}

	public double getTimeUnit() {
		return timeUnit;
	}

	public void setTimeUnit(double timeUnit) {
		this.timeUnit = timeUnit;
	}

	public double getElapsedTime() {
		return elapsedTime;
	}

	public void setElapsedTime(double elapsedTime) {
		this.elapsedTime = elapsedTime;
	}

	public List<Explosion> getExplosions() {
		return Collections.unmodifiableList(explosions);
	}

	public List<Body> getBodies() {
		return Collections.unmodifiableList(bodies);
	}

	public void addBody(final Body body, final Coordinate position, final Vector velocity) {
		for(Body existing : bodies) {
			if(existing.getName().equals(body.getName())) {
				throw new IllegalArgumentException("Duplicate body name: " + body.getName());
			}
		}
		body.setPosition(position);
		body.setVelocity(velocity);
		bodies.add(body);
	}

	public Optional<Body> getBody(final Coordinate position) {
		return bodies.stream().filter(b -> b.isOver(position)).findFirst();
	}

	/**
	 * Returns the body closest to the given position whose center lies within the body's radius plus the given tolerance.
	 * Both the position and the tolerance must be expressed in universe coordinates.
	 */
	public Optional<Body> getClosestBody(final Coordinate position, final double tolerance) {
		Body closest = null;
		double closestDistance = Double.MAX_VALUE;
		for(Body body : bodies) {
			double distance = body.getPosition().getDistanceTo(position);
			double maxDistance = body.getRadius() + tolerance;
			if(distance <= maxDistance && distance < closestDistance) {
				closest = body;
				closestDistance = distance;
			}
		}
		return Optional.ofNullable(closest);
	}

	private boolean hasOverflow() {
		for(Body body : bodies) {
			Coordinate position = body.getPosition();
			//NaN fails every comparison, so it must be tested explicitly or the simulation would silently keep running
			if(!Double.isFinite(position.x()) || !Double.isFinite(position.y())) {
				return true;
			}
			if(Math.abs(position.x()) > MAX_COORDINATE_VALUE || Math.abs(position.y()) > MAX_COORDINATE_VALUE) {
				return true;
			}
		}
		return false;
	}

	public Vector getGravitationalForce(final Body body1, final Body body2) {
		double distance = body1.getDistanceTo(body2);
		//if bodies are at identical coordinates, return zero force
		if(distance == 0d) {
			return Vector.VECTOR_NULL;
		}
		//prevent numerical explosion when bodies get too close
		//use sum of radii as minimum distance to simulate surface contact
		double minDistance = body1.getRadius() + body2.getRadius();
		double effectiveDistance = Math.max(distance, minDistance);
		double norm = gravityConstant * body1.getMass() * body2.getMass() / Math.pow(effectiveDistance, 2);
		return new Vector(body1.getPosition(), body2.getPosition()).withNorm(norm);
	}

	/**
	 * Advances the simulation by one time unit and returns the events that occurred.
	 * A returned list containing an {@link Event.Overflow} means the simulation became numerically unstable and
	 * the caller should stop it; the clock is not advanced in that case.
	 */
	public List<Event> update() {
		List<Event> events = new ArrayList<>();
		//update bodies
		//phase 1: calculate all accelerations based on current positions
		for(Body body : bodies) {
			body.setAcceleration(Vector.VECTOR_NULL);
		}
		for(int i = 0; i < bodies.size(); i++) {
			Body body1 = bodies.get(i);
			for(int j = i + 1; j < bodies.size(); j++) {
				Body body2 = bodies.get(j);
				Vector force = getGravitationalForce(body1, body2);
				//Newton's second law: a = F/m
				body1.setAcceleration(body1.getAcceleration().withAddition(force.withMultiplication(1.0 / body1.getMass())));
				//Newton's third law: F2 = -F1
				body2.setAcceleration(body2.getAcceleration().withAddition(force.withInversion().withMultiplication(1.0 / body2.getMass())));
			}
		}
		//phase 2: update all velocities based on calculated accelerations
		for(Body body : bodies) {
			body.updateVelocity(timeUnit);
		}
		//phase 3: update all positions based on updated velocities
		for(Body body : bodies) {
			body.updatePosition(timeUnit);
		}

		//check for overflow before advancing the clock so the displayed time matches what was simulated
		if(hasOverflow()) {
			LOGGER.warning("Simulation overflow detected");
			return List.of(new Event.Overflow());
		}
		elapsedTime += timeUnit;

		//explosions derive their own age from the universe's elapsed time, so they freeze when paused and fade faster when sped up
		explosions.removeIf(explosion -> explosion.isFinished(elapsedTime));

		//check collisions
		//single pass over unordered pairs (i < j): every pair is visited exactly once
		//a body destroyed earlier in the pass is skipped, so a chain reaction (three or more bodies overlapping
		//in the same tick) resolves as a sequence of pairwise merges against the growing survivor
		var destroyedBodies = new HashSet<Body>();
		for(int i = 0; i < bodies.size(); i++) {
			Body body1 = bodies.get(i);
			if(destroyedBodies.contains(body1)) {
				continue;
			}
			for(int j = i + 1; j < bodies.size(); j++) {
				Body body2 = bodies.get(j);
				if(destroyedBodies.contains(body2)) {
					continue;
				}
				if(body1.getDistanceTo(body2) <= (body1.getRadius() + body2.getRadius())) {
					var mergeEvents = merge(body1, body2, destroyedBodies);
					events.addAll(mergeEvents);
					//body1 may have absorbed body2 and grown, so keep testing it against the remaining bodies;
					//if body1 was the one destroyed, the outer loop skips it on its next check
					if(destroyedBodies.contains(body1)) {
						break;
					}
				}
			}
		}
		bodies.removeAll(destroyedBodies);

		return events;
	}

	//merges two overlapping bodies: the more massive one survives (ties broken deterministically by list order),
	//absorbs a fraction of the other's mass and area, and the other is marked destroyed
	//events describing the merge are appended to the given list
	private List<Event> merge(final Body body1, final Body body2, final Set<Body> destroyedBodies) {
		List<Event> events = new ArrayList<>();
		//the more massive body survives; when masses are equal, body1 (earlier in the list) wins for determinism
		Body survivingBody = body1.getMass() >= body2.getMass() ? body1 : body2;
		Body destroyedBody = survivingBody == body1 ? body2 : body1;

		Explosion explosion = createExplosion(body1, body2);
		explosions.add(explosion);
		destroyedBodies.add(destroyedBody);

		//the survivor takes the center-of-mass velocity computed from the full pre-collision masses of both bodies
		//this is an inelastic-collision approximation: the survivor then only keeps the absorbed fraction of the
		//destroyed body as mass, so total momentum is not strictly conserved (the unabsorbed mass is simply discarded)
		double survivingMass = survivingBody.getMass();
		double destroyedMass = destroyedBody.getMass();
		Vector totalMomentum = survivingBody.getVelocity()
				.withMultiplication(survivingMass)
				.withAddition(destroyedBody.getVelocity().withMultiplication(destroyedMass));
		survivingBody.setVelocity(totalMomentum.withMultiplication(1.0 / (survivingMass + destroyedMass)));

		//the survivor absorbs the same fraction of the destroyed body's mass and of its area (area = π·r² in 2D),
		//so mass and size grow consistently and the effective density stays roughly stable across merges
		survivingBody.setMass(survivingMass + destroyedMass * COLLISION_ABSORPTION_PERCENTAGE);
		survivingBody.setRadius(Math.sqrt(Math.pow(survivingBody.getRadius(), 2) + Math.pow(destroyedBody.getRadius(), 2) * COLLISION_ABSORPTION_PERCENTAGE));

		LOGGER.info(() -> String.format(Locale.getDefault(), "Body %s destroyed by body %s", destroyedBody.getName(), survivingBody.getName()));

		events.add(new Event.Collision(destroyedBody, survivingBody, explosion));
		return events;
	}

	private Explosion createExplosion(Body body, Body otherBody) {
		double norm = body.getRadius() / (body.getRadius() + otherBody.getRadius());
		Vector direction = new Vector(body.getPosition(), otherBody.getPosition());
		Coordinate origin = direction.isNull() ? body.getPosition() : body.getPosition().withTranslation(direction.withNorm(norm));
		//the blast expands relative to the size of the bodies involved, so it is visible at any scale
		double explosionRadius = (body.getRadius() + otherBody.getRadius()) * EXPLOSION_RADIUS_FACTOR;
		return new Explosion(origin, explosionRadius, timeUnit * EXPLOSION_DURATION_STEPS, elapsedTime);
	}
}
