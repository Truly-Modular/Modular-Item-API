package smartin.miapi.client.model.module.dynamic.processor;

import org.joml.Vector3f;
import smartin.miapi.client.model.module.dynamic.SimulationState;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;

public final class Simple<T extends SimulationState<T>> implements Interpolator<T> {
    private static final int MAX_UNUSED_FRAMES = 20;

    private final Deque<T> unusedFrames = new ArrayDeque<>();

    private T previousFrame;
    private T lastFrame;
    private T renderFrame;

    @Override
    public synchronized T getWriteableState(Supplier<T> stateCreator) {
        T frame;

        while ((frame = unusedFrames.pollLast()) != null) {
            if (!isInUse(frame)) {
                return frame;
            }
        }

        return stateCreator.get();
    }

    @Override
    public synchronized void submitPhysicsFrame(T lastPhysicsFrame, T prevLastFrame, Supplier<T> creator) {
        T oldPreviousFrame = previousFrame;
        previousFrame = prevLastFrame;
        lastFrame = lastPhysicsFrame;

        if (renderFrame == null) {
            renderFrame = creator.get();

            if (isPhysicsFrame(renderFrame)) {
                throw new IllegalStateException("The render frame must not be a physics frame");
            }
        }

        getOldPhysicsFrame(oldPreviousFrame);
    }

    @Override
    public synchronized void getOldPhysicsFrame(T unusedFrame) {
        if (unusedFrame == null || isInUse(unusedFrame)) {
            return;
        }
        for (T frame : unusedFrames) {
            if (frame == unusedFrame) {
                return;
            }
        }

        if (unusedFrames.size() < MAX_UNUSED_FRAMES) {
            unusedFrames.addLast(unusedFrame);
        }
    }

    @Override
    public synchronized T getRenderState(Vector3f currentStart, double currentTick) {
        if (lastFrame == null || renderFrame == null) {
            throw new IllegalStateException("Interpolator has not been initialized");
        }

        if (previousFrame == null) {
            lastFrame.copy(lastFrame, renderFrame);
            return renderFrame;
        }

        double duration = lastFrame.timeStamp - previousFrame.timeStamp;

        float alpha = duration > 0.0 ? (float) ((currentTick - previousFrame.timeStamp) / duration) : 1.0f;

        previousFrame.interpolate(alpha, previousFrame, lastFrame, renderFrame);

        return renderFrame;
    }

    private boolean isInUse(T frame) {
        return frame == previousFrame || frame == lastFrame || frame == renderFrame;
    }

    private boolean isPhysicsFrame(T frame) {
        return frame == previousFrame || frame == lastFrame;
    }
}