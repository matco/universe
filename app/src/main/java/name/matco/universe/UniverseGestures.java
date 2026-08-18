package name.matco.universe;

import android.content.Context;
import android.util.Log;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Objects;

import name.matco.universe.model.Body;
import name.matco.universe.model.Coordinate;
import name.matco.universe.model.Universe;
import name.matco.universe.model.Vector;

/**
 * Touch state machine: turns pointer events into view transforms (pan, zoom, rotation) and simulation edits.
 * Decoupled from the view: it only reaches into the world through the simulation and a small feedback callback.
 */
public class UniverseGestures {

	/**
	 * Callbacks the gestures fire back to the hosting view. Kept intentionally tiny to avoid coupling to Android View APIs.
	 */
	public interface Feedback {
		//dispatch a click event (typically {@link android.view.View#performClick()}) for accessibility
		void onClick();

		//dispatch a dragging body event
		void onDraggingBody();
	}

	private static final float FORCE_SELECTION_ERROR_DP = 16f;
	private static final float BODY_SELECTION_TOLERANCE_DP = 16f;
	private static final int INVALID_POINTER_ID = -1;

	@NonNull
	private final Feedback feedback;
	@NonNull
	private final Simulation simulation;
	@NonNull
	private final DisplayPreferences preferences;

	//touch tolerances in pixels, derived from the screen density so they keep the same physical size
	private final float forceSelectionError;
	private final double bodySelectionTolerancePixels;

	@NonNull
	private final ScaleGestureDetector scaleDetector;
	@NonNull
	private final GestureDetector gestureDetector;

	private int activePointerId = INVALID_POINTER_ID;
	private boolean rotating;
	//angle between the two first pointers, used to rotate the view
	private double previousTouchAngle;

	//read by the drawing thread, written by the touch handler
	private volatile Coordinate screenPointerCoordinate = Coordinate.ORIGIN;

	private boolean movingBody;
	private boolean movingVelocity;

	public UniverseGestures(
		@NonNull Context context,
		@NonNull Simulation simulation,
		@NonNull DisplayPreferences preferences,
		@NonNull Feedback feedback
	) {
		this.simulation = simulation;
		this.preferences = preferences;
		this.feedback = feedback;

		var metrics = context.getResources().getDisplayMetrics();
		forceSelectionError = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, FORCE_SELECTION_ERROR_DP, metrics);
		bodySelectionTolerancePixels = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, BODY_SELECTION_TOLERANCE_DP, metrics);

		scaleDetector = new ScaleGestureDetector(context, new ScaleListener());
		gestureDetector = new GestureDetector(context, new GestureListener());
	}

	@Nullable
	public Body getSelectedBody() {
		return simulation.getSelectedBodyValue();
	}

	public void setSelectedBody(@Nullable Body selectedBody) {
		simulation.setSelectedBody(selectedBody);
	}

	@NonNull
	public Coordinate getScreenPointerCoordinate() {
		return screenPointerCoordinate;
	}

	/**
	 * Drops every transient interaction state, for instance when a new universe is loaded.
	 */
	public void reset() {
		movingBody = false;
		movingVelocity = false;
		activePointerId = INVALID_POINTER_ID;
	}

	public boolean onTouchEvent(@NonNull MotionEvent event) {
		final int action = event.getActionMasked();
		var screenCoordinate = new Coordinate(event.getX(), event.getY());

		Body selectedBody = getSelectedBody();

		//manage ongoing actions first, as they have priority over new ones to avoid conflicts between gestures
		if(selectedBody != null && (movingBody || movingVelocity)) {
			if(action == MotionEvent.ACTION_MOVE) {
				//snapshot everything needed for the mutation under the lock, then act under a second short lock
				if(movingBody) {
					//use screen-space deltas rather than absolute pointer position: when the dragged
					//body is the reference body, converting an absolute screen coordinate to universe
					//coordinates would use the moving body's own position as origin, creating a feedback
					//loop that makes the view jump wildly
					var screenDelta = new Vector(screenCoordinate.x() - screenPointerCoordinate.x(), screenCoordinate.y() - screenPointerCoordinate.y());
					simulation.runLocked(() -> {
						CoordinateMapper mapper = simulation.getMapper();
						if(mapper == null) {
							return;
						}
						var universeDelta = mapper.screenToUniverse(screenDelta);
						selectedBody.setPosition(selectedBody.getPosition().withTranslation(universeDelta));
						if(selectedBody.equals(simulation.getReferenceBody())) {
							//the reference body defines the screen origin, so translating its own position leaves
							//it visually pinned at the screen center while every other body appears to drift the
							//other way; panning by the same screen delta keeps the dragged body under the finger
							//and the rest of the universe visually anchored in place
							mapper.pan(screenDelta.xComponent(), screenDelta.yComponent());
						}
					});
				}
				else {
					simulation.runLocked(() -> {
						CoordinateMapper mapper = simulation.getMapper();
						if(mapper == null) {
							return;
						}
						var bodyScreenPosition = mapper.universeToScreen(selectedBody.getPosition());
						var bodyScreenRadius = mapper.distanceToScreen(selectedBody.getRadius());
						var bodyToTouchVector = new Vector(bodyScreenPosition, screenCoordinate);
						double screenNorm = bodyToTouchVector.getNorm() - bodyScreenRadius;
						selectedBody.setVelocity(screenNorm > 0 ? mapper.screenToUniverse(bodyToTouchVector.withNorm(screenNorm), DrawingThread.VELOCITY_EXAGGERATION_FACTOR) : Vector.VECTOR_NULL);
					});
				}
				screenPointerCoordinate = screenCoordinate;
			}
			else if(action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_CANCEL) {
				if(movingBody) {
					Log.i(getClass().getName(), String.format("Body %s drag ended", selectedBody.getName()));
				}
				else {
					Log.i(getClass().getName(), String.format("Velocity drag ended for body %s", selectedBody.getName()));
				}
				movingBody = false;
				movingVelocity = false;
			}
			return true;
		}

		//detect velocity arrow tip touch to start velocity editing (only in edit mode)
		//restricted to touch down: on any other action the gesture would latch and hijack the next drag
		if(action == MotionEvent.ACTION_DOWN && simulation.isEditing() && selectedBody != null && !simulation.isRunning() && preferences.isDisplayKinematics() && !selectedBody.getVelocity().isNull()) {
			boolean touchedVelocity = simulation.callLocked(() -> {
				CoordinateMapper mapper = simulation.getMapper();
				if(mapper == null) {
					return false;
				}
				var bodyScreenPosition = mapper.universeToScreen(selectedBody.getPosition());
				var bodyScreenRadius = mapper.distanceToScreen(selectedBody.getRadius());
				var screenVelocity = mapper.universeToScreen(selectedBody.getVelocity(), DrawingThread.VELOCITY_EXAGGERATION_FACTOR);
				var velocityTip = bodyScreenPosition.withTranslation(screenVelocity.withNorm(screenVelocity.getNorm() + bodyScreenRadius));
				return velocityTip.getDistanceTo(screenCoordinate) < forceSelectionError;
			});
			if(touchedVelocity) {
				movingVelocity = true;
				Log.i(getClass().getName(), String.format("Start editing velocity for body %s", selectedBody.getName()));
				return true;
			}
		}

		//manage body selection on touch down only, so panning across a body does not select it
		if(action == MotionEvent.ACTION_DOWN) {
			//resolve the touched body under the lock, then act on the selection outside it
			Body touchedBody = simulation.callLocked(() -> {
				CoordinateMapper mapper = simulation.getMapper();
				Universe universe = simulation.getUniverse();
				if(mapper == null || universe == null) {
					return null;
				}
				return universe.getClosestBody(mapper.screenToUniverse(screenCoordinate), mapper.screenToDistance(bodySelectionTolerancePixels)).orElse(null);
			});
			if(!Objects.equals(touchedBody, selectedBody)) {
				setSelectedBody(touchedBody);
				if(touchedBody != null) {
					Log.i(getClass().getName(), String.format("Body %s selected", touchedBody.getName()));
				}
				else {
					//tapping empty space clears the selection
					Log.i(getClass().getName(), "Body unselected");
				}
			}
		}

		gestureDetector.onTouchEvent(event);
		scaleDetector.onTouchEvent(event);

		switch(action) {
			case MotionEvent.ACTION_DOWN -> {
				screenPointerCoordinate = new Coordinate(event.getX(), event.getY());
				activePointerId = event.getPointerId(event.getActionIndex());
			}

			case MotionEvent.ACTION_MOVE -> {
				if(rotating && event.getPointerCount() >= 2) {
					double touchAngle = getTouchAngle(event);
					//IEEEremainder keeps the delta in [-π, π] when the angle wraps around
					double deltaAngle = Math.IEEEremainder(touchAngle - previousTouchAngle, 2 * Math.PI);
					simulation.runWithMapper(mapper -> mapper.rotate(deltaAngle, (event.getX(0) + event.getX(1)) / 2, (event.getY(0) + event.getY(1)) / 2));
					previousTouchAngle = touchAngle;
				}
				if(activePointerId != INVALID_POINTER_ID) {
					final int activeIndex = event.findPointerIndex(activePointerId);
					if(activeIndex != -1) {
						if(!scaleDetector.isInProgress()) {
							simulation.runWithMapper(mapper -> mapper.pan(event.getX(activeIndex) - screenPointerCoordinate.x(), event.getY(activeIndex) - screenPointerCoordinate.y()));
						}
						screenPointerCoordinate = new Coordinate(event.getX(activeIndex), event.getY(activeIndex));
					}
				}
			}

			case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
				activePointerId = INVALID_POINTER_ID;
				rotating = false;
			}

			case MotionEvent.ACTION_POINTER_DOWN -> {
				if(event.getPointerCount() >= 2) {
					previousTouchAngle = getTouchAngle(event);
					rotating = true;
				}
			}

			case MotionEvent.ACTION_POINTER_UP -> {
				rotating = false;
				final int upPointerIndex = event.getActionIndex();
				final int upPointerId = event.getPointerId(upPointerIndex);
				if(upPointerId == activePointerId) {
					for(int i = 0; i < event.getPointerCount(); i++) {
						if(i != upPointerIndex) {
							screenPointerCoordinate = new Coordinate(event.getX(i), event.getY(i));
							activePointerId = event.getPointerId(i);
							break;
						}
					}
				}
			}
		}

		return true;
	}

	//angle of the segment joining the two first pointers, in radians
	private static double getTouchAngle(@NonNull MotionEvent event) {
		return Math.atan2(event.getY(1) - event.getY(0), event.getX(1) - event.getX(0));
	}

	private class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
		@Override
		public boolean onScale(@NonNull ScaleGestureDetector detector) {
			simulation.runWithMapper(mapper -> mapper.zoom(detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY()));
			return true;
		}
	}

	private class GestureListener extends GestureDetector.SimpleOnGestureListener {
		@Override
		public boolean onDown(@NonNull MotionEvent event) {
			//required to ensure other gesture events are triggered
			return true;
		}

		@Override
		public boolean onSingleTapUp(@NonNull MotionEvent event) {
			//dispatch the accessibility click only for actual taps, not for every finger lift
			//(pinch-to-zoom, drag, long-press releases would otherwise all fire spurious clicks)
			feedback.onClick();
			return true;
		}

		@Override
		public final void onLongPress(@NonNull MotionEvent event) {
			//start the drag under the lock, then run haptic feedback and logging outside it
			Body draggedBody = simulation.callLocked(() -> {
				CoordinateMapper mapper = simulation.getMapper();
				Universe universe = simulation.getUniverse();
				//long-press body dragging is only available in edit mode: prevents accidental drags
				//and accidental history wipes when the user just holds a finger on a planet
				if(!simulation.isEditing() || universe == null || mapper == null) {
					return null;
				}
				Body touchedBody = universe.getClosestBody(mapper.screenToUniverse(new Coordinate(event.getX(), event.getY())), mapper.screenToDistance(bodySelectionTolerancePixels)).orElse(null);
				if(touchedBody == null) {
					return null;
				}
				activePointerId = INVALID_POINTER_ID;
				setSelectedBody(touchedBody);
				movingBody = true;
				//clear history immediately so the stale trail does not linger at the previous position while dragging
				touchedBody.clearHistory();
				return touchedBody;
			});
			if(draggedBody == null) {
				return;
			}
			feedback.onDraggingBody();
			Log.i(getClass().getName(), String.format("Start dragging body %s", draggedBody.getName()));
		}

		@Override
		public final boolean onDoubleTap(@NonNull MotionEvent event) {
			activePointerId = INVALID_POINTER_ID;
			//resolve the touched body and current reference body under the lock, then act on them outside it
			Body[] bodies = simulation.callLocked(() -> {
				CoordinateMapper mapper = simulation.getMapper();
				Universe universe = simulation.getUniverse();
				if(universe == null || mapper == null) {
					return null;
				}
				Body touched = universe.getClosestBody(mapper.screenToUniverse(new Coordinate(event.getX(), event.getY())), mapper.screenToDistance(bodySelectionTolerancePixels)).orElse(null);
				return new Body[] {touched, simulation.getReferenceBody()};
			});
			if(bodies == null) {
				return false;
			}
			Body touchedBody = bodies[0];
			Body currentReferenceBody = bodies[1];
			if(touchedBody != null) {
				//if double-tapping the current reference body, unselect it, otherwise select the touched body as reference
				var newReferenceBody = Objects.equals(touchedBody, currentReferenceBody) ? null : touchedBody;
				simulation.setReferenceBody(newReferenceBody);
				return true;
			}
			else if(currentReferenceBody != null) {
				//double-tap on empty space unselects reference body
				simulation.setReferenceBody(null);
				return true;
			}
			return false;
		}
	}

}
