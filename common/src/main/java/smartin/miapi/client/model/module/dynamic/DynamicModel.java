package smartin.miapi.client.model.module.dynamic;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import smartin.miapi.client.MiapiClient;
import smartin.miapi.client.model.MiapiModel;
import smartin.miapi.client.model.module.dynamic.processor.PhysicsProcessor;

/**
 * Dynamic model class with util for animation and models that move their submodules.
 * Has State Control for different RenderContexts
 *
 * @param <S> the State class in question
 */
public abstract class DynamicModel<S extends SimulationState<S>> implements MiapiModel {
    private S currentState;
    public PhysicsProcessor<S> processor;
    public boolean init = false;
    public Matrix4f endState = new Matrix4f().identity();
    public WorldPhysicsAccess worldPhysicsAccess = WorldPhysicsAccess.CLIENT_WORLD;

    protected DynamicModel(PhysicsProcessor<S> processor) {
        this.processor = processor;
        processor.setModel(this);
    }


    private S getState(double timeStamp, Matrix4f projection, Vec3 cameraPos, Vector3f startWorldPos, Vector3f gravity) {
        if (currentState == null) {
            currentState = createState(timeStamp, projection, cameraPos, startWorldPos, gravity);
        }
        return currentState;
    }

    public static void guiGravity() {
        CURRENT_GRAVITY = new Vector3f(0, 1, 0);
    }

    public static void worldGravity() {
        CURRENT_GRAVITY = new Vector3f(0, -1, 0);
    }

    public static Vector3f CURRENT_GRAVITY = new Vector3f(0, -1, 0);

    @Override public void render(RenderContext context) {
        double now = MiapiClient.currentTickFull();
        Matrix4f projection = context.matrices().last().pose();
        Vector3f start = new Vector3f();
        Vec3 camPos = MatrixHelper.getCamPos();
        start = MatrixHelper.translatePositionToWorldSpace(start, camPos, projection);

        S state = getState(now, projection, camPos, start, CURRENT_GRAVITY);
        if (state == null) {
            return;
        }


        double elapsedTicks = now - state.timeStamp;
        if (elapsedTicks > 0) {
            Minecraft.getInstance().getProfiler().push("Physics");
            currentState = processor.getRenderState(now, projection, MatrixHelper.getCamPos(), start, new Vector3f(CURRENT_GRAVITY), true, context.entity(), worldPhysicsAccess);
            Minecraft.getInstance().getProfiler().pop();
        }

        Minecraft.getInstance().getProfiler().push("Rendering");

        Matrix4f end = computeEnd(state, context.matrices());
        renderDynamic(context, start, end, currentState);

        Minecraft.getInstance().getProfiler().pop();
    }

    /**
     * Creating the State for the current Context
     */
    public abstract S createState(double timeStamp, Matrix4f projection, Vec3 campos, Vector3f startWorldPos, Vector3f gravity);

    /**
     * Physics update, directly modify the last state.
     * any caching/interpolation etc. is handled by other classes
     */
    public abstract void updatePhysics(S lastState, Vec3 camPos,
                                       Vector3f startPos, Vector3f gravity, boolean worldCollision,
                                       WorldPhysicsAccess physicsAccess, double currentTick);

    /**
     * THe end position for the next module for the current state
     *
     * @return
     */
    protected abstract Matrix4f computeEnd(S state, PoseStack poseStack);

    /**
     * render the State s. do NOT modify any physics information of the state.
     * visual information might be computed and saved in the state too.
     * this information
     */
    protected abstract void renderDynamic(RenderContext context, Vector3f start, Matrix4f end, S state);

    @Override public boolean hasAnimatedModuleMatrix() {
        return true;
    }

    /*
    @Override public Matrix4f individualSubModuleMatrix(RenderContext context) {
        S state = getState(context);
        //TODO:different submodule way to attach different subModuleMatrices to different submodules.
        return computeEnd(state, context.matrices());
    }

     */
}

