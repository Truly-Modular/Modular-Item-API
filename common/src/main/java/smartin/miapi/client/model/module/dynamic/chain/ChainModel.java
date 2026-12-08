package smartin.miapi.client.model.module.dynamic.chain;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import smartin.miapi.Miapi;
import smartin.miapi.client.model.MiapiModel;
import smartin.miapi.client.model.module.dynamic.DynamicModel;
import smartin.miapi.client.model.module.dynamic.WorldPhysicsAccess;
import smartin.miapi.client.model.module.dynamic.processor.FixedTimeStampPhysicsProcessor;
import smartin.miapi.client.model.module.dynamic.processor.Simple;
import smartin.miapi.client.model.module.dynamic.verlet.ChainMover;
import smartin.miapi.client.model.module.dynamic.verlet.ChainSimulationState;
import smartin.miapi.client.model.module.dynamic.verlet.VerletIntegrator;
import smartin.miapi.item.modular.Transform;

import java.util.List;

public class ChainModel extends DynamicModel<ChainState> {

    private final List<ChainEntry> chain;
    private final float radius;

    public final Transform transform;
    public final boolean debug;

    public float rigidness;
    public int iterations;
    public float fakeDampness;

    public ChainModel(List<ChainEntry> chain, float radius, float rigidness, int iterations, Transform transform, boolean debug, float fakeDampness) {
        //super(new SyncronusPhysicsProcessor<>());
        super(new FixedTimeStampPhysicsProcessor<>(30, new Simple<ChainState>()));

        this.chain = chain;
        this.radius = radius;
        this.rigidness = rigidness;
        this.iterations = iterations;
        this.transform = transform;
        this.debug = debug;
        this.fakeDampness = Math.clamp(fakeDampness, 0.0f, 0.9f);
    }

    @Override public ChainState createState(double timeStamp, Matrix4f projection, Vec3 campos, Vector3f startWorldPos, Vector3f gravity) {
        return new ChainState(chain, timeStamp, projection, campos, startWorldPos, gravity);
    }

    @Override public void updatePhysics(ChainState lastState, Vec3 camPos, Vector3f startPos, Vector3f gravity, boolean worldCollision, WorldPhysicsAccess physicsAccess, double currentTick) {
        double deltaTime = currentTick - lastState.timeStamp;

        if (deltaTime <= 1.0e-10) {
            return;
        }

        Vector3f currentPos = new Vector3f(startPos);
        ChainSimulationState sim = lastState.sim;

        // Apply fake damping to the chain when its root moves.
        if (fakeDampness > 0.0f) {
            Vector3f delta = new Vector3f(currentPos).sub(sim.handlePos);

            Vector3f teleport = new Vector3f(delta).mul(fakeDampness);

            ChainMover.teleportChain(sim, teleport);
        }

        Vector3f fullLastPos = new Vector3f(sim.handlePos);

        // Calculate additional solver iterations for root movement.
        int minIterations = 0;

        if (sim.segments.length > 0) {
            float restLength = sim.segments[0].restLength;

            if (restLength > 1.0e-8f) {
                minIterations = (int) (currentPos.distance(fullLastPos) / restLength);
            }
        }

        VerletIntegrator.runVerlet(physicsAccess, List.of(new VerletIntegrator.ChainUpdater() {
            @Override public void apply(ChainSimulationState simulation, float deltaPercent) {
                simulation.prevHandlePos.set(simulation.handlePos);

                fullLastPos.lerp(currentPos, deltaPercent, simulation.handlePos);
            }
        }), minIterations * 2, worldCollision, deltaTime / 5, 0.98f, rigidness, sim, gravity, iterations, false, camPos, null);

        ChainMover.resolveTransforms(lastState.projection, lastState);
    }

    public static void drawLine(PoseStack poseStack, MultiBufferSource buffer, Vector3f start, Vector3f end, float r, float g, float b, float a) {
        VertexConsumer vc = buffer.getBuffer(RenderType.lines());
        Matrix4f matrix = poseStack.last().pose();

        vc.addVertex(matrix, start.x, start.y, start.z).setColor(r, g, b, a).setNormal(0, 1, 0);

        vc.addVertex(matrix, end.x, end.y, end.z).setColor(r, g, b, a).setNormal(0, 1, 0);
    }

    @Override protected Matrix4f computeEnd(ChainState state, PoseStack poseStack) {
        var nodes = state.sim.nodes;

        if (nodes.length < 2) {
            return new Matrix4f();
        }

        int last = nodes.length - 1;

        Vector3f start = smartin.miapi.client.model.module.dynamic.MatrixHelper.translateVectorToLocalSpace(poseStack, nodes[last - 1].pos, state.cameraPos);

        Vector3f end = smartin.miapi.client.model.module.dynamic.MatrixHelper.translateVectorToLocalSpace(poseStack, nodes[last].pos, state.cameraPos);

        Vector3f forward = new Vector3f(end).sub(start);

        if (forward.lengthSquared() < 1.0e-8f) {
            return new Matrix4f().translation(end);
        }

        forward.normalize();

        Vector3f up = new Vector3f(0, 1, 0);

        if (Math.abs(forward.dot(up)) > 0.99f) {
            up.set(1, 0, 0);
        }

        Vector3f right = new Vector3f(up).cross(forward).normalize();

        up.set(forward).cross(right).normalize();

        return new Matrix4f(right.x, right.y, right.z, 0, up.x, up.y, up.z, 0, forward.x, forward.y, forward.z, 0, end.x, end.y, end.z, 1);
    }

    @Override public void render(RenderContext context) {
        PoseStack matrices = context.matrices();

        matrices.pushPose();

        try {
            matrices.mulPose(transform.toMatrix());
            super.render(context);
        } finally {
            matrices.popPose();
        }
    }

    @Override protected void renderDynamic(RenderContext context, Vector3f start, Matrix4f end, ChainState state) {
        renderChainDynForward(context, state);
    }

    private void renderChainDynForward(RenderContext context, ChainState state) {
        PoseStack matrix = context.matrices();
        ChainMover.resolveTransforms(matrix.last().pose(),state);
        if (state.linkTransforms == null) {
            return;
        }

        for (int i = 0; i < chain.size(); i++) {
            if (i >= state.linkTransforms.length) {
                break;
            }

            matrix.pushPose();

            try {
                matrix.mulPose(state.linkTransforms[i]);

                if (debug) {
                    drawLine(matrix, context.vertexConsumers(), new Vector3f(0, 0, 0), new Vector3f(0, 0, 1), 1, 1, 1, 1);

                    drawLine(matrix, context.vertexConsumers(), new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), 1, 0, 0, 1);

                    drawLine(matrix, context.vertexConsumers(), new Vector3f(0, 0, 0), new Vector3f(0, 1, 0), 0, 0, 1, 1);
                }

                matrix.scale(10, 10, 10);

                for (MiapiModel model : chain.get(i).modelData) {
                    model.render(context);
                }

            } catch (RuntimeException e) {
                Miapi.LOGGER.warn("Caught chain render error", e);
            } finally {
                matrix.popPose();
            }
        }
    }

    public static class ChainEntry {

        public final float length;
        public final boolean collide;
        public final float gravity;
        public final boolean locked;
        public final List<MiapiModel> modelData;

        public ChainEntry(float length, boolean collide, boolean locked, float gravity, List<MiapiModel> data) {
            this.length = length;
            this.collide = collide;
            this.locked = locked;
            this.gravity = gravity;
            this.modelData = data;
        }
    }
}
