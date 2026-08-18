package name.matco.universe;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.SystemClock;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import name.matco.universe.model.Body;
import name.matco.universe.model.Explosion;

/**
 * Plays sound and vibration feedback for explosions.
 * Reacts directly to {@link Simulation.Listener#onCollision}, decoupled from the render loop.
 * Feedback is never dropped by a missed frame or a torn-down drawing surface.
 */
public class ExplosionFeedbackPlayer implements Simulation.Listener {

	private static final int VIBRATION_DURATION_MS = 150;

	@NonNull
	private final Simulation simulation;
	@NonNull
	private final DisplayPreferences preferences;

	@NonNull
	private final AudioTrack explosionTrack;

	@Nullable
	private final Vibrator vibrator;
	@NonNull
	private final VibrationAttributes vibrationAttributes;

	private long lastVibrationTime = 0;

	public ExplosionFeedbackPlayer(@NonNull Simulation simulation, @NonNull Context context, @NonNull DisplayPreferences preferences) {
		this.simulation = simulation;
		this.preferences = preferences;

		AudioAttributes audioAttributes = new AudioAttributes.Builder()
				.setUsage(AudioAttributes.USAGE_GAME)
				.setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
				.build();

		short[] samples = SoundGenerator.getExplosionSamples();
		AudioFormat audioFormat = new AudioFormat.Builder()
				.setEncoding(AudioFormat.ENCODING_PCM_16BIT)
				.setSampleRate(SoundGenerator.SAMPLE_RATE)
				.setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
				.build();
		explosionTrack = new AudioTrack.Builder()
				.setAudioAttributes(audioAttributes)
				.setAudioFormat(audioFormat)
				.setBufferSizeInBytes(samples.length * 2)
				.setTransferMode(AudioTrack.MODE_STATIC)
				.build();
		explosionTrack.write(samples, 0, samples.length);

		VibratorManager vibratorManager = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
		vibrator = vibratorManager != null ? vibratorManager.getDefaultVibrator() : null;
		vibrationAttributes = new VibrationAttributes.Builder()
				.setUsage(VibrationAttributes.USAGE_MEDIA)
				.build();

		simulation.addListener(this);
	}

	@Override
	public void onCollision(@NonNull Body destroyedBody, @NonNull Body survivingBody, @NonNull Explosion explosion) {
		if(preferences.isUseSounds()) {
			explosionTrack.stop();
			explosionTrack.reloadStaticData();
			explosionTrack.play();
		}
		if(preferences.isUseVibration() && vibrator != null && vibrator.hasVibrator()) {
			long currentTime = SystemClock.elapsedRealtime();
			if(currentTime - lastVibrationTime > VIBRATION_DURATION_MS) {
				//snappy, intense burst for impact
				vibrator.vibrate(VibrationEffect.createOneShot(VIBRATION_DURATION_MS, VibrationEffect.DEFAULT_AMPLITUDE), vibrationAttributes);
				lastVibrationTime = currentTime;
			}
		}
	}

	/**
	 * Stops reacting to explosions and releases the audio track. Must only be called once.
	 */
	public void release() {
		simulation.removeListener(this);
		explosionTrack.release();
	}

}
