package name.matco.universe;

import android.util.Log;

import androidx.annotation.NonNull;

import java.util.List;
import java.util.Locale;

import name.matco.universe.model.Body;
import name.matco.universe.model.Coordinate;
import name.matco.universe.model.Vector;

/**
 * Maps between universe coordinates and screen coordinates.
 * Universe coordinates are in meters with the origin at (0, 0).
 * Screen coordinates are in pixels with the origin at the top-left of the screen.
 * All view transforms (pan, zoom, rotation) are managed here.
 */
public class CoordinateMapper {

	//minimum scale: 1 cm per pixel
	private static final double MIN_METERS_PER_PIXEL = 0.01;
	//maximum scale: 1 light-year per pixel
	private static final double MAX_METERS_PER_PIXEL = 9.461e15;
	//default scale: 1 million km per pixel
	private static final double DEFAULT_METERS_PER_PIXEL = 1e9;

	//fraction of screen to use for fitting the universe
	private static final double DEFAULT_SCREEN_FRACTION = 0.95;

	//scale multiplier for some padding around the furthest object
	private static final double SCALE_PADDING = 1.5;

	private int width;
	private int height;
	private double metersPerPixel;

	//view transforms (in screen/pixel space)
	private double panX = 0;
	private double panY = 0;
	//clockwise rotation of the view, in radians
	private double rotation = 0;

	//the simulation is the single source for both the bodies and the reference body used as the display origin
	@NonNull
	private final Simulation simulation;

	public CoordinateMapper(@NonNull Simulation simulation, int width, int height) {
		this.simulation = simulation;
		this.width = width;
		this.height = height;
		this.metersPerPixel = DEFAULT_METERS_PER_PIXEL;
		fit();
		Log.i(getClass().getName(), String.format(Locale.getDefault(), "Scale set to %.1f", this.metersPerPixel));
	}

	/**
	 * Gets the current origin based on the reference body's position.
	 * If no reference body is set, returns (0, 0).
	 */
	@NonNull
	private Coordinate getOrigin() {
		Body referenceBody = simulation.getReferenceBody();
		return referenceBody != null ? referenceBody.getPosition() : Coordinate.ORIGIN;
	}

	/**
	 * Converts a universe coordinate to screen coordinate, incorporating pan, zoom and rotation.
	 * Transform pipeline:
	 *   1. Translate to origin-relative universe coordinates
	 *   2. Scale to pixel space (flip y-axis)
	 *   3. Rotate around the origin
	 *   4. Apply pan offset and add screen center
	 */
	@NonNull
	public Coordinate universeToScreen(@NonNull Coordinate coordinate) {
		return universeToScreen(coordinate, getOrigin());
	}

	/**
	 * Same as {@link #universeToScreen(Coordinate)} but against an explicit origin, for coordinates that were
	 * recorded in the past: the reference body has moved since, so the current origin would misplace them.
	 */
	@NonNull
	public Coordinate universeToScreen(@NonNull Coordinate coordinate, @NonNull Coordinate origin) {
		double relativeX = coordinate.x() - origin.x();
		double relativeY = coordinate.y() - origin.y();

		//scale
		double pixelX = relativeX / metersPerPixel;
		double pixelY = -relativeY / metersPerPixel;

		//rotate
		double cosine = Math.cos(rotation);
		double sine = Math.sin(rotation);
		double rotatedX = pixelX * cosine - pixelY * sine;
		double rotatedY = pixelX * sine + pixelY * cosine;

		double screenX = width / 2.0 + rotatedX + panX;
		double screenY = height / 2.0 + rotatedY + panY;

		return new Coordinate(screenX, screenY);
	}

	/**
	 * Converts a universe vector to a screen vector, incorporating zoom, rotation and an optional exaggeration factor.
	 * Pan is not applied since vectors represent directions, not absolute positions.
	 */
	@NonNull
	public Vector universeToScreen(@NonNull Vector vector, double exaggerationFactor) {
		double pixelX = (vector.xComponent() * exaggerationFactor) / metersPerPixel;
		double pixelY = (-vector.yComponent() * exaggerationFactor) / metersPerPixel;

		double cosine = Math.cos(rotation);
		double sine = Math.sin(rotation);

		return new Vector(pixelX * cosine - pixelY * sine, pixelX * sine + pixelY * cosine);
	}

	@NonNull
	public Vector universeToScreen(@NonNull Vector vector) {
		return universeToScreen(vector, 1.0);
	}

	/**
	 * Converts a screen coordinate to a universe coordinate, reversing pan, zoom and rotation.
	 */
	@NonNull
	public Coordinate screenToUniverse(@NonNull Coordinate coordinate) {
		Coordinate origin = getOrigin();

		//remove screen center and pan
		double centeredX = coordinate.x() - width / 2.0 - panX;
		double centeredY = coordinate.y() - height / 2.0 - panY;

		//un-rotate
		double cosine = Math.cos(rotation);
		double sine = Math.sin(rotation);
		double pixelX = centeredX * cosine + centeredY * sine;
		double pixelY = -centeredX * sine + centeredY * cosine;

		//un-scale
		double universeX = origin.x() + pixelX * metersPerPixel;
		double universeY = origin.y() - pixelY * metersPerPixel;

		return new Coordinate(universeX, universeY);
	}

	/**
	 * Converts a screen vector to a universe vector, reversing zoom, rotation and an optional exaggeration factor.
	 */
	@NonNull
	public Vector screenToUniverse(@NonNull Vector vector, double exaggerationFactor) {
		double cosine = Math.cos(rotation);
		double sine = Math.sin(rotation);
		double pixelX = vector.xComponent() * cosine + vector.yComponent() * sine;
		double pixelY = -vector.xComponent() * sine + vector.yComponent() * cosine;

		double universeX = (pixelX * metersPerPixel) / exaggerationFactor;
		double universeY = (-pixelY * metersPerPixel) / exaggerationFactor;

		return new Vector(universeX, universeY);
	}

	@NonNull
	public Vector screenToUniverse(@NonNull Vector vector) {
		return screenToUniverse(vector, 1.0);
	}

	public double distanceToScreen(double radius) {
		return radius / metersPerPixel;
	}

	public double screenToDistance(double screenPixels) {
		return screenPixels * metersPerPixel;
	}

	/**
	 * Applies a zoom factor, scaling around a focal point on the screen.
	 *
	 * @param factor zoom factor (> 1 = zoom in, < 1 = zoom out)
	 * @param focalX focal point X coordinate on screen
	 * @param focalY focal point Y coordinate on screen
	 */
	public void zoom(double factor, double focalX, double focalY) {
		double newMetersPerPixel = metersPerPixel / factor;
		newMetersPerPixel = Math.clamp(newMetersPerPixel, MIN_METERS_PER_PIXEL, MAX_METERS_PER_PIXEL);
		double actualFactor = metersPerPixel / newMetersPerPixel;
		this.panX = panX * actualFactor + (focalX - width / 2.0) * (1 - actualFactor);
		this.panY = panY * actualFactor + (focalY - height / 2.0) * (1 - actualFactor);
		this.metersPerPixel = newMetersPerPixel;
	}

	/**
	 * Rotates the view around a focal point on the screen, which stays visually fixed.
	 *
	 * @param angle  rotation to add, in radians (positive = clockwise on screen)
	 * @param focalX focal point X coordinate on screen
	 * @param focalY focal point Y coordinate on screen
	 */
	public void rotate(double angle, double focalX, double focalY) {
		//pan is compensated so that the pixel currently under the focal point stays there
		double focalOffsetX = focalX - width / 2.0;
		double focalOffsetY = focalY - height / 2.0;
		double cosine = Math.cos(angle);
		double sine = Math.sin(angle);
		double rotatedX = (focalOffsetX - panX) * cosine - (focalOffsetY - panY) * sine;
		double rotatedY = (focalOffsetX - panX) * sine + (focalOffsetY - panY) * cosine;
		this.panX = focalOffsetX - rotatedX;
		this.panY = focalOffsetY - rotatedY;
		this.rotation += angle;
	}

	/**
	 * Resizes the view to the given width and height, keeping the current pan and zoom.
	 * Call this when the surface size changes (e.g. rotation) to keep the current view.
	 */
	public void resize(int width, int height) {
		this.width = width;
		this.height = height;
	}

	/**
	 * Applies a pixel pan offset.
	 */
	public void pan(double deltaX, double deltaY) {
		this.panX += deltaX;
		this.panY += deltaY;
	}

	/**
	 * Recalculates metersPerPixel to fit current body positions on screen and resets pan.
	 * If a reference body is set, fits all other bodies around it (reference stays at center).
	 * If no reference body is set, fits all bodies and centers their centroid on screen.
	 */
	public void fit() {
		this.rotation = 0;

		List<Body> bodies = simulation.getBodies();

		//reset to default scale and pan if there are no bodies to fit
		if(bodies.isEmpty()) {
			this.panX = 0;
			this.panY = 0;
			this.metersPerPixel = DEFAULT_METERS_PER_PIXEL;
			return;
		}

		//find origin based on reference body if set, otherwise use centroid of all bodies
		Body referenceBody = simulation.getReferenceBody();
		Coordinate origin;
		if(referenceBody != null) {
			origin = referenceBody.getPosition();
		}
		else {
			double sumX = 0;
			double sumY = 0;
			for(Body body : bodies) {
				sumX += body.getPosition().x();
				sumY += body.getPosition().y();
			}
			origin = new Coordinate(sumX / bodies.size(), sumY / bodies.size());
		}

		//find maximum distance from the chosen origin to fit all bodies, including their radii
		double maxDistance = 0;
		for(Body body : bodies) {
			double distance = origin.getDistanceTo(body.getPosition()) + body.getRadius();
			maxDistance = Math.max(maxDistance, distance);
		}

		if(maxDistance > 0) {
			//diameter of the universe to display
			double universeDistance = 2 * maxDistance * SCALE_PADDING;
			double availablePixels = Math.min(width, height) * DEFAULT_SCREEN_FRACTION;
			this.metersPerPixel = Math.clamp(universeDistance / availablePixels, MIN_METERS_PER_PIXEL, MAX_METERS_PER_PIXEL);
		}
		else {
			this.metersPerPixel = DEFAULT_METERS_PER_PIXEL;
		}

		if(referenceBody != null) {
			this.panX = 0;
			this.panY = 0;
		}
		else {
			//when no reference body is set, center the centroid on screen by applying a pan offset in screen pixel space:
			//pan = (screen_center - centroid_screen_position)
			//the centroid is the origin for this calculation
			//with pan=0, the screen origin (0,0) maps to width/2, height/2
			//we want the centroid to map to width/2, height/2
			//universeToScreen(origin) with pan=0, rotation=0 is (width/2, height/2)
			//so we just need to pan by how far the centroid is from (0,0) in pixel space
			this.panX = -origin.x() / metersPerPixel;
			this.panY = origin.y() / metersPerPixel;
		}
	}
}
