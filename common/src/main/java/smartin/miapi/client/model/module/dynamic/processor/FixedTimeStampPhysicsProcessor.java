package smartin.miapi.client.model.module.dynamic.processor;

import smartin.miapi.Miapi;
import smartin.miapi.client.model.module.dynamic.SimulationState;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class FixedTimeStampPhysicsProcessor<S extends SimulationState<S>> extends AsyncPhysicsProcessor<S> {
    private static final long IDLE_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10);
    private final long periodNanos;
    private volatile long lastUsedTimeNanos;
    private final AtomicReference<ScheduledExecutorService> executor = new AtomicReference<>();

    public FixedTimeStampPhysicsProcessor(long timesPerSecond,Interpolator<S> interpolator) {
        super(interpolator);

        if (timesPerSecond <= 0) {
            throw new IllegalArgumentException("timesPerSecond must be positive");
        }

        periodNanos = Math.max(1, TimeUnit.SECONDS.toNanos(1) / timesPerSecond);
    }

    private void processPhysics() {
        if (isNotInitialized()) {
            return;
        }

        PhysicsFrame<S> frame = collectPhysicsFrame();

        if (frame == null) {
            if (System.nanoTime() - lastUsedTimeNanos > IDLE_TIMEOUT_NANOS) {
                ScheduledExecutorService old = executor.getAndSet(null);

                if (old != null) {
                    old.shutdown();
                }
            }

            return;
        }

        lastUsedTimeNanos = System.nanoTime();

        frame.writeFrame().copy(frame.lastFrame(), frame.writeFrame());
        frame.writeFrame().cameraPos = frame.cameraPos();
        frame.writeFrame().projection.set(frame.pose());
        model.updatePhysics(frame.writeFrame(), frame.cameraPos(), frame.handPos(), frame.gravity(), frame.collision(), frame.physicsAccess(), frame.timeStamp());
        S completedState = frame.writeFrame();
        completedState.timeStamp = frame.timeStamp();
        Miapi.LOGGER.info("physics update with delta " + frame.delta());
        submitPhysicsFrame(new PhysicsFrame<>(frame.beforeTimeStamp(), frame.delta(), frame.handPos(), frame.cameraPos(), frame.gravity(), frame.entity(), frame.pose(), frame.lastFrame(), completedState, frame.physicsAccess(), frame.collision()));
    }

    @Override void queuePhysicsUpdate() {
        executor.getAndUpdate(old -> {
            if (old != null) {
                return old;
            }
            lastUsedTimeNanos = System.nanoTime();
            ScheduledExecutorService service = Executors.newSingleThreadScheduledExecutor();
            service.scheduleAtFixedRate(this::processPhysics, periodNanos, periodNanos, TimeUnit.NANOSECONDS);

            return service;
        });
    }
}