package name.matco.universe.model;

import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Represents a body in the universe, with a name, color, radius, mass, position, velocity and acceleration.
 * The body keeps a history of its previous positions, which can be used to draw a trail behind it.
 * The history is capped at a fixed size, and the oldest positions are discarded when the history is full.
 */
public class Body {

	public static final int HISTORY_SIZE = 2000;

	private final String name;
	private final int color;

	private double radius;
	private double mass;
	private Coordinate position = Coordinate.ORIGIN;
	private Vector velocity = Vector.VECTOR_NULL;
	private Vector acceleration = Vector.VECTOR_NULL;

	//thread-safe so the drawing thread can traverse the trail while the physics thread keeps appending new positions
	//the newest point is kept at the front so drawing code can iterate from the head of the trail
	private final Deque<Coordinate> history = new ConcurrentLinkedDeque<>();

	public Body(final String name, final double radius, final double mass, final int color) {
		if(name == null || name.trim().isEmpty()) {
			throw new IllegalArgumentException("Body name cannot be empty");
		}
		this.name = name;
		this.color = color;
		setRadius(radius);
		setMass(mass);
	}

	public String getName() {
		return name;
	}

	public double getRadius() {
		return radius;
	}

	public void setRadius(double radius) {
		if(radius <= 0) {
			throw new IllegalArgumentException("Body radius must be positive");
		}
		this.radius = radius;
	}

	public double getMass() {
		return mass;
	}

	public void setMass(double mass) {
		if(mass <= 0) {
			throw new IllegalArgumentException("Body mass must be positive");
		}
		this.mass = mass;
	}

	public int getColor() {
		return color;
	}

	public Coordinate getPosition() {
		return position;
	}

	public void setPosition(final Coordinate position) {
		this.position = position;
	}

	public Vector getVelocity() {
		return velocity;
	}

	public void setVelocity(final Vector velocity) {
		this.velocity = velocity;
	}

	public Vector getAcceleration() {
		return acceleration;
	}

	public void setAcceleration(final Vector acceleration) {
		this.acceleration = acceleration;
	}

	public Deque<Coordinate> getHistory() {
		return history;
	}

	public void clearHistory() {
		history.clear();
	}

	@Override
	public String toString() {
		return String.format("%s: (x,y) = %s | (dx,dy) = %s | (d²x,d²y) = %s", name, position, velocity, acceleration);
	}

	public double getDistanceTo(final Body body) {
		return this.position.getDistanceTo(body.getPosition());
	}

	public boolean isOver(final Coordinate position) {
		return this.position.getDistanceTo(position) < radius;
	}

	public void updateVelocity(final double time) {
		var velocityDelta = acceleration.withMultiplication(time);
		velocity = velocity.withAddition(velocityDelta);
	}

	public void updatePosition(final double time) {
		var positionDelta = velocity.withMultiplication(time);
		position = position.withTranslation(positionDelta);
		addToHistory(position);
	}

	public void addToHistory(final Coordinate position) {
		//clean previous history if needed
		if(history.size() >= HISTORY_SIZE) {
			history.removeLast();
		}
		//the newest point must stay at the front of the deque so trail rendering reads the most recent data first
		history.addFirst(position);
	}
}
