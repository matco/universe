package name.matco.universe;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.List;

import name.matco.universe.model.Body;
import name.matco.universe.model.Coordinate;
import name.matco.universe.model.Universe;

/**
 * Hosts the drawing surface and owns the background stars.
 * It observes the {@link Simulation} owned by the ViewModel and delegates touches to {@link UniverseGestures}.
 */
@SuppressLint("ViewConstructor")
public class UniverseView extends SurfaceView implements SurfaceHolder.Callback, Simulation.Listener {

	private static final double BACKGROUND_STARS_DENSITY = 0.0001;

	private DrawingThread drawingThread;

	@Nullable
	private ExplosionFeedbackPlayer explosionFeedbackPlayer;

	@NonNull
	private final Simulation simulation;
	@NonNull
	private final DisplayPreferences preferences;
	@NonNull
	private final UniverseGestures gestures;

	@NonNull
	private final List<BackgroundStar> backgroundStars = new ArrayList<>();

	private volatile int topInset = 0;
	private volatile int leftInset = 0;
	private volatile int rightInset = 0;
	//extra top padding reserved for the Compose UI drawn above the surface (e.g. the header): HUD text is offset by this amount so it never disappears behind the header
	private volatile int topOverlayHeight = 0;

	/**
	 * Returns a snapshot of the background stars, safe to iterate on the drawing thread while {@link #surfaceChanged}
	 * rebuilds the list on the main thread.
	 */
	@NonNull
	public List<BackgroundStar> getBackgroundStars() {
		synchronized(backgroundStars) {
			return List.copyOf(backgroundStars);
		}
	}

	public UniverseView(@NonNull Context context, @NonNull Simulation simulation) {
		super(context);
		this.simulation = simulation;
		preferences = new DisplayPreferences(context);
		gestures = new UniverseGestures(context, simulation, preferences, new UniverseGestures.Feedback() {
			@Override
			public void onClick() {
				performClick();
			}

			@Override
			public void onDraggingBody() {
				if(preferences.isUseVibration()) {
					//use the standard Android long-press haptic so the feedback is always honored by the system
					performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
				}
			}
		});
		Log.i(getClass().getName(), "UniverseView created");

		SurfaceHolder holder = getHolder();
		holder.addCallback(this);

		setFocusable(true);
		setFocusableInTouchMode(true);
		setClickable(true);
		requestFocus();

		ViewCompat.setOnApplyWindowInsetsListener(this, (_, insets) -> {
			var cutoutInsets = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
			topInset = cutoutInsets.top;
			leftInset = cutoutInsets.left;
			rightInset = cutoutInsets.right;
			return insets;
		});
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		preferences.startListening();
		simulation.addListener(this);
		explosionFeedbackPlayer = new ExplosionFeedbackPlayer(simulation, getContext(), preferences);
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		preferences.stopListening();
		simulation.removeListener(this);
		if(explosionFeedbackPlayer != null) {
			explosionFeedbackPlayer.release();
			explosionFeedbackPlayer = null;
		}
	}

	public void resetView() {
		simulation.runWithMapper(CoordinateMapper::fit);
	}

	@Override
	public void onUniverseChanged(@NonNull Universe universe) {
		if(isLaidOut()) {
			simulation.createMapper(getWidth(), getHeight());
		}
		gestures.reset();
	}

	@Override
	public void onReferenceBodyChanged(@Nullable Body previousReferenceBody, @Nullable Body referenceBody) {
		simulation.runWithMapper(mapper -> {
			//adjust the pan to keep the new origin visually where it was before the change
			Coordinate newOrigin = referenceBody != null ? referenceBody.getPosition() : Coordinate.ORIGIN;
			Coordinate previousOrigin = previousReferenceBody != null ? previousReferenceBody.getPosition() : Coordinate.ORIGIN;
			Coordinate before = mapper.universeToScreen(newOrigin, previousOrigin);
			Coordinate after = mapper.universeToScreen(newOrigin, newOrigin);
			mapper.pan(before.x() - after.x(), before.y() - after.y());
		});
	}

	public int getTopInset() {
		//add the overlay height so any text drawn from the top of the canvas starts below the compose header instead of behind it
		return topInset + topOverlayHeight;
	}

	public void setTopOverlayHeight(int topOverlayHeight) {
		this.topOverlayHeight = topOverlayHeight;
	}

	public int getLeftInset() {
		return leftInset;
	}

	public int getRightInset() {
		return rightInset;
	}

	@NonNull
	public Simulation getSimulation() {
		return simulation;
	}

	@NonNull
	public DisplayPreferences getPreferences() {
		return preferences;
	}

	@NonNull
	public UniverseGestures getGestures() {
		return gestures;
	}

	@Override
	public void onWindowFocusChanged(boolean hasWindowFocus) {
		super.onWindowFocusChanged(hasWindowFocus);
		if(!hasWindowFocus) {
			simulation.setRunning(false);
			releasePointerCapture();
		}
	}

	@Override
	public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int width, int height) {
		Log.i(getClass().getName(), String.format("Surface changed to size %dx%d", width, height));

		simulation.resizeOrCreateMapper(width, height);

		//refresh background
		synchronized(backgroundStars) {
			backgroundStars.clear();
			var backgroundStarsNumber = (int) (width * height * BACKGROUND_STARS_DENSITY);
			while(backgroundStars.size() < backgroundStarsNumber) {
				backgroundStars.add(BackgroundStar.getInstance(width, height));
			}
		}
	}

	@Override
	public void surfaceCreated(@NonNull SurfaceHolder holder) {
		if(drawingThread == null) {
			drawingThread = new DrawingThread(this, getHolder(), getContext());
			drawingThread.start();
		}
		Log.i(getClass().getName(), "Surface created");
	}

	@Override
	public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
		if(drawingThread != null) {
			drawingThread.stopDrawing();
			boolean retry = true;
			while(retry) {
				try {
					drawingThread.join();
					retry = false;
				} catch(InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			drawingThread = null;
		}
		Log.i(getClass().getName(), "Surface destroyed");
	}

	@Override
	public boolean onTouchEvent(@NonNull MotionEvent event) {
		//nothing can be interacted with until the surface exists and has been sized
		if(drawingThread == null || simulation.getMapper() == null) {
			return true;
		}
		return gestures.onTouchEvent(event);
	}

}
