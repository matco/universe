package name.matco.universe;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import name.matco.universe.model.Body;

/**
 * Keys, default values and accessor for the application preferences.
 * Shared by the Compose settings screen, the home view model and {@link UniverseView}.
 */
public final class Preferences {

	private static final String FILE_NAME = "universe_preferences";

	public static final String LAST_UNIVERSE = "last_universe";

	public static final String USE_SOUNDS = "use_sounds";
	public static final String USE_VIBRATIONS = "use_vibrations";
	public static final String DISPLAY_LABELS = "display_labels";
	public static final String DISPLAY_KINEMATICS = "display_kinematics";
	public static final String DISPLAY_BACKGROUND_STARS = "display_background_stars";
	public static final String ORBIT_TRAIL_LENGTH = "orbit_trail_length";
	public static final String DISPLAY_FPS = "display_fps";
	public static final String DISPLAY_POINTER_COORDINATES = "display_pointer_coordinates";

	public static final boolean DEFAULT_USE_SOUNDS = true;
	public static final boolean DEFAULT_USE_VIBRATIONS = true;
	public static final boolean DEFAULT_DISPLAY_LABELS = false;
	public static final boolean DEFAULT_DISPLAY_KINEMATICS = false;
	public static final boolean DEFAULT_DISPLAY_BACKGROUND_STARS = true;
	public static final int DEFAULT_ORBIT_TRAIL_LENGTH = 0;
	public static final boolean DEFAULT_DISPLAY_FPS = false;
	public static final boolean DEFAULT_DISPLAY_POINTER_COORDINATES = false;

	//trail lengths offered by the settings screen, in the same order as R.array.orbit_trail_length_entries
	public static final int[] ORBIT_TRAIL_LENGTHS = {0, 100, 500, Body.HISTORY_SIZE};

	private Preferences() {
	}

	@NonNull
	public static SharedPreferences get(@NonNull Context context) {
		return context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE);
	}
}
