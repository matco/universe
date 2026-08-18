package name.matco.universe;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import name.matco.universe.model.Body;
import name.matco.universe.model.Coordinate;
import name.matco.universe.model.Universe;
import name.matco.universe.model.Vector;

/**
 * Loads universes from the JSON files bundled in the assets folder and lists the ones available to the user.
 */
public class UniverseLoader {

	private static final String UNIVERSES_ASSET_FOLDER = "universes";

	public record UniverseOption(
			String label,
			String filename,
			int bodyCount,
			double gravityConstant,
			double timeUnit
	) {
	}

	//the reference body is a display concern owned by the simulation, so it is returned alongside the universe rather than stored in the model
	public record LoadedUniverse(@NonNull Universe universe, Body referenceBody) {
	}

	@NonNull
	public static List<UniverseOption> listUniverses(@NonNull Context context) throws IOException {
		List<UniverseOption> options = new ArrayList<>();
		String[] files = context.getAssets().list(UNIVERSES_ASSET_FOLDER);
		if(files == null) {
			return options;
		}
		Arrays.sort(files);
		for(String file : files) {
			if(!file.endsWith(".json")) {
				continue;
			}
			String assetPath = UNIVERSES_ASSET_FOLDER + "/" + file;
			try {
				JSONObject root = new JSONObject(readAssetAsString(context, assetPath));
				String name = root.optString("name", file);
				JSONArray bodies = root.optJSONArray("bodies");
				int bodyCount = bodies != null ? bodies.length() : 0;
				double gravityConstant = root.optDouble("gravityConstant", 0.0);
				double timeUnit = root.optDouble("timeUnit", 1.0);
				options.add(new UniverseOption(name, file, bodyCount, gravityConstant, timeUnit));
			} catch(JSONException | IOException e) {
				Log.e(UniverseLoader.class.getName(), "Failed to parse universe file: " + assetPath, e);
			}
		}
		return options;
	}

	@NonNull
	public static LoadedUniverse loadUniverse(@NonNull Context context, @NonNull String filename) {
		try {
			Universe universe = new Universe();
			JSONObject root = new JSONObject(readAssetAsString(context, UNIVERSES_ASSET_FOLDER + "/" + filename));

			//set name (fallback to the filename so the header always has something to display)
			universe.setName(root.optString("name", filename));

			//set gravity constant
			universe.setGravityConstant(root.getDouble("gravityConstant"));

			//set time unit
			universe.setTimeUnit(root.optDouble("timeUnit", 1.0));

			//load bodies
			JSONArray array = root.getJSONArray("bodies");
			for(int i = 0; i < array.length(); i++) {
				JSONObject bodyObject = array.getJSONObject(i);

				try {
					String name = bodyObject.getString("name");
					double radius = bodyObject.getDouble("radius");
					double mass = bodyObject.getDouble("mass");
					int color = parseColor(bodyObject.getString("color"));

					JSONObject position = bodyObject.getJSONObject("position");
					Coordinate coordinate = new Coordinate(position.getDouble("x"), position.getDouble("y"));

					JSONObject velocity = bodyObject.getJSONObject("velocity");
					Vector vector = new Vector(velocity.getDouble("x"), velocity.getDouble("y"));

					Body body = new Body(name, radius, mass, color);
					universe.addBody(body, coordinate, vector);
				} catch(Exception e) {
					throw new RuntimeException(String.format(Locale.getDefault(), "Error parsing body at index %d", i), e);
				}
			}

			//resolve reference body (a display concern returned to the caller rather than stored in the model)
			Body referenceBody = null;
			if(root.has("referenceBody") && !root.isNull("referenceBody")) {
				String referenceBodyName = root.getString("referenceBody");
				referenceBody = universe.getBodies().stream()
						.filter(b -> Objects.equals(b.getName(), referenceBodyName))
						.findFirst()
						.orElseThrow(() -> new RuntimeException("Reference body not found: " + referenceBodyName));
			}

			//check for overlapping bodies (uniqueness of names is enforced by Universe.addBody)
			List<Body> bodies = universe.getBodies();
			for(int i = 0; i < bodies.size(); i++) {
				Body body1 = bodies.get(i);
				for(int j = i + 1; j < bodies.size(); j++) {
					Body body2 = bodies.get(j);
					double distance = body1.getDistanceTo(body2);
					double minDistance = body1.getRadius() + body2.getRadius();
					if(distance < minDistance) {
						throw new RuntimeException(String.format(Locale.getDefault(), "Bodies %s and %s are overlapping: distance=%.1f, min distance=%.1f", body1.getName(), body2.getName(), distance, minDistance));
					}
				}
			}

			return new LoadedUniverse(universe, referenceBody);
		} catch(Exception e) {
			if(e instanceof RuntimeException) {
				throw (RuntimeException) e;
			}
			throw new RuntimeException("Failed to load universe", e);
		}
	}

	@NonNull
	private static String readAssetAsString(@NonNull Context context, @NonNull String filename) throws IOException {
		try(InputStream inputStream = context.getAssets().open(filename)) {
			byte[] bytes = inputStream.readAllBytes();
			//skip UTF-8 BOM (EF BB BF) if present
			int offset = 0;
			if(bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
				offset = 3;
			}
			return new String(bytes, offset, bytes.length - offset, StandardCharsets.UTF_8);
		}
	}

	//parses a hex color into an Android ARGB int, accepting #RGB, #RRGGBB and #AARRGGBB (alpha defaults to opaque)
	private static int parseColor(String colorString) {
		if(!colorString.startsWith("#")) {
			throw new IllegalArgumentException("Invalid color format: " + colorString);
		}
		String hex = colorString.substring(1);
		//expand the #RGB shorthand to #RRGGBB
		if(hex.length() == 3) {
			hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
		}
		if(hex.length() != 6 && hex.length() != 8) {
			throw new IllegalArgumentException("Invalid color format: " + colorString);
		}
		try {
			long color = Long.parseLong(hex, 16);
			//add an opaque alpha channel when none is provided
			if(hex.length() == 6) {
				color |= 0xFF000000L;
			}
			return (int) color;
		}
		catch(NumberFormatException e) {
			throw new IllegalArgumentException("Invalid color format: " + colorString, e);
		}
	}
}
