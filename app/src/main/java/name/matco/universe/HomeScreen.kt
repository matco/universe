package name.matco.universe

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

import name.matco.universe.model.Body

@Composable
fun HomeScreen(viewModel: HomeViewModel = viewModel()) {
	val context = LocalContext.current
	val availableUniverses by viewModel.availableUniverses.collectAsStateWithLifecycle()
	val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
	val isEditing by viewModel.isEditing.collectAsStateWithLifecycle()
	val speed by viewModel.speed.collectAsStateWithLifecycle()
	val hasUniverse by viewModel.hasUniverse.collectAsStateWithLifecycle()
	val universeName by viewModel.universeName.collectAsStateWithLifecycle()
	val bodies by viewModel.bodies.collectAsStateWithLifecycle()
	val referenceBody by viewModel.referenceBody.collectAsStateWithLifecycle()
	val selectedBody by viewModel.selectedBody.collectAsStateWithLifecycle()
	val elapsedTime by viewModel.elapsedTime.collectAsStateWithLifecycle()

	val showResetConfirmDialog by viewModel.showResetConfirmDialog.collectAsStateWithLifecycle()
	val showUniversePickerDialog by viewModel.showUniversePickerDialog.collectAsStateWithLifecycle()
	val showReferenceBodyPickerDialog by viewModel.showReferenceBodyPickerDialog.collectAsStateWithLifecycle()
	val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()

	//height of the top overlay, so the surface can keep its content clear of the header
	//owned by the UI because it is a pure layout concern the ViewModel has no reason to know about
	var topOverlayHeight by remember { mutableIntStateOf(0) }
	//incremented on every reset request
	//the surface observes the change and re-centers the view, which makes the reset a one-shot UI event without the ViewModel ever touching the view
	var viewResetTrigger by rememberSaveable { mutableIntStateOf(0) }

	LaunchedEffect(Unit) {
		var currentToast: Toast? = null
		viewModel.toastMessage.collect { message ->
			currentToast?.cancel()
			val toast = Toast.makeText(context, message, Toast.LENGTH_SHORT)
			toast.show()
			currentToast = toast
		}
	}

	Box(modifier = Modifier.fillMaxSize()) {
		UniverseSurface(
			createView = { viewModel.createUniverseView(it) },
			topOverlayHeight = topOverlayHeight,
			viewResetTrigger = viewResetTrigger
		)
		TopHeader(
			modifier = Modifier.align(Alignment.TopCenter),
			universeName = universeName,
			selectedBody = selectedBody,
			isEditing = isEditing,
			onHeightChanged = { topOverlayHeight = it },
			onLoadUniverse = { viewModel.onLoadUniverse() },
			onUniverseReset = { viewModel.onUniverseReset() },
			onPreferences = { viewModel.onPreferences() },
			onViewReset = {
				viewResetTrigger++
				viewModel.onViewReset()
			},
			onSelectReferenceBody = { viewModel.onSelectReferenceBody() },
			onToggleEditing = { viewModel.onToggleEditing() }
		)
		BottomControlPanel(
			modifier = Modifier.align(Alignment.BottomCenter),
			isPlaying = isPlaying,
			isEditing = isEditing,
			speed = speed,
			elapsedTime = elapsedTime,
			canIncreaseSpeed = speed < HomeViewModel.MAX_SPEED,
			canDecreaseSpeed = speed > HomeViewModel.MIN_SPEED,
			onPlayPauseClicked = {
				if(isPlaying) {
					viewModel.onPause()
				}
				else {
					viewModel.onPlay()
				}
			},
			onSpeedIncreaseClicked = { viewModel.onSpeedIncrease() },
			onSpeedDecreaseClicked = { viewModel.onSpeedDecrease() },
			onStepForwardClicked = { viewModel.onStepForward() }
		)
	}

	if(showResetConfirmDialog) {
		ClearConfirmDialog(
			onDismiss = { viewModel.onDismissResetDialog() },
			onConfirm = { viewModel.onConfirmReset() }
		)
	}

	if(showUniversePickerDialog) {
		UniversePickerDialog(
			universes = availableUniverses,
			cancellable = hasUniverse,
			onDismiss = { viewModel.onDismissUniversePickerDialog() },
			onUniverseSelected = { filename -> viewModel.onUniverseSelected(filename) }
		)
	}

	if(showReferenceBodyPickerDialog) {
		ReferenceBodyPickerDialog(
			bodies = bodies,
			currentReferenceBody = referenceBody,
			onDismiss = { viewModel.onDismissReferenceBodyPickerDialog() },
			onBodySelected = { body -> viewModel.onReferenceBodySelected(body) }
		)
	}

	if(showSettings) {
		//a full-screen dialog keeps the simulation surface alive underneath instead of destroying it
		Dialog(
			onDismissRequest = { viewModel.onDismissSettings() },
			properties = DialogProperties(usePlatformDefaultWidth = false)
		) {
			SettingsScreen(onDismiss = { viewModel.onDismissSettings() })
		}
	}
}

@Composable
fun UniverseSurface(
	modifier: Modifier = Modifier,
	createView: (context: Context) -> UniverseView,
	topOverlayHeight: Int,
	viewResetTrigger: Int
) {
	//the last reset trigger the surface has already handled
	//so the update block only resets on an actual change and not on every unrelated recomposition
	var handledResetTrigger by remember { mutableIntStateOf(viewResetTrigger) }
	AndroidView(
		modifier = modifier.fillMaxSize(),
		factory = createView,
		update = { view ->
			view.setTopOverlayHeight(topOverlayHeight)
			if(viewResetTrigger != handledResetTrigger) {
				handledResetTrigger = viewResetTrigger
				view.resetView()
			}
		}
	)
}

@Composable
fun TopHeader(
	modifier: Modifier = Modifier,
	universeName: String,
	selectedBody: Body?,
	isEditing: Boolean,
	onHeightChanged: (Int) -> Unit,
	onLoadUniverse: () -> Unit,
	onUniverseReset: () -> Unit,
	onPreferences: () -> Unit,
	onViewReset: () -> Unit,
	onSelectReferenceBody: () -> Unit,
	onToggleEditing: () -> Unit
) {
	val buttonSize = 64.dp
	val iconSize = 28.dp
	val buttonModifier = Modifier.size(buttonSize)
	val iconModifier = Modifier.size(iconSize)
	val enabledTint = MaterialTheme.colorScheme.onSurface

	//a plain opaque background keeps the header buttons readable regardless of what the simulation draws behind them;
	//statusBarsPadding + displayCutoutPadding push the content below both the status bar and any camera hole/notch
	Column(
		modifier = modifier
			.fillMaxWidth()
			.background(MaterialTheme.colorScheme.surface)
			.statusBarsPadding()
			.displayCutoutPadding()
			.onGloballyPositioned { onHeightChanged(it.size.height) },
		horizontalAlignment = Alignment.CenterHorizontally
	) {
		//first line: name of the current universe
		Text(
			text = if(selectedBody != null) "$universeName - ${selectedBody.name}" else universeName,
			color = enabledTint,
			fontSize = 20.sp,
			modifier = Modifier.padding(top = 8.dp)
		)

		//second line: controls
		Row(
			horizontalArrangement = Arrangement.Center,
			verticalAlignment = Alignment.CenterVertically
		) {
			//universe-related buttons
			IconButton(onClick = onLoadUniverse, modifier = buttonModifier) {
				Icon(
					Icons.Default.Public,
					contentDescription = stringResource(R.string.action_load_universe),
					tint = enabledTint,
					modifier = iconModifier
				)
			}
			IconButton(onClick = onUniverseReset, modifier = buttonModifier) {
				Icon(
					Icons.Default.Refresh,
					contentDescription = stringResource(R.string.action_universe_reset),
					tint = enabledTint,
					modifier = iconModifier
				)
			}
			Spacer(modifier = Modifier.width(16.dp))
			//view-related buttons
			IconButton(onClick = onViewReset, modifier = buttonModifier) {
				Icon(
					Icons.Default.CenterFocusStrong,
					contentDescription = stringResource(R.string.action_view_reset),
					tint = enabledTint,
					modifier = iconModifier
				)
			}
			IconButton(onClick = onSelectReferenceBody, modifier = buttonModifier) {
				Icon(
					Icons.Default.GpsFixed,
					contentDescription = stringResource(R.string.action_select_reference_body),
					tint = enabledTint,
					modifier = iconModifier
				)
			}
			Spacer(modifier = Modifier.width(16.dp))
			//edit mode toggle: guards body position and velocity edits
			IconButton(onClick = onToggleEditing, modifier = buttonModifier) {
				Icon(
					Icons.Default.Edit,
					contentDescription = stringResource(R.string.action_toggle_editing),
					tint = if(isEditing) MaterialTheme.colorScheme.primary else enabledTint,
					modifier = iconModifier
				)
			}
			Spacer(modifier = Modifier.width(16.dp))
			IconButton(onClick = onPreferences, modifier = buttonModifier) {
				Icon(
					Icons.Default.Settings,
					contentDescription = stringResource(R.string.action_preferences),
					tint = enabledTint,
					modifier = iconModifier
				)
			}
		}
	}
}

@Composable
fun BottomControlPanel(
	modifier: Modifier = Modifier,
	isPlaying: Boolean,
	isEditing: Boolean,
	speed: Float,
	elapsedTime: Double,
	canIncreaseSpeed: Boolean,
	canDecreaseSpeed: Boolean,
	onPlayPauseClicked: () -> Unit,
	onStepForwardClicked: () -> Unit,
	onSpeedIncreaseClicked: () -> Unit,
	onSpeedDecreaseClicked: () -> Unit
) {
	//playback controls are hidden in edit mode to avoid changing the simulation state while editing
	if(isEditing) {
		return
	}

	val context = LocalContext.current
	val buttonSize = 64.dp
	val iconSize = 28.dp
	val buttonModifier = Modifier.size(buttonSize)
	val iconModifier = Modifier.size(iconSize)
	val enabledTint = MaterialTheme.colorScheme.onSurface
	val disabledTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)

	//elapsed time sits on top of the simulation controls; the whole block hugs the bottom of the screen
	Column(
		modifier = modifier
			.fillMaxWidth()
			.navigationBarsPadding(),
		horizontalAlignment = Alignment.CenterHorizontally
	) {
		Text(
			text = Formatters.formatDuration(context, elapsedTime),
			color = enabledTint,
			fontSize = 16.sp
		)
		Row(
			horizontalArrangement = Arrangement.Center,
			verticalAlignment = Alignment.CenterVertically
		) {
			IconButton(onClick = onSpeedDecreaseClicked, enabled = canDecreaseSpeed, modifier = buttonModifier) {
				Icon(
					Icons.Default.FastRewind,
					contentDescription = stringResource(R.string.control_speed_decrease),
					tint = if(canDecreaseSpeed) enabledTint else disabledTint,
					modifier = iconModifier
				)
			}
			val speedText = if(speed >= 1f) {
				stringResource(R.string.speed_label_fast, speed.toInt())
			}
			else {
				stringResource(R.string.speed_label_slow, (1f / speed).toInt())
			}
			Text(text = speedText, color = enabledTint, fontSize = 18.sp)
			IconButton(onClick = onSpeedIncreaseClicked, enabled = canIncreaseSpeed, modifier = buttonModifier) {
				Icon(
					Icons.Default.FastForward,
					contentDescription = stringResource(R.string.control_speed_increase),
					tint = if(canIncreaseSpeed) enabledTint else disabledTint,
					modifier = iconModifier
				)
			}
			IconButton(onClick = onPlayPauseClicked, modifier = buttonModifier) {
				if(isPlaying) {
					Icon(
						Icons.Default.Pause,
						contentDescription = stringResource(R.string.control_pause),
						tint = enabledTint,
						modifier = iconModifier
					)
				}
				else {
					Icon(
						Icons.Default.PlayArrow,
						contentDescription = stringResource(R.string.control_play),
						tint = enabledTint,
						modifier = iconModifier
					)
				}
			}
			IconButton(onClick = onStepForwardClicked, modifier = buttonModifier) {
				Icon(
					Icons.Default.SkipNext,
					contentDescription = stringResource(R.string.control_step_forward),
					tint = enabledTint,
					modifier = iconModifier
				)
			}
		}
	}
}

@Composable
fun ClearConfirmDialog(
	onDismiss: () -> Unit,
	onConfirm: () -> Unit
) {
	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(stringResource(R.string.action_reset_sure)) },
		confirmButton = {
			TextButton(onClick = onConfirm) {
				Text(stringResource(R.string.action_reset_confirm))
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) {
				Text(stringResource(R.string.action_reset_dismiss))
			}
		}
	)
}

@Composable
fun UniversePickerDialog(
	universes: List<UniverseLoader.UniverseOption>,
	cancellable: Boolean,
	onDismiss: () -> Unit,
	onUniverseSelected: (String) -> Unit
) {
	val context = LocalContext.current
	AlertDialog(
		onDismissRequest = { if(cancellable) onDismiss() },
		title = { Text(stringResource(R.string.action_load_universe)) },
		text = {
			Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
				universes.forEach { option ->
					TextButton(
						modifier = Modifier.fillMaxWidth(),
						onClick = { onUniverseSelected(option.filename) }
					) {
						Column(
							modifier = Modifier.fillMaxWidth(),
							horizontalAlignment = Alignment.Start
						) {
							Text(option.label)
							Text(
								text = pluralStringResource(R.plurals.universe_bodies_count, option.bodyCount, option.bodyCount),
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								fontSize = 12.sp
							)
							Text(
								text = stringResource(
									R.string.universe_details,
									Formatters.formatGravityConstant(context, option.gravityConstant),
									Formatters.formatDuration(context, option.timeUnit)
								),
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								fontSize = 12.sp
							)
						}
					}
				}
			}
		},
		confirmButton = {},
		dismissButton = {
			if(cancellable) {
				TextButton(onClick = onDismiss) {
					Text(stringResource(R.string.action_reset_dismiss))
				}
			}
		}
	)
}

@Composable
fun ReferenceBodyPickerDialog(
	bodies: List<Body>,
	currentReferenceBody: Body?,
	onDismiss: () -> Unit,
	onBodySelected: (Body?) -> Unit
) {
	val context = LocalContext.current
	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(stringResource(R.string.action_select_reference_body)) },
		text = {
			Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
				TextButton(
					modifier = Modifier.fillMaxWidth(),
					onClick = { onBodySelected(null) }
				) {
					Row(
						modifier = Modifier.fillMaxWidth(),
						horizontalArrangement = Arrangement.SpaceBetween,
						verticalAlignment = Alignment.CenterVertically
					) {
						Column(horizontalAlignment = Alignment.Start) {
							Text(stringResource(R.string.reference_body_none))
							Text(
								text = stringResource(R.string.reference_body_none_details),
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								fontSize = 12.sp
							)
						}
						if(currentReferenceBody == null) {
							Text(
								text = stringResource(R.string.reference_body_current),
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								fontSize = 12.sp
							)
						}
					}
				}
				bodies.forEach { body ->
					TextButton(
						modifier = Modifier.fillMaxWidth(),
						onClick = { onBodySelected(body) }
					) {
						Row(
							modifier = Modifier.fillMaxWidth(),
							horizontalArrangement = Arrangement.SpaceBetween,
							verticalAlignment = Alignment.CenterVertically
						) {
							Column(horizontalAlignment = Alignment.Start) {
								Text(body.name)
								Text(
									text = stringResource(
										R.string.body_details,
										Formatters.formatMass(context, body.mass),
										Formatters.formatDistance(context, body.radius)
									),
									color = MaterialTheme.colorScheme.onSurfaceVariant,
									fontSize = 12.sp
								)
							}
							if(body == currentReferenceBody) {
								Text(
									text = stringResource(R.string.reference_body_current),
									color = MaterialTheme.colorScheme.onSurfaceVariant,
									fontSize = 12.sp
								)
							}
						}
					}
				}
			}
		},
		confirmButton = {},
		dismissButton = {
			TextButton(onClick = onDismiss) {
				Text(stringResource(R.string.action_reset_dismiss))
			}
		}
	)
}
