package name.matco.universe

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Single activity of the application.
 * Hosts the Compose home screen and keeps the screen on while running.
 */
class HomeActivity : ComponentActivity() {

	private val viewModel: HomeViewModel by viewModels()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		enableEdgeToEdge()
		WindowInsetsControllerCompat(window, window.decorView).let { controller ->
			controller.hide(WindowInsetsCompat.Type.systemBars())
			controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
		}

		window.attributes = window.attributes.also {
			it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
		}
		window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

		setContent {
			//the simulation is drawn on a black surface, so the whole UI always uses the dark scheme
			MaterialTheme(colorScheme = darkColorScheme()) {
				HomeScreen(viewModel)
			}
		}
	}

	override fun onPause() {
		super.onPause()
		if(!isChangingConfigurations) {
			viewModel.onEnterBackground()
		}
	}
}
