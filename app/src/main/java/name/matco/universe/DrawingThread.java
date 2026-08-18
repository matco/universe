package name.matco.universe;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.SurfaceHolder;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import name.matco.universe.model.Body;
import name.matco.universe.model.BoundVector;
import name.matco.universe.model.Coordinate;
import name.matco.universe.model.Explosion;
import name.matco.universe.model.Vector;

/**
 * Renders the universe onto the surface on its own thread, driven by the {@link Choreographer}.
 * Draws the bodies, their orbit trails, kinematic vectors, explosions and the debug overlay.
 */
public class DrawingThread extends HandlerThread {

	public static final double VELOCITY_EXAGGERATION_FACTOR = 5;
	public static final double ACCELERATION_EXAGGERATION_FACTOR = 20;

	private static final int SELECTION_ALPHA = 200;

	private static final double ARROW_ANGLE_RADIANS = 30 * Math.PI / 180;

	//sizes expressed in density-independent units so the overlay looks the same on every screen
	private static final float TEXT_SIZE_SP = 16f;
	private static final float LINE_HEIGHT_DP = 20f;
	private static final float ARROW_LENGTH_DP = 5f;
	private static final float LABEL_OFFSET_DP = 8f;
	private static final float THIN_STROKE_DP = 1f;
	private static final float THICK_STROKE_DP = 1.5f;
	private static final float SELECTION_MARGIN_DP = 1f;

	//fraction of the trail (at its tail end) whose opacity fades from opaque down to zero
	//the remaining head is drawn at full opacity in a single batched call, forming a comet trail
	private static final float TRAIL_FADE_FRACTION = 0.10f;

	//explosion colors, ordered from freshest to spent
	private static final int[] EXPLOSION_COLORS = {
			Color.rgb(242, 188, 27),
			Color.rgb(242, 135, 5),
			Color.rgb(217, 103, 4),
			Color.rgb(149, 39, 3),
			Color.rgb(38, 1, 1)
	};

	@NonNull
	private final UniverseView view;
	@NonNull
	private final DisplayPreferences preferences;
	@NonNull
	private final UniverseGestures gestures;
	@NonNull
	private final Context context;
	@NonNull
	private final SurfaceHolder surfaceHolder;

	//remember times
	private long lastFPSUpdate;

	private long frames;
	private long fps;

	private final float lineHeight;
	private final float arrowLength;
	private final float labelOffset;
	private final float selectionMargin;

	@NonNull
	private final Paint textPaint;
	@NonNull
	private final Paint textRightPaint;
	@NonNull
	private final Paint fpsPaint;

	@NonNull
	private final Paint selectionPaint;
	@NonNull
	private final Paint historyPaint;
	@NonNull
	private final Paint bodyPaint;
	@NonNull
	private final Paint explosionPaint;

	@NonNull
	private final Paint velocityPaint;
	@NonNull
	private final Paint accelerationPaint;

	public DrawingThread(@NonNull UniverseView view, @NonNull SurfaceHolder surfaceHolder, @NonNull Context context) {
		super("DrawingThread");
		this.view = view;
		preferences = view.getPreferences();
		gestures = view.getGestures();
		this.surfaceHolder = surfaceHolder;
		this.context = context;

		DisplayMetrics metrics = context.getResources().getDisplayMetrics();
		float textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TEXT_SIZE_SP, metrics);
		float thinStroke = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, THIN_STROKE_DP, metrics);
		float thickStroke = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, THICK_STROKE_DP, metrics);
		lineHeight = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, LINE_HEIGHT_DP, metrics);
		arrowLength = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, ARROW_LENGTH_DP, metrics);
		labelOffset = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, LABEL_OFFSET_DP, metrics);
		selectionMargin = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, SELECTION_MARGIN_DP, metrics);

		textPaint = new Paint();
		textPaint.setAntiAlias(true);
		textPaint.setColor(Color.GREEN);
		textPaint.setTextSize(textSize);

		textRightPaint = new Paint(textPaint);
		textRightPaint.setTextAlign(Paint.Align.RIGHT);

		//fps
		fpsPaint = new Paint();
		fpsPaint.setAntiAlias(true);
		fpsPaint.setColor(Color.GREEN);
		fpsPaint.setTextSize(textSize);

		//selection
		selectionPaint = new Paint();
		selectionPaint.setAntiAlias(true);
		selectionPaint.setColor(Color.WHITE);
		selectionPaint.setAlpha(SELECTION_ALPHA);

		//kinematics
		velocityPaint = new Paint();
		velocityPaint.setAntiAlias(true);
		velocityPaint.setStrokeWidth(thickStroke);
		velocityPaint.setColor(Color.YELLOW);
		velocityPaint.setTextSize(textSize);
		velocityPaint.setTextAlign(Paint.Align.RIGHT);

		accelerationPaint = new Paint();
		accelerationPaint.setAntiAlias(true);
		accelerationPaint.setStrokeWidth(thickStroke);
		accelerationPaint.setColor(Color.RED);
		accelerationPaint.setTextSize(textSize);
		accelerationPaint.setTextAlign(Paint.Align.RIGHT);

		//history (color is set per body when drawing)
		historyPaint = new Paint();
		historyPaint.setAntiAlias(true);
		historyPaint.setStrokeWidth(thinStroke);

		//bodies (color is set per body when drawing)
		bodyPaint = new Paint();
		bodyPaint.setAntiAlias(true);

		//explosions (color is set per explosion when drawing)
		explosionPaint = new Paint();
		explosionPaint.setAntiAlias(true);
		explosionPaint.setStrokeWidth(thickStroke);
	}

	/**
	 * Requests the drawing loop to terminate cleanly. Safe to call from any thread, even before the thread has
	 * started: {@link HandlerThread#quitSafely()} waits for the Looper to be prepared before quitting it, so the
	 * request can never be silently dropped.
	 */
	public void stopDrawing() {
		quitSafely();
	}

	@Override
	protected void onLooperPrepared() {
		Choreographer choreographer = Choreographer.getInstance();

		Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
			@Override
			public void doFrame(long frameTimeNanos) {
				Canvas canvas = null;
				try {
					//only attempt to lock canvas if surface is valid
					if(surfaceHolder.getSurface().isValid()) {
						canvas = surfaceHolder.lockHardwareCanvas();
					}
					if(canvas != null) {
						doDraw(canvas, SystemClock.elapsedRealtime());
					}
				}
				catch(Throwable throwable) {
					//an uncaught throwable on this thread would terminate the whole process, so log and skip the frame
					Log.e(getClass().getName(), "Failed to draw frame", throwable);
				}
				finally {
					if(canvas != null) {
						surfaceHolder.unlockCanvasAndPost(canvas);
					}
				}
				//re-post for the next sync
				//the Looper stops delivering callbacks after quitSafely() so this cleanly ends the loop
				choreographer.postFrameCallback(this);
			}
		};
		choreographer.postFrameCallback(frameCallback);
	}

	private float getTopOffset(int lineNumber) {
		return view.getTopInset() + lineHeight * (1 + lineNumber);
	}

	private float getLeftOffset() {
		return view.getLeftInset() + labelOffset;
	}

	private float getRightOffset(@NonNull Canvas canvas) {
		return canvas.getWidth() - view.getRightInset() - labelOffset;
	}

	private void doDraw(@NonNull Canvas canvas, long now) {
		//initialize
		if(lastFPSUpdate == 0) {
			lastFPSUpdate = now;
		}

		//calculate fps
		long elapsedTime = (now - lastFPSUpdate);
		frames++;
		if(elapsedTime > 1000) {
			fps = frames * 1000 / elapsedTime;
			frames = 0;
			lastFPSUpdate = now;
		}

		//background color
		canvas.drawColor(Color.BLACK);

		//background stars
		if(preferences.isDisplayBackgroundStars()) {
			var stars = view.getBackgroundStars();
			for(int i = 0; i < stars.size(); i++) {
				BackgroundStar star = stars.get(i);
				star.tick(now);
				canvas.drawCircle(star.getX(), star.getY(), star.getRadius(), star.getPaint());
			}
		}

		final var simulation = view.getSimulation();
		try(var _ = simulation.lock()) {
			var mapper = simulation.getMapper();
			var universe = simulation.getUniverse();

			//skip drawing until a universe is loaded and the mapper is built
			if(mapper == null || universe == null) {
				return;
			}

			Body selectedBody = simulation.getSelectedBodyValue();
			Body referenceBody = simulation.getReferenceBody();

			//selected body info (top-right corner)
			if(selectedBody != null) {
				var rightLineIndex = 0;
				float rightX = getRightOffset(canvas);
				canvas.drawText(selectedBody.getName(), rightX, getTopOffset(rightLineIndex++), textRightPaint);
				canvas.drawText(
						context.getString(R.string.velocity_label, selectedBody.getVelocity().getNorm()),
						rightX, getTopOffset(rightLineIndex++), velocityPaint);
				canvas.drawText(
						context.getString(R.string.acceleration_label, selectedBody.getAcceleration().getNorm()),
						rightX, getTopOffset(rightLineIndex++), accelerationPaint);
			}

			//debug info (top-left corner, only when enabled)
			var topLineIndex = 0;
			if(preferences.isDisplayFps()) {
				canvas.drawText(context.getString(R.string.fps_label, fps), getLeftOffset(), getTopOffset(topLineIndex++), fpsPaint);
			}

			if(preferences.isDisplayPointerCoordinates()) {
				Coordinate screenCoordinate = gestures.getScreenPointerCoordinate();
				Coordinate universeCoordinate = mapper.screenToUniverse(screenCoordinate);

				var screenCoordinateText = context.getString(
					R.string.screen_coordinates,
					screenCoordinate.x(),
					screenCoordinate.y()
				);
				canvas.drawText(
					screenCoordinateText,
					getLeftOffset(),
					getTopOffset(topLineIndex++),
					textPaint
				);
				var universeCoordinateText = context.getString(
					R.string.universe_coordinates,
					Formatters.formatDistance(context, universeCoordinate.x()),
					Formatters.formatDistance(context, universeCoordinate.y())
				);
				canvas.drawText(
					universeCoordinateText,
					getLeftOffset(),
					getTopOffset(topLineIndex++),
					textPaint
				);
			}

			//histories
			int orbitTrailLength = preferences.getOrbitTrailLength();
			if(orbitTrailLength > 0) {
				for(Body body : universe.getBodies()) {
					//the reference body is motionless in its own frame, so its whole trail collapses onto a single pixel
					if(!body.equals(referenceBody)) {
						drawHistory(canvas, mapper, body, referenceBody, orbitTrailLength);
					}
				}
			}

			//bodies
			boolean displayKinematics = preferences.isDisplayKinematics();
			boolean displayLabels = preferences.isDisplayLabels();

			for(Body body : universe.getBodies()) {
				var position = mapper.universeToScreen(body.getPosition());
				var radius = mapper.distanceToScreen(body.getRadius());

				if(displayKinematics) {
					//velocity
					var screenVelocity = mapper.universeToScreen(body.getVelocity(), VELOCITY_EXAGGERATION_FACTOR);
					//the universe-space vector can be non-null yet underflow to zero once scaled to pixels
					if(!screenVelocity.isNull()) {
						var uiVelocity = screenVelocity.withNorm(screenVelocity.getNorm() + radius);
						drawKinematic(canvas, new BoundVector(position, uiVelocity), velocityPaint);
					}
					//acceleration
					var screenAcceleration = mapper.universeToScreen(body.getAcceleration(), ACCELERATION_EXAGGERATION_FACTOR);
					if(!screenAcceleration.isNull()) {
						var uiAcceleration = screenAcceleration.withNorm(screenAcceleration.getNorm() + radius);
						drawKinematic(canvas, new BoundVector(position, uiAcceleration), accelerationPaint);
					}
				}

				//selected body
				if(body.equals(selectedBody)) {
					canvas.drawCircle((float) (position.x()), (float) (position.y()), (float) radius + selectionMargin, selectionPaint);
				}

				//label
				if(displayLabels) {
					Coordinate end = position.withTranslation(new Vector(radius + labelOffset, 0).withRotation(ARROW_ANGLE_RADIANS));
					canvas.drawLine((float) position.x(), (float) position.y(), (float) end.x(), (float) end.y(), textPaint);
					canvas.drawText(body.getName(), (float) end.x(), (float) end.y(), textPaint);
				}

				//body
				bodyPaint.setColor(body.getColor());
				canvas.drawCircle((float) (position.x()), (float) (position.y()), (float) (radius), bodyPaint);
			}

			//explosions
			List<Explosion> explosions = universe.getExplosions();
			double universeAge = universe.getElapsedTime();
			for(Explosion explosion : explosions) {
				if(explosion.isFinished(universeAge)) {
					continue;
				}

				var origin = mapper.universeToScreen(explosion.origin());
				var radius = mapper.distanceToScreen(explosion.getRadius(universeAge));
				int colorIndex = Math.min((int) (explosion.getProgress(universeAge) * EXPLOSION_COLORS.length), EXPLOSION_COLORS.length - 1);
				explosionPaint.setColor(EXPLOSION_COLORS[colorIndex]);
				canvas.drawCircle((float) (origin.x()), (float) (origin.y()), (float) radius, explosionPaint);
			}
		}
	}

	private void drawHistory(@NonNull Canvas canvas, @NonNull CoordinateMapper mapper, @NonNull Body body, Body referenceBody, int orbitTrailLength) {
		var history = body.getHistory();
		int displayCount = Math.min(orbitTrailLength, history.size());
		if(displayCount <= 0) {
			return;
		}

		//map the required history points to screen space, newest-first
		//a history point must be mapped against the origin of its own instant, not the current one
		//both histories are newest-first and get one point per tick, so they are aligned in time
		Iterator<Coordinate> bodyHistory = history.iterator();
		Iterator<Coordinate> referenceHistory = referenceBody != null ? referenceBody.getHistory().iterator() : null;
		List<Coordinate> screenPoints = new ArrayList<>(displayCount);
		while(screenPoints.size() < displayCount && bodyHistory.hasNext() && (referenceHistory == null || referenceHistory.hasNext())) {
			Coordinate position = bodyHistory.next();
			//resolve the reference body position at the same instant in time as this history point, if any
			Coordinate origin = referenceHistory != null ? referenceHistory.next() : Coordinate.ORIGIN;
			screenPoints.add(mapper.universeToScreen(position, origin));
		}

		//set color once for the whole trail, then draw the head and tail in two separate loops
		historyPaint.setColor(body.getColor());

		//calculate how many points are in the fading tail and how many are in the opaque head
		int fadeCount = Math.max(1, (int) Math.ceil(displayCount * TRAIL_FADE_FRACTION));
		int plainCount = Math.min(displayCount - fadeCount, screenPoints.size());

		//draw the opaque head of the comet trail, batched in a single native call
		if(plainCount > 0) {
			//two floats (x, y) per point, laid out for Canvas.drawPoints
			float[] headPoints = new float[plainCount * 2];
			for(int i = 0; i < plainCount; i++) {
				Coordinate point = screenPoints.get(i);
				headPoints[i * 2] = (float) point.x();
				headPoints[i * 2 + 1] = (float) point.y();
			}
			historyPaint.setAlpha(255);
			canvas.drawPoints(headPoints, historyPaint);
		}

		//draw the tail, drawn point by point so each one can fade from opaque at the head down to transparent at the oldest point
		for(int i = plainCount; i < screenPoints.size(); i++) {
			Coordinate point = screenPoints.get(i);
			int fadeIndex = i - plainCount;
			int alpha = 255 - (255 * fadeIndex) / fadeCount;
			historyPaint.setAlpha(alpha);
			canvas.drawPoint((float) point.x(), (float) point.y(), historyPaint);
		}
	}

	private void drawBoundVector(@NonNull Canvas canvas, @NonNull BoundVector boundVector, @NonNull Paint paint) {
		float startX = (float) (boundVector.origin().x());
		float startY = (float) (boundVector.origin().y());
		float endX = (float) (boundVector.getEnd().x());
		float endY = (float) (boundVector.getEnd().y());
		canvas.drawLine(startX, startY, endX, endY, paint);
	}

	private void drawKinematic(@NonNull Canvas canvas, @NonNull BoundVector boundVector, @NonNull Paint paint) {
		drawBoundVector(canvas, boundVector, paint);

		//draw an arrow at the end of the vector
		Vector arrowElement = boundVector.vector().withInversion().withNorm(arrowLength);

		Vector arrowElement1 = arrowElement.withRotation(ARROW_ANGLE_RADIANS);
		drawBoundVector(canvas, new BoundVector(boundVector.getEnd(), arrowElement1), paint);
		Vector arrowElement2 = arrowElement.withRotation(-ARROW_ANGLE_RADIANS);
		drawBoundVector(canvas, new BoundVector(boundVector.getEnd(), arrowElement2), paint);
	}
}
