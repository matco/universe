package name.matco.universe;

import android.content.Context;

import androidx.annotation.NonNull;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Reusable formatting helpers for user-facing values (gravity constant, elapsed time, time unit, ...).
 * Kept as static methods so both Java and Kotlin code can use them uniformly.
 */
public final class Formatters {

	private static final double SECONDS_PER_MINUTE = 60d;
	private static final double SECONDS_PER_HOUR = 3_600d;
	private static final double SECONDS_PER_DAY = 86_400d;
	/**
	 * Number of seconds in a Julian year (365.25 days × 86400 s/day). Used as the canonical definition of "year" for
	 * the elapsed-time formatter so that both leap and non-leap years average out to the same display unit.
	 */
	private static final double SECONDS_PER_YEAR = 31_557_600d;

	private Formatters() {
	}

	/**
	 * Formats a gravity constant value with SI units.
	 * Uses scientific notation when the value is very small or very large.
	 */
	@NonNull
	public static String formatGravityConstant(@NonNull Context context, double gravityConstant) {
		return formatWithUnit(context, gravityConstant, R.string.gravity_scientific, R.string.gravity_plain);
	}

	/**
	 * Formats a mass in kilograms.
	 * Uses scientific notation when the value is very small or very large.
	 */
	@NonNull
	public static String formatMass(@NonNull Context context, double kilograms) {
		return formatWithUnit(context, kilograms, R.string.mass_scientific, R.string.mass_plain);
	}

	/**
	 * Formats a distance in meters.
	 * Uses scientific notation when the value is very small or very large.
	 */
	@NonNull
	public static String formatDistance(@NonNull Context context, double meters) {
		return formatWithUnit(context, meters, R.string.distance_scientific, R.string.distance_plain);
	}

	@NonNull
	private static String formatWithUnit(@NonNull Context context, double value, int scientificResourceId, int plainResourceId) {
		double absolute = Math.abs(value);
		if(absolute > 0 && (absolute < 0.01 || absolute >= 1_000)) {
			int exponent = (int) Math.floor(Math.log10(absolute));
			double mantissa = value / Math.pow(10, exponent);
			return context.getString(scientificResourceId, formatNumber(mantissa, 3), exponent);
		}
		return context.getString(plainResourceId, formatNumber(value, 3));
	}

	/**
	 * Formats a number with up to {@code maxDecimals} decimals, stripping any trailing zeros
	 * (and the decimal separator when the fractional part is empty).
	 */
	@NonNull
	private static String formatNumber(double value, int maxDecimals) {
		NumberFormat numberFormat = NumberFormat.getNumberInstance(Locale.getDefault());
		numberFormat.setMaximumFractionDigits(maxDecimals);
		numberFormat.setMinimumFractionDigits(0);
		numberFormat.setGroupingUsed(false);
		return numberFormat.format(value);
	}

	/**
	 * Formats a duration in seconds using the largest fitting unit (seconds, minutes, hours, days, years).
	 */
	@NonNull
	public static String formatDuration(@NonNull Context context, double seconds) {
		double absolute = Math.abs(seconds);
		double value;
		String unit;
		if(absolute >= SECONDS_PER_YEAR) {
			value = seconds / SECONDS_PER_YEAR;
			unit = context.getString(R.string.time_unit_years);
		}
		else if(absolute >= SECONDS_PER_DAY) {
			value = seconds / SECONDS_PER_DAY;
			unit = context.getString(R.string.time_unit_days);
		}
		else if(absolute >= SECONDS_PER_HOUR) {
			value = seconds / SECONDS_PER_HOUR;
			unit = context.getString(R.string.time_unit_hours);
		}
		else if(absolute >= SECONDS_PER_MINUTE) {
			value = seconds / SECONDS_PER_MINUTE;
			unit = context.getString(R.string.time_unit_minutes);
		}
		else {
			value = seconds;
			unit = context.getString(R.string.time_unit_seconds);
		}
		return context.getString(R.string.time_elapsed, formatNumber(value, 1), unit);
	}
}
