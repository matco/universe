package name.matco.universe;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Objects;

import name.matco.universe.model.Body;
import name.matco.universe.model.Coordinate;
import name.matco.universe.model.Universe;
import name.matco.universe.model.Vector;

/**
 * Carries a {@link Universe} across configuration changes and process death.
 * Serialization lives here rather than in the model so the model stays free of any Android dependency.
 * The reference body is a simulation-level display concern rather than model state, so it is carried alongside the universe.
 * Orbit trails and explosions are not saved: they are purely visual, short-lived, and thousands of trail coordinates would blow the Binder transaction limit.
 */
public record SavedUniverse(@NonNull Universe universe, @Nullable Body referenceBody) implements Parcelable {

	@Override
	public int describeContents() {
		return 0;
	}

	@Override
	public void writeToParcel(@NonNull Parcel destination, int flags) {
		destination.writeString(universe.getName());
		destination.writeDouble(universe.getGravityConstant());
		destination.writeDouble(universe.getTimeUnit());
		destination.writeDouble(universe.getElapsedTime());
		final List<Body> bodies = universe.getBodies();
		destination.writeInt(bodies.size());
		for(final Body body : bodies) {
			destination.writeString(body.getName());
			destination.writeDouble(body.getRadius());
			destination.writeDouble(body.getMass());
			destination.writeInt(body.getColor());
			writeCoordinate(destination, body.getPosition());
			writeVector(destination, body.getVelocity());
			writeVector(destination, body.getAcceleration());
		}
		destination.writeInt(bodies.indexOf(referenceBody));
	}

	private static void writeCoordinate(@NonNull final Parcel destination, @NonNull final Coordinate coordinate) {
		destination.writeDouble(coordinate.x());
		destination.writeDouble(coordinate.y());
	}

	private static void writeVector(@NonNull final Parcel destination, @NonNull final Vector vector) {
		destination.writeDouble(vector.xComponent());
		destination.writeDouble(vector.yComponent());
	}

	@NonNull
	private static Coordinate readCoordinate(@NonNull final Parcel source) {
		return new Coordinate(source.readDouble(), source.readDouble());
	}

	@NonNull
	private static Vector readVector(@NonNull final Parcel source) {
		return new Vector(source.readDouble(), source.readDouble());
	}

	public static final Parcelable.Creator<SavedUniverse> CREATOR = new Parcelable.Creator<>() {
		@Override
		public SavedUniverse createFromParcel(Parcel source) {
			final Universe universe = new Universe();
			universe.setName(Objects.requireNonNullElse(source.readString(), ""));
			universe.setGravityConstant(source.readDouble());
			universe.setTimeUnit(source.readDouble());
			universe.setElapsedTime(source.readDouble());
			final int bodyCount = source.readInt();
			for(int index = 0; index < bodyCount; index++) {
				final Body body = new Body(Objects.requireNonNull(source.readString()), source.readDouble(), source.readDouble(), source.readInt());
				universe.addBody(body, readCoordinate(source), readVector(source));
				//acceleration is recomputed on the next update, but it is displayed while the simulation is paused
				body.setAcceleration(readVector(source));
			}
			final int referenceBodyIndex = source.readInt();
			final Body referenceBody = referenceBodyIndex >= 0 ? universe.getBodies().get(referenceBodyIndex) : null;
			return new SavedUniverse(universe, referenceBody);
		}

		@Override
		public SavedUniverse[] newArray(int size) {
			return new SavedUniverse[size];
		}
	};
}
