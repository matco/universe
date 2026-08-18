package name.matco.universe;

import java.util.Random;

/**
 * Generates the procedural explosion sound as raw PCM 16-bit samples.
 * The samples are generated once when the class is loaded and cached for reuse.
 */
public final class SoundGenerator {

	public static final int SAMPLE_RATE = 48000;
	private static final float DURATION_SECONDS = 2.0f;

	//generated once when the class is loaded, then reused for the whole application lifecycle
	private static final short[] EXPLOSION_SAMPLES = generateExplosionSamples();

	private SoundGenerator() {
	}

	public static short[] getExplosionSamples() {
		return EXPLOSION_SAMPLES;
	}

	private static short[] generateExplosionSamples() {
		int numSamples = (int) (SAMPLE_RATE * DURATION_SECONDS);
		float[] buffer = new float[numSamples];
		//fixed seed so the generated waveform is reproducible across runs
		Random random = new Random(0L);

		//IIR filter states
		//deep-bass: alpha = 1 - exp(-2π * 50 / 48000) ≈ 0.0065, cutoff ~50 Hz
		float deepBass = 0f;
		//mid-rumble: two cascaded stages, alpha ≈ 0.0195, cutoff ~150 Hz
		float midRumble1 = 0f, midRumble2 = 0f;

		for(int i = 0; i < numSamples; i++) {
			float t = (float) i / SAMPLE_RATE;
			float noise = random.nextFloat() * 2f - 1f;

			//deep bass filter (~50 Hz)
			deepBass = 0.0065f * noise + 0.9935f * deepBass;

			//mid-rumble: two cascaded low-pass filters (~150 Hz)
			midRumble1 = 0.0195f * noise + 0.9805f * midRumble1;
			midRumble2 = 0.0195f * midRumble1 + 0.9805f * midRumble2;

			//sub-bass boom at 40 Hz: linear rise to peak at 30ms, then slow decay
			//this simulates the pressure wave arriving rather than an instant pop
			float boomEnv = t < 0.03f
					? t / 0.03f
					: (float) Math.exp(-(t - 0.03f) * 3.0f);
			float boom = (float) Math.sin(2 * Math.PI * 40.0 * t) * boomEnv;

			//deep rumble: sustained low-end thunder, decays over ~1.3s
			float bass = deepBass * (float) Math.exp(-t * 1.5f);

			//mid-frequency body: texture of the explosion, faster decay
			float mid = midRumble2 * (float) Math.exp(-t * 2.5f);

			//initial shock wave crack: sharp broadband transient for first 15ms only
			float crack = i < (int) (SAMPLE_RATE * 0.015f) ? noise * (float) Math.exp(-t * 200f) : 0f;

			buffer[i] = 0.30f * boom + 0.35f * bass + 0.25f * mid + 0.10f * crack;
		}

		//normalize to full scale for maximum loudness
		float maxAbs = 0f;
		for(float sample : buffer) {
			if(Math.abs(sample) > maxAbs) {
				maxAbs = Math.abs(sample);
			}
		}

		short[] result = new short[numSamples];
		float scale = maxAbs > 0f ? 32767f / maxAbs : 1f;
		for(int i = 0; i < numSamples; i++) {
			result[i] = (short) (buffer[i] * scale);
		}
		return result;
	}
}
