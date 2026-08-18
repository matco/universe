# Universe

Educational 2D orbital mechanics simulator for Android that visualizes gravitational interactions between celestial bodies.

## Features

- Real-time gravitational physics simulation
- Multiple celestial bodies with configurable properties
- Reference body frame for relative motion observation
- Interactive touch controls
- Spectate and edit modes
- Collision detection and explosions with audio and haptic feedback
- Customizable gravity constant
- Automatic overflow protection to prevent numerical instability
- Universe picker to switch between available simulation scenarios
- Universe discovery: every `.json` file bundled in the app's `assets/universes/` folder is listed in the picker

## Controls

- Drag anywhere on empty space to pan
- Pinch to zoom
- Twist with two fingers to rotate the view around the midpoint of the fingers
- Tap a body to select it, tap empty space to clear the selection
- Double-tap a body to make it the reference body and double-tap empty space to clear

## Edit mode

Body-modifying gestures are gated behind an explicit edit mode to prevent accidental changes to a running simulation.

Toggle edit mode from the pencil button in the control panel. While active:

- The pencil icon is highlighted to indicate the mode is on
- The simulation is paused automatically
- Long-press a body and drag to reposition it
- Drag the tip of a body's velocity arrow to change its velocity (requires kinematics display in preferences)

Edit mode is turned off automatically when a new universe is loaded or the current one is reset.

## Architecture

The orbits are calculated incrementally, one step at a time, and cannot be evaluated for an arbitrary point in time. The simulation therefore drives the interface rather than being derived from it.

The simulation is split into two decoupled threads:
- `PhysicsEngine`: physics loop running at a fixed 60 Hz, independent of frame rate, advancing the simulation by a constant `timeUnit` each tick
- `DrawingThread`: rendering loop that draws each frame as fast as the surface allows

Because every tick advances the simulation by the same fixed `timeUnit`, a scenario follows the same trajectory regardless of the speed multiplier or rendering performance: changing the speed or the frame rate only affects how fast that trajectory is played back, not the path itself.

Physics updates cannot be driven by the rendering frame rate for two reasons:

1. Variable timestep causes instability. Gravitational integration assumes a fixed `timeUnit` per step. If the timestep varied with FPS, fast devices would simulate faster than slow ones, and any drop in frame rate would introduce non-repeatable behavior.
2. Speed control requires independent tick rate. Simulation speed is adjusted by changing how many physics ticks happen per second (`speed × PHYSICS_HERTZ`), not by scaling the timestep. Tying updates to FPS would couple these two concerns and make it impossible to change simulation speed without affecting accuracy.

## Requirements

- Android SDK 35+
- Java 25
- Gradle

## Building

```bash
./gradlew build
```

## Running

Install the APK on an Android device or emulator:

```bash
./gradlew installDebug
```

## Testing

The model and physics layer is covered by plain JUnit unit tests running on the JVM. Run them with:

```bash
./gradlew test
```

## Universe files

Simulation scenarios are stored as JSON files in `app/src/main/assets/universes/`. The app lists all `.json` files in that folder at startup and reads the `name` field from each to populate the universe picker. To add a new scenario, drop a JSON file in that directory and rebuild the app - no code change needed.

The `invalid_universe.json` file is a special scenario used to test error handling; selecting it is expected to show an error message.
