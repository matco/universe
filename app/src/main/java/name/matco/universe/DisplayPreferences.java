package name.matco.universe;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

/**
 * Caches the display preferences so the drawing thread never touches {@link SharedPreferences}.
 * Written by the main thread, read by the drawing thread.
 */
public class DisplayPreferences {

	@NonNull
	private final SharedPreferences preferences;

	private final SharedPreferences.OnSharedPreferenceChangeListener changeListener = (changed, key) -> refresh();

	private volatile boolean displayFps;
	private volatile boolean displayPointerCoordinates;
	private volatile int orbitTrailLength;
	private volatile boolean displayKinematics;
	private volatile boolean displayLabels;
	private volatile boolean displayBackgroundStars;
	private volatile boolean useSounds;
	private volatile boolean useVibration;

	public DisplayPreferences(@NonNull Context context) {
		//normalized to the application context: SharedPreferences instances are process-scoped anyway, but this
		//guarantees the registered listener can never be tied to an Activity context that outlives its usefulness
		preferences = Preferences.get(context.getApplicationContext());
		refresh();
	}

	public void startListening() {
		preferences.registerOnSharedPreferenceChangeListener(changeListener);
		refresh();
	}

	public void stopListening() {
		preferences.unregisterOnSharedPreferenceChangeListener(changeListener);
	}

	private void refresh() {
		displayFps = preferences.getBoolean(Preferences.DISPLAY_FPS, Preferences.DEFAULT_DISPLAY_FPS);
		displayPointerCoordinates = preferences.getBoolean(Preferences.DISPLAY_POINTER_COORDINATES, Preferences.DEFAULT_DISPLAY_POINTER_COORDINATES);
		orbitTrailLength = preferences.getInt(Preferences.ORBIT_TRAIL_LENGTH, Preferences.DEFAULT_ORBIT_TRAIL_LENGTH);
		displayKinematics = preferences.getBoolean(Preferences.DISPLAY_KINEMATICS, Preferences.DEFAULT_DISPLAY_KINEMATICS);
		displayLabels = preferences.getBoolean(Preferences.DISPLAY_LABELS, Preferences.DEFAULT_DISPLAY_LABELS);
		displayBackgroundStars = preferences.getBoolean(Preferences.DISPLAY_BACKGROUND_STARS, Preferences.DEFAULT_DISPLAY_BACKGROUND_STARS);
		useSounds = preferences.getBoolean(Preferences.USE_SOUNDS, Preferences.DEFAULT_USE_SOUNDS);
		useVibration = preferences.getBoolean(Preferences.USE_VIBRATIONS, Preferences.DEFAULT_USE_VIBRATIONS);
	}

	public boolean isDisplayFps() {
		return displayFps;
	}

	public boolean isDisplayPointerCoordinates() {
		return displayPointerCoordinates;
	}

	public int getOrbitTrailLength() {
		return orbitTrailLength;
	}

	public boolean isDisplayKinematics() {
		return displayKinematics;
	}

	public boolean isDisplayLabels() {
		return displayLabels;
	}

	public boolean isDisplayBackgroundStars() {
		return displayBackgroundStars;
	}

	public boolean isUseSounds() {
		return useSounds;
	}

	public boolean isUseVibration() {
		return useVibration;
	}

}
