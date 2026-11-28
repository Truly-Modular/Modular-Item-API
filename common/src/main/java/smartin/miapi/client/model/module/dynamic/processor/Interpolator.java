package smartin.miapi.client.model.module.dynamic.processor;

import org.joml.Vector3f;
import oshi.annotation.concurrent.NotThreadSafe;
import oshi.annotation.concurrent.ThreadSafe;
import smartin.miapi.client.model.module.dynamic.SimulationState;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;

public interface Interpolator<S extends SimulationState<S>> {

    /**
     * returns a writeable state.
     * try to re-use previously discarded frames after the Interpolator has no more use for them either.
     */
    @ThreadSafe
    S getWriteableState(Supplier<S> stateCreator);

    /**
     * @param lastPhysicsFrame DO NOT MODIFY - Ownership belongs to the Physics Processor.
     * @param prevLastFrame    OWNERSHIP TRANSFER - Old frame no longer required by the Processor.
     * @param creator          A creator to create more frames for interpolation.
     */
    @ThreadSafe
    void submitPhysicsFrame(S lastPhysicsFrame, S prevLastFrame, Supplier<S> creator);

    /**
     * Receives an old frame that can be re-used.
     */
    @ThreadSafe
    void getOldPhysicsFrame(S unusedFrame);

    /**
     * Returns the state to render at the requested time.
     */
    @NotThreadSafe
    S getRenderState(Vector3f currentStart, double currentTick);

    final class UseLast<T extends SimulationState<T>> implements Interpolator<T> {
        private volatile T lastFrame;
        private volatile T renderFrame;
        private final Deque<T> unusedFrames = new ArrayDeque<>();

        @Override public synchronized T getWriteableState(Supplier<T> stateCreator) {
            T frame = unusedFrames.pollLast();

            if (frame != null) {
                if (frame == renderFrame) {
                    T toReturn = getWriteableState(stateCreator);
                    unusedFrames.addLast(frame);
                    return toReturn;
                }
                return frame;
            }

            return stateCreator.get();
        }

        @Override public synchronized void submitPhysicsFrame(T lastPhysicsFrame, T prevLastFrame, Supplier<T> creator) {
            lastFrame = lastPhysicsFrame;
            getOldPhysicsFrame(prevLastFrame);
        }

        @Override public synchronized void getOldPhysicsFrame(T unusedFrame) {
            if (unusedFrames.size() > 20) {
                return;
            }
            unusedFrames.addLast(unusedFrame);
        }

        @Override public synchronized T getRenderState(Vector3f currentStart, double currentTick) {
            renderFrame = lastFrame;

            if (renderFrame == null) {
                throw new IllegalStateException("Interpolator has not been initialized");
            }

            return renderFrame;
        }
    }
}