package name.matco.universe

import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onDismiss: () -> Unit) {
	val context = LocalContext.current
	val preferences = remember { Preferences.get(context) }

	Scaffold(
		topBar = {
			TopAppBar(
				title = { Text(stringResource(R.string.preferences_title)) },
				navigationIcon = {
					IconButton(onClick = onDismiss) {
						Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.preferences_close))
					}
				}
			)
		}
	) { contentPadding ->
		Column(
			modifier = Modifier
				.padding(contentPadding)
				.verticalScroll(rememberScrollState())
		) {
			CategoryTitle(R.string.preferences_category_display)
			SwitchSetting(
				preferences,
				Preferences.DISPLAY_LABELS,
				Preferences.DEFAULT_DISPLAY_LABELS,
				R.string.preferences_display_labels,
				R.string.preferences_display_labels_summary
			)
			SwitchSetting(
				preferences,
				Preferences.DISPLAY_KINEMATICS,
				Preferences.DEFAULT_DISPLAY_KINEMATICS,
				R.string.preferences_display_kinematics,
				R.string.preferences_display_kinematics_summary
			)
			SwitchSetting(
				preferences,
				Preferences.DISPLAY_BACKGROUND_STARS,
				Preferences.DEFAULT_DISPLAY_BACKGROUND_STARS,
				R.string.preferences_display_background_stars,
				R.string.preferences_display_background_stars_summary
			)
			OrbitTrailLengthSetting(preferences)

			CategoryTitle(R.string.preferences_category_explosions)
			SwitchSetting(
				preferences,
				Preferences.USE_SOUNDS,
				Preferences.DEFAULT_USE_SOUNDS,
				R.string.preferences_use_sounds,
				R.string.preferences_use_sounds_summary
			)
			SwitchSetting(
				preferences,
				Preferences.USE_VIBRATIONS,
				Preferences.DEFAULT_USE_VIBRATIONS,
				R.string.preferences_use_vibrations,
				R.string.preferences_use_vibrations_summary
			)

			CategoryTitle(R.string.preferences_category_debug)
			SwitchSetting(
				preferences,
				Preferences.DISPLAY_FPS,
				Preferences.DEFAULT_DISPLAY_FPS,
				R.string.preferences_display_fps,
				R.string.preferences_display_fps_summary
			)
			SwitchSetting(
				preferences,
				Preferences.DISPLAY_POINTER_COORDINATES,
				Preferences.DEFAULT_DISPLAY_POINTER_COORDINATES,
				R.string.preferences_display_pointer_coordinates,
				R.string.preferences_display_pointer_coordinates_summary
			)
		}
	}
}

@Composable
private fun CategoryTitle(@StringRes title: Int) {
	HorizontalDivider()
	Text(
		text = stringResource(title),
		style = MaterialTheme.typography.titleSmall,
		color = MaterialTheme.colorScheme.primary,
		modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
	)
}

@Composable
private fun SwitchSetting(
	preferences: SharedPreferences,
	key: String,
	defaultValue: Boolean,
	@StringRes title: Int,
	@StringRes summary: Int
) {
	var checked by remember { mutableStateOf(preferences.getBoolean(key, defaultValue)) }

	DisposableEffect(preferences, key) {
		val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, changedKey ->
			if(key == changedKey) {
				checked = prefs.getBoolean(key, defaultValue)
			}
		}
		preferences.registerOnSharedPreferenceChangeListener(listener)
		onDispose {
			preferences.unregisterOnSharedPreferenceChangeListener(listener)
		}
	}

	//writing to the preferences is what notifies UniverseView, through its change listener
	val toggle = {
		val newValue = !checked
		preferences.edit { putBoolean(key, newValue) }
	}
	ListItem(
		modifier = Modifier.clickable(onClick = toggle),
		headlineContent = { Text(stringResource(title)) },
		supportingContent = { Text(stringResource(summary)) },
		trailingContent = { Switch(checked = checked, onCheckedChange = { toggle() }) }
	)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrbitTrailLengthSetting(preferences: SharedPreferences) {
	val labels = stringArrayResource(R.array.orbit_trail_length_entries)
	var length by remember { mutableIntStateOf(preferences.getInt(Preferences.ORBIT_TRAIL_LENGTH, Preferences.DEFAULT_ORBIT_TRAIL_LENGTH)) }

	DisposableEffect(preferences) {
		val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
			if(key == Preferences.ORBIT_TRAIL_LENGTH) {
				length = prefs.getInt(key, Preferences.DEFAULT_ORBIT_TRAIL_LENGTH)
			}
		}
		preferences.registerOnSharedPreferenceChangeListener(listener)
		onDispose {
			preferences.unregisterOnSharedPreferenceChangeListener(listener)
		}
	}

	Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
		Text(text = stringResource(R.string.preferences_orbit_trail_length), style = MaterialTheme.typography.bodyLarge)
		Text(
			text = stringResource(R.string.preferences_orbit_trail_length_summary),
			style = MaterialTheme.typography.bodyMedium,
			color = MaterialTheme.colorScheme.onSurfaceVariant
		)
		SingleChoiceSegmentedButtonRow(
			modifier = Modifier
				.fillMaxWidth()
				.padding(top = 8.dp)
		) {
			Preferences.ORBIT_TRAIL_LENGTHS.forEachIndexed { index, value ->
				SegmentedButton(
					selected = value == length,
					onClick = {
						length = value
						preferences.edit { putInt(Preferences.ORBIT_TRAIL_LENGTH, value) }
					},
					shape = SegmentedButtonDefaults.itemShape(index, Preferences.ORBIT_TRAIL_LENGTHS.size)
				) {
					Text(labels[index])
				}
			}
		}
	}
}
