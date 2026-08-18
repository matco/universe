package name.matco.universe;

import android.graphics.Paint;

import androidx.annotation.NonNull;

/**
 * Represents a decorative star painted behind the universe.
 * This is a pure rendering concept.
 * Its position is expressed in screen pixels, not in universe coordinates.
 */
public class BackgroundStar {

	private static final int MAX_RADIUS = 4;

	private static final int BASE_COLOR = 230;
	private static final int COLOR_RANGE = 25;

	//twinkle modulation: alpha oscillates around baseAlpha by +/- TWINKLE_AMPLITUDE
	private static final int TWINKLE_AMPLITUDE = 40;
	private static final int MIN_BASE_ALPHA = 80;
	private static final int MAX_BASE_ALPHA = 220;

	private final float x;
	private final float y;
	private final float radius;
	@NonNull
	private final Paint paint;
	private final int baseAlpha;
	private int currentAlpha;
	//phase and angular speed of the twinkle oscillation; in radians and radians per millisecond
	private final double twinklePhase;
	private final double twinkleSpeed;

	public BackgroundStar(float x, float y, float radius, @NonNull Paint paint, int baseAlpha, double twinklePhase, double twinkleSpeed) {
		this.x = x;
		this.y = y;
		this.radius = radius;
		this.paint = paint;
		this.baseAlpha = baseAlpha;
		this.currentAlpha = baseAlpha;
		this.twinklePhase = twinklePhase;
		this.twinkleSpeed = twinkleSpeed;
	}

	@NonNull
	public static BackgroundStar getInstance(final float maxX, final float maxY) {
		float x = (float) (Math.random() * maxX);
		float y = (float) (Math.random() * maxY);
		float radius = (float) (Math.random() * MAX_RADIUS);
		int baseAlpha = (int) (MIN_BASE_ALPHA + Math.random() * (MAX_BASE_ALPHA - MIN_BASE_ALPHA));
		Paint paint = new Paint();
		paint.setAntiAlias(true);
		paint.setARGB(baseAlpha, generateColorComponent(), generateColorComponent(), generateColorComponent());
		//twinkle one cycle every several seconds (randomized so stars are out of phase)
		double twinklePhase = Math.random() * 2 * Math.PI;
		double twinkleSpeed = (0.1 + Math.random() * 0.2) * 2 * Math.PI / 1000.0;
		return new BackgroundStar(x, y, radius, paint, baseAlpha, twinklePhase, twinkleSpeed);
	}

	private static int generateColorComponent() {
		return (int) (BASE_COLOR + Math.random() * COLOR_RANGE);
	}

	public float getX() {
		return x;
	}

	public float getY() {
		return y;
	}

	public float getRadius() {
		return radius;
	}

	/**
	 * Updates the twinkle alpha based on the given time in milliseconds.
	 * Must be called from the drawing thread before {@link #getPaint()}.
	 */
	public void tick(long time) {
		currentAlpha = baseAlpha + (int) (TWINKLE_AMPLITUDE * Math.sin(twinklePhase + twinkleSpeed * time));
		currentAlpha = Math.clamp(currentAlpha, 0, 255);
	}

	@NonNull
	public Paint getPaint() {
		paint.setAlpha(currentAlpha);
		return paint;
	}
}
