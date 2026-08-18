package name.matco.universe

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import name.matco.universe.model.Body
import name.matco.universe.model.Explosion
import name.matco.universe.model.Universe
import java.io.IOException

/**
 * Owns the [Simulation] and exposes its state to the Compose UI as observable flows, translating user actions into simulation commands.
 * Persists and restores the universe across configuration changes and process death.
 */
class HomeViewModel(application: Application, private val savedStateHandle: SavedStateHandle)
	: AndroidViewModel(application), Simulation.Listener {

	companion object {
		const val MIN_SPEED = 1f / 4f
		const val MAX_SPEED = 32f
		private const val SAVED_UNIVERSE = "universe"
	}

	//the ViewModel owns the simulation
	//the UI never touches it directly, it only goes through the flows and methods exposed below
	private val simulation = Simulation()

	//these state flows are owned by the Simulation
	//the ViewModel only re-exposes them to Compose
	val isEditing: StateFlow<Boolean> = simulation.editing
	val selectedBody: StateFlow<Body?> = simulation.selectedBody
	val elapsedTime: StateFlow<Double> = simulation.elapsedTime

	//these state flows are owned by the ViewModel
	//referenceBody cannot simply re-expose a Simulation flow like isEditing and selectedBody do
	//the Simulation only reports its changes as a previous/new pair through the listener callback, because UniverseView needs both values to keep the view stable
	private val _referenceBody = MutableStateFlow<Body?>(null)
	val referenceBody: StateFlow<Body?> = _referenceBody.asStateFlow()

	private val _isPlaying = MutableStateFlow(false)
	val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

	private val _speed = MutableStateFlow(1f)
	val speed: StateFlow<Float> = _speed.asStateFlow()

	private val _hasUniverse = MutableStateFlow(false)
	val hasUniverse: StateFlow<Boolean> = _hasUniverse.asStateFlow()

	private val _universeName = MutableStateFlow("")
	val universeName: StateFlow<String> = _universeName.asStateFlow()

	private val _bodies = MutableStateFlow<List<Body>>(emptyList())
	val bodies: StateFlow<List<Body>> = _bodies.asStateFlow()

	private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 1)
	val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

	//dialogs
	private val _showResetConfirmDialog = MutableStateFlow(false)
	val showResetConfirmDialog: StateFlow<Boolean> = _showResetConfirmDialog.asStateFlow()

	private val _showUniversePickerDialog = MutableStateFlow(false)
	val showUniversePickerDialog: StateFlow<Boolean> = _showUniversePickerDialog.asStateFlow()

	private val _showReferenceBodyPickerDialog = MutableStateFlow(false)
	val showReferenceBodyPickerDialog: StateFlow<Boolean> = _showReferenceBodyPickerDialog.asStateFlow()

	private val _showSettings = MutableStateFlow(false)
	val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

	//null until the asset listing has completed, so callers can tell "not loaded yet" apart from "no universes found"
	private val loadedUniverses: StateFlow<List<UniverseLoader.UniverseOption>?> = flow {
		emit(withContext(Dispatchers.IO) {
			try {
				UniverseLoader.listUniverses(application)
			}
			catch(e: IOException) {
				emptyList()
			}
		})
	}.stateIn(viewModelScope, SharingStarted.Eagerly, null)

	//non-null view for the UI: an empty list while loading or when nothing was found
	val availableUniverses: StateFlow<List<UniverseLoader.UniverseOption>> =
		loadedUniverses
			.map { it.orEmpty() }
			.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

	private var lastUniverseFileName: String? = null

	init {
		simulation.addListener(this)
		viewModelScope.launch {
			//wait for the listing to complete (non-null), which may legitimately be an empty list;
			//using filterNotNull avoids hanging forever when no universe is found
			val options = loadedUniverses.filterNotNull().first()

			val savedFilename = Preferences.get(application).getString(Preferences.LAST_UNIVERSE, null)
			if(savedFilename != null && options.any { it.filename == savedFilename }) {
				lastUniverseFileName = savedFilename
			}

			val savedUniverse = savedStateHandle.get<SavedUniverse>(SAVED_UNIVERSE)
			when {
				savedUniverse != null -> {
					simulation.setUniverse(savedUniverse.universe())
					simulation.referenceBody = savedUniverse.referenceBody()
				}
				lastUniverseFileName != null -> loadUniverse(lastUniverseFileName!!)
				options.isNotEmpty() -> _showUniversePickerDialog.value = true
				else -> _toastMessage.tryEmit(application.getString(R.string.no_universes_available))
			}
		}
	}

	private fun loadUniverse(filename: String) {
		viewModelScope.launch {
			try {
				val loaded = withContext(Dispatchers.IO) { UniverseLoader.loadUniverse(getApplication(), filename) }
				simulation.setUniverse(loaded.universe())
				simulation.referenceBody = loaded.referenceBody()
				savedStateHandle[SAVED_UNIVERSE] = SavedUniverse(loaded.universe(), loaded.referenceBody())
			}
			catch(e: Exception) {
				_toastMessage.tryEmit(e.cause?.message ?: e.message ?: e.toString())
				_showUniversePickerDialog.value = true
			}
		}
	}

	fun onPlay() {
		simulation.isRunning = true
	}

	fun onPause() {
		simulation.isRunning = false
	}

	fun onStepForward() {
		simulation.step()
	}

	fun onSpeedIncrease() {
		simulation.speed = (_speed.value * 2).coerceAtMost(MAX_SPEED)
	}

	fun onSpeedDecrease() {
		simulation.speed = (_speed.value / 2).coerceAtLeast(MIN_SPEED)
	}

	//called from the Activity's lifecycle callback: pause the simulation while the app is not in the foreground
	fun onEnterBackground() {
		simulation.isRunning = false
		//capture the live universe (including any edits or simulation progress)
		//so it survives process death instead of only ever reflecting the last explicitly loaded file
		//running under the simulation lock ensures the last physics tick has completed before we walk the bodies
		simulation.runLocked {
			simulation.universe?.let {
				savedStateHandle[SAVED_UNIVERSE] = SavedUniverse(it, simulation.referenceBody)
			}
		}
	}

	fun onToggleEditing() {
		simulation.isEditing = !simulation.isEditing
	}

	fun onLoadUniverse() {
		_showUniversePickerDialog.value = true
	}

	fun onDismissUniversePickerDialog() {
		_showUniversePickerDialog.value = false
	}

	fun onUniverseSelected(filename: String) {
		lastUniverseFileName = filename
		_showUniversePickerDialog.value = false
		Preferences.get(getApplication()).edit {
			putString(Preferences.LAST_UNIVERSE, filename)
		}
		loadUniverse(filename)
	}

	//creates the rendering surface bound to the ViewModel's simulation
	//called from the AndroidView factory so the Composable never needs a reference to the simulation itself
	fun createUniverseView(context: Context): UniverseView =
		UniverseView(context, simulation)

	//the reset itself is a pure view concern driven from Compose; the ViewModel only owns the user feedback
	fun onViewReset() {
		_toastMessage.tryEmit(getApplication<Application>().getString(R.string.toast_view_reset))
	}

	fun onUniverseReset() {
		_showResetConfirmDialog.value = true
	}

	fun onConfirmReset() {
		_showResetConfirmDialog.value = false
		lastUniverseFileName?.let { loadUniverse(it) }
		_toastMessage.tryEmit(getApplication<Application>().getString(R.string.toast_universe_reset))
	}

	fun onDismissResetDialog() {
		_showResetConfirmDialog.value = false
	}

	fun onSelectReferenceBody() {
		_bodies.value = simulation.bodies
		_referenceBody.value = simulation.referenceBody
		_showReferenceBodyPickerDialog.value = true
	}

	fun onReferenceBodySelected(body: Body?) {
		simulation.referenceBody = body
		_showReferenceBodyPickerDialog.value = false
	}

	fun onDismissReferenceBodyPickerDialog() {
		_showReferenceBodyPickerDialog.value = false
	}

	fun onPreferences() {
		_showSettings.value = true
	}

	fun onDismissSettings() {
		_showSettings.value = false
	}

	override fun onCleared() {
		simulation.removeListener(this)
		simulation.shutdown()
	}

	//Simulation.Listener fired from the physics thread
	//StateFlow.value / SharedFlow.tryEmit are thread-safe, so no marshaling is needed
	//Compose collectors receive updates on the main thread naturally
	override fun onUniverseChanged(universe: Universe) {
		_hasUniverse.value = true
		_universeName.value = universe.name
		_bodies.value = simulation.bodies
		_referenceBody.value = simulation.referenceBody
		_isPlaying.value = false
		_speed.value = simulation.speed
	}

	override fun onRunningChanged(running: Boolean) {
		_isPlaying.value = running
	}

	override fun onSpeedChanged(speed: Float) {
		_speed.value = speed
	}

	override fun onReferenceBodyChanged(previousReferenceBody: Body?, referenceBody: Body?) {
		_referenceBody.value = referenceBody
	}

	override fun onOverflow() {
		_isPlaying.value = false
		_toastMessage.tryEmit(getApplication<Application>().getString(R.string.simulation_overflow))
	}

	override fun onCollision(destroyedBody: Body, survivingBody: Body, explosion: Explosion) {
		//the Simulation already clears the selection and transfers the reference body when needed
		_bodies.value = simulation.bodies
	}
}
