package name.matco.universe.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;

public class PhysicsEngineTest {

	private static final long WAIT_TIMEOUT_MILLIS = 5000;
	private static final long POLL_INTERVAL_MILLIS = 5;

	//polls the condition until it holds or the timeout elapses, returning as soon as it is met so fast machines are not slowed
	private static boolean waitUntil(BooleanSupplier condition) throws InterruptedException {
		long deadline = System.currentTimeMillis() + WAIT_TIMEOUT_MILLIS;
		while(!condition.getAsBoolean()) {
			if(System.currentTimeMillis() >= deadline) {
				return false;
			}
			Thread.sleep(POLL_INTERVAL_MILLIS);
		}
		return true;
	}

	@Test
	public void startsNotRunning() {
		Universe universe = new Universe();
		PhysicsEngine engine = new PhysicsEngine(universe, new ReentrantLock());
		assertFalse(engine.isRunning());
		engine.shutdown();
	}

	@Test
	public void setRunningTogglesState() {
		Universe universe = new Universe();
		PhysicsEngine engine = new PhysicsEngine(universe, new ReentrantLock());
		engine.setRunning(true);
		assertTrue(engine.isRunning());
		engine.setRunning(false);
		assertFalse(engine.isRunning());
		engine.shutdown();
	}

	@Test
	public void runningEngineTicksTheUniverse() throws InterruptedException {
		Universe universe = new Universe();
		ReentrantLock lock = new ReentrantLock();
		PhysicsEngine engine = new PhysicsEngine(universe, lock);
		engine.setSpeed(10f);
		engine.setRunning(true);
		try {
			assertTrue("Expected elapsed time to advance", waitUntil(() -> universe.getElapsedTime() > 0));
		}
		finally {
			engine.shutdown();
		}
	}

	@Test
	public void overflowStopsEngineAndInvokesCallback() throws InterruptedException {
		Universe universe = new Universe();
		universe.setGravityConstant(0);
		//give the body a position that overflows on the next update
		Body body = new Body("Runaway", 1, 1, 0);
		universe.addBody(body, new Coordinate(2e30, 0), Vector.VECTOR_NULL);

		AtomicBoolean overflowCalled = new AtomicBoolean(false);
		PhysicsEngine engine = new PhysicsEngine(universe, new ReentrantLock());
		engine.addListener(new PhysicsEngine.Listener() {
			@Override
			public void onUniverseEvents(java.util.List<Universe.Event> events) {
				if(events.stream().anyMatch(event -> event instanceof Universe.Event.Overflow)) {
					overflowCalled.set(true);
				}
			}
		});
		engine.setRunning(true);
		try {
			assertTrue("Overflow callback should have fired", waitUntil(overflowCalled::get));
			assertFalse("Engine should stop after overflow", engine.isRunning());
		}
		finally {
			engine.shutdown();
		}
	}

	@Test
	public void engineHonorsSimulationLock() throws InterruptedException {
		//while the caller holds the simulation lock, the engine cannot advance the universe
		Universe universe = new Universe();
		ReentrantLock lock = new ReentrantLock();
		PhysicsEngine engine = new PhysicsEngine(universe, lock);
		engine.setSpeed(60f);

		double timeBefore;
		lock.lock();
		try {
			engine.setRunning(true);
			timeBefore = universe.getElapsedTime();
			Thread.sleep(100);
			//while lock is held, universe should not advance
			assertEquals(timeBefore, universe.getElapsedTime(), 0d);
		}
		finally {
			lock.unlock();
		}

		//once lock is released, the engine catches up
		try {
			assertTrue("Engine should resume after lock is released", waitUntil(() -> universe.getElapsedTime() > timeBefore));
		}
		finally {
			engine.shutdown();
		}
	}

	@Test
	public void shutdownStopsFurtherTicks() throws InterruptedException {
		Universe universe = new Universe();
		PhysicsEngine engine = new PhysicsEngine(universe, new ReentrantLock());
		engine.setSpeed(10f);
		engine.setRunning(true);
		Thread.sleep(50);
		engine.shutdown();
		assertFalse(engine.isRunning());
		double afterShutdown = universe.getElapsedTime();
		Thread.sleep(100);
		assertEquals(afterShutdown, universe.getElapsedTime(), 0d);
	}

	@Test
	public void setSpeedWhileRunningTakesEffect() throws InterruptedException {
		//simply ensures setSpeed while running does not throw and keeps the engine running
		Universe universe = new Universe();
		PhysicsEngine engine = new PhysicsEngine(universe, new ReentrantLock());
		engine.setRunning(true);
		try {
			engine.setSpeed(2f);
			assertTrue(engine.isRunning());
			//check that ticks are still happening
			double before = universe.getElapsedTime();
			assertTrue(waitUntil(() -> universe.getElapsedTime() > before));
		}
		finally {
			engine.shutdown();
		}
	}

	@Test
	public void engineRecoversWhenUpdateThrows() throws InterruptedException {
		//if update throws for any reason, the engine treats it like an overflow so the user is notified
		//we simulate this by using an anonymous Universe whose update raises
		Universe universe = new Universe() {
			@Override
			public java.util.List<Event> update() {
				throw new RuntimeException("boom");
			}
		};
		AtomicInteger callbackCount = new AtomicInteger();
		PhysicsEngine engine = new PhysicsEngine(universe, new ReentrantLock());
		engine.addListener(new PhysicsEngine.Listener() {
			@Override
			public void onUniverseEvents(java.util.List<Universe.Event> events) {
				if(events.stream().anyMatch(event -> event instanceof Universe.Event.Overflow)) {
					callbackCount.incrementAndGet();
				}
			}
		});
		engine.setRunning(true);
		try {
			assertTrue("Callback should fire when update throws", waitUntil(() -> callbackCount.get() > 0));
			assertFalse(engine.isRunning());
		}
		finally {
			engine.shutdown();
		}
	}
}
