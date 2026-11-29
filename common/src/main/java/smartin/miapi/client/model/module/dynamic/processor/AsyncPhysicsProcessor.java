package smartin.miapi.client.model.module.dynamic.processor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import oshi.annotation.concurrent.NotThreadSafe;
import oshi.annotation.concurrent.ThreadSafe;
import smartin.miapi.client.model.module.dynamic.DynamicModel;
import smartin.miapi.client.model.module.dynamic.SimulationState;
import smartin.miapi.client.model.module.dynamic.WorldPhysicsAccess;

import java.util.function.Supplier;

public abstract class AsyncPhysicsProcessor<S extends SimulationState<S>> implements PhysicsProcessor<S> {
    private final Object scheduledLock = new Object();
    private final Object physicsStateLock = new Object();
    private boolean physicsUpdateInFlight;

    private PhysicsFrame<S> scheduledPhysicsFrame;

    private volatile S lastPhysicsState;
    private volatile Supplier<S> stateCreator;

    protected double lastTick;
    protected final Interpolator<S> interpolator;
    protected DynamicModel<S> model;

    protected AsyncPhysicsProcessor(Interpolator<S> interpolator) {
        this.interpolator = interpolator;
    }

    @Override public void setModel(DynamicModel<S> dynamicModel) {
        this.model = dynamicModel;
    }

    private Supplier<S> createStateSupplier(double timeStamp, Matrix4f projection, Vec3 cameraPos, Vector3f startWorldPos, Vector3f gravity) {
        return () -> model.createState(timeStamp, projection, cameraPos, startWorldPos, gravity);
    }

    @NotThreadSafe public void initFrame(double timeStamp, Matrix4f projection, Vec3 cameraPos, Vector3f startWorldPos, Vector3f gravity, DynamicModel<S> model) {
        this.model = model;

        Supplier<S> creator = createStateSupplier(timeStamp, projection, cameraPos, startWorldPos, gravity);
        this.stateCreator = creator;

        S initialState = creator.get();
        S copiedState = creator.get();

        initialState.copy(initialState, copiedState);

        synchronized (physicsStateLock) {
            lastPhysicsState = initialState;

            interpolator.submitPhysicsFrame(initialState, copiedState, creator);
        }

        lastTick = timeStamp;
    }

    @NotThreadSafe abstract void queuePhysicsUpdate();

    /**
     * Called by the physics worker to collect a scheduled update.
     */
    @ThreadSafe @Nullable public PhysicsFrame<S> collectPhysicsFrame() {
        synchronized (scheduledLock) {
            if (physicsUpdateInFlight) {
                return null;
            }

            PhysicsFrame<S> result = scheduledPhysicsFrame;
            scheduledPhysicsFrame = null;

            if (result != null) {
                physicsUpdateInFlight = true;
            }

            return result;
        }
    }

    /**
     * Called by the physics worker when a physics update has completed.
     */
    @ThreadSafe public void submitPhysicsFrame(PhysicsFrame<S> nextState) {
        try {
            synchronized (physicsStateLock) {
                S completedState = nextState.writeFrame();
                S previousState = lastPhysicsState;

                if (previousState == null || nextState.timeStamp() >= previousState.timeStamp) {

                    interpolator.submitPhysicsFrame(completedState, previousState, stateCreator);

                    lastPhysicsState = completedState;
                } else {
                    interpolator.getOldPhysicsFrame(completedState);
                }
            }
        } finally {
            synchronized (scheduledLock) {
                physicsUpdateInFlight = false;
            }
        }
    }

    @Override @NotThreadSafe public S getRenderState(double timeStamp, Matrix4f projection, Vec3 cameraPos, Vector3f startWorldPos, Vector3f gravity, boolean worldCollision, @Nullable LivingEntity entity, WorldPhysicsAccess physicsAccess) {
        // Keep the creator up to date with the current render context.
        stateCreator = createStateSupplier(timeStamp, projection, cameraPos, startWorldPos, gravity);

        if (lastPhysicsState == null) {
            initFrame(timeStamp, projection, cameraPos, startWorldPos, gravity, model);
        }

        Vector3f start = new Vector3f();
        double delta = timeStamp - lastTick;

        if (delta > 0) {
            if (schedulePhysicsFrame(timeStamp, delta, start, cameraPos, gravity, entity, projection, physicsAccess, worldCollision)) {
                lastTick = timeStamp;
                queuePhysicsUpdate();
            }
        }

        return interpolator.getRenderState(start, timeStamp);
    }

    private boolean schedulePhysicsFrame(double currentTick, double delta, Vector3f start, Vec3 camPos, Vector3f down, @Nullable LivingEntity livingEntity, Matrix4f projection, WorldPhysicsAccess physicsAccess, boolean worldCollision) {
        synchronized (scheduledLock) {
            if (physicsUpdateInFlight) {
                return false;
            }
            PhysicsFrame<S> existing = scheduledPhysicsFrame;

            if (existing == null) {
                S writableState = interpolator.getWriteableState(stateCreator);
                scheduledPhysicsFrame = new PhysicsFrame<>(currentTick - delta, delta, start, camPos, new Vector3f(down), livingEntity, projection, lastPhysicsState, writableState, physicsAccess, worldCollision);
                return true;
            } else {
                // Merge the update into the existing scheduled frame.
                // Its writable state is still owned by the scheduled frame.
                scheduledPhysicsFrame = new PhysicsFrame<>(existing.beforeTimeStamp(), existing.delta() + delta, start, camPos, new Vector3f(down), livingEntity, projection, existing.lastFrame(), existing.writeFrame(), physicsAccess, worldCollision);
                return true;
            }
        }
    }

    @NotThreadSafe protected boolean isNotInitialized() {
        return lastPhysicsState == null;
    }

    /**
     * A scheduled physics update.
     * <p>
     * state is a writable copy of the last completed physics state.
     * The worker updates this state in place.
     */
    public record PhysicsFrame<S>(double beforeTimeStamp, double delta, Vector3f handPos, Vec3 cameraPos,
                                  Vector3f gravity, @Nullable LivingEntity entity, Matrix4f pose, S lastFrame,
                                  S writeFrame, WorldPhysicsAccess physicsAccess, boolean collision) {
        public double timeStamp() {
            return beforeTimeStamp + delta;
        }
    }
}
