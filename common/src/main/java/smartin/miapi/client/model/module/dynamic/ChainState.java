package smartin.miapi.client.model.module.dynamic;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import smartin.miapi.client.model.MiapiModel;
import smartin.miapi.client.model.module.dynamic.verlet.ChainMover;
import smartin.miapi.client.model.module.dynamic.verlet.ChainNode;
import smartin.miapi.client.model.module.dynamic.verlet.ChainSegment;
import smartin.miapi.client.model.module.dynamic.verlet.ChainSimulationState;

import java.util.List;

public class ChainState extends SimulationState<ChainState> {

    public final ChainSimulationState sim;
    public final Matrix4f lastProjection = new Matrix4f();
    public Matrix4f[] linkTransforms;

    public ChainState(List<ChainModel.ChainEntry> chain, MiapiModel.RenderContext context, Vec3 cameraPos, Vector3f gravity) {
        sim = new ChainSimulationState();
        this.cameraPose = cameraPos;

        Vector3f worldOrigin = getWorldOrigin(context, cameraPos);
        Vector3f direction = getInitialDirection(gravity);

        initializeNodes(chain.size() + 1);
        initializeRoot(worldOrigin);
        initializeChain(chain, worldOrigin, direction, context, cameraPos);
        initializeSimulationState(worldOrigin);
        linkTransforms = new Matrix4f[chain.size()];
        for (int i = 0; i < chain.size(); i++) {
            linkTransforms[i] = new Matrix4f();
        }
        ChainMover.resolveTransforms(context.matrices().last().pose(), this);
    }

    private void copySimulation(
            ChainSimulationState source,
            ChainSimulationState target
    ) {
        target.handlePos.set(source.handlePos);
        target.prevHandlePos.set(source.prevHandlePos);

        target.prevDt = source.prevDt;

        target.prevRootDelta.set(source.prevRootDelta);
        target.rootDelta.set(source.rootDelta);
        target.rootAcceleration.set(source.rootAcceleration);

        for (int i = 0; i < source.nodes.length; i++) {
            ChainNode original = source.nodes[i];
            ChainNode copy = target.nodes[i];

            copy.pos.set(original.pos);
            copy.prevPos.set(original.prevPos);
            copy.force.set(original.force);

            copy.locked = original.locked;
            copy.collide = original.collide;
            copy.entityCollide = original.entityCollide;
            copy.gravity = original.gravity;

            copy.resistance = original.resistance;
            copy.hadCollision = original.hadCollision;
            copy.inverseMass = original.inverseMass;
        }

        for (int i = 0; i < source.segments.length; i++) {
            ChainSegment original = source.segments[i];
            ChainSegment copy = target.segments[i];

            copy.restLength = original.restLength;
            copy.radius = original.radius;
            copy.collide = original.collide;
            copy.desiredLength = original.desiredLength;
            copy.rot.set(original.rot);
        }
    }

    private Vector3f getWorldOrigin(MiapiModel.RenderContext context, Vec3 cameraPos) {
        return MatrixHelper.translateVectorToWorldSpace(context.matrices(), new Vector3f(), cameraPos);
    }

    private Vector3f getInitialDirection(Vector3f gravity) {
        Vector3f direction = new Vector3f(gravity);

        if (direction.lengthSquared() < 1.0e-6f) {
            direction.set(0, -1, 0);
        } else {
            direction.normalize();
        }

        return direction;
    }

    private void initializeNodes(int count) {
        sim.nodes = new ChainNode[count];

        for (int i = 0; i < count; i++) {
            sim.nodes[i] = new ChainNode();
        }
    }

    private void initializeRoot(Vector3f worldOrigin) {
        ChainNode root = sim.nodes[0];

        root.locked = true;
        root.pos.set(worldOrigin);
        root.prevPos.set(worldOrigin);
    }

    private void initializeChain(List<ChainModel.ChainEntry> chain, Vector3f worldOrigin, Vector3f direction, MiapiModel.RenderContext context, Vec3 cameraPos) {
        sim.segments = new ChainSegment[chain.size()];

        Vector3f cursor = new Vector3f(worldOrigin);

        float worldLengthScale = getWorldLengthScale(context, cameraPos);

        for (int i = 0; i < chain.size(); i++) {
            ChainModel.ChainEntry entry = chain.get(i);

            ChainNode node = sim.nodes[i + 1];

            float worldLength = entry.length * worldLengthScale;

            node.locked = entry.locked;
            node.collide = entry.collide;
            node.gravity = entry.gravity;

            cursor.fma(worldLength, direction);

            node.pos.set(cursor);
            node.prevPos.set(cursor);

            ChainSegment segment = new ChainSegment(i, i + 1, worldLength);

            segment.collide = entry.collide;
            segment.desiredLength = entry.length;

            sim.segments[i] = segment;
        }
    }

    private float getWorldLengthScale(MiapiModel.RenderContext context, Vec3 cameraPos) {
        Vector3f origin = MatrixHelper.translateVectorToWorldSpace(context.matrices(), new Vector3f(), cameraPos);

        Vector3f offset = MatrixHelper.translateVectorToWorldSpace(context.matrices(), new Vector3f(1, 0, 0), cameraPos);

        return offset.sub(origin).length();
    }

    private void initializeSimulationState(Vector3f worldOrigin) {
        sim.handlePos.set(worldOrigin);
        sim.prevHandlePos.set(worldOrigin);
    }

    @Override
    public void copy(ChainState source, ChainState target) {
        target.lastTime = source.lastTime;
        target.pose = source.pose;
        target.cameraPose = source.cameraPose;

        target.lastProjection.set(source.lastProjection);

        target.copySimulation(source.sim, target.sim);

        if (source.linkTransforms != null) {
            if (target.linkTransforms == null ||
                target.linkTransforms.length != source.linkTransforms.length) {
                target.linkTransforms = new Matrix4f[source.linkTransforms.length];

                for (int i = 0; i < target.linkTransforms.length; i++) {
                    target.linkTransforms[i] = new Matrix4f();
                }
            }

            for (int i = 0; i < source.linkTransforms.length; i++) {
                target.linkTransforms[i].set(source.linkTransforms[i]);
            }
        }
    }

    @Override
    public void interpolate(float delta, ChainState first, ChainState second, ChainState target) {
        delta = Math.clamp(delta, 0.0f, 1.0f);

        target.lastTime = first.lastTime;
        target.pose = first.pose;
        target.cameraPose = first.cameraPose;

        if (first.sim.nodes.length != second.sim.nodes.length ||
            first.sim.segments.length != second.sim.segments.length ||
            first.sim.nodes.length != target.sim.nodes.length ||
            first.sim.segments.length != target.sim.segments.length) {
            copy(first, target);
            return;
        }

        target.sim.handlePos.set(first.sim.handlePos).lerp(second.sim.handlePos, delta);
        target.sim.prevHandlePos.set(first.sim.prevHandlePos).lerp(second.sim.prevHandlePos, delta);

        for (int i = 0; i < first.sim.nodes.length; i++) {
            ChainNode a = first.sim.nodes[i];
            ChainNode b = second.sim.nodes[i];
            ChainNode out = target.sim.nodes[i];

            out.pos.set(a.pos).lerp(b.pos, delta);
            out.prevPos.set(a.prevPos).lerp(b.prevPos, delta);

            // Discrete properties come from the first state.
            out.locked = a.locked;
            out.collide = a.collide;
            out.gravity = a.gravity;
            out.entityCollide = a.entityCollide;
        }

        target.lastProjection.set(first.lastProjection).lerp(second.lastProjection, delta);

        if (first.linkTransforms != null &&
            second.linkTransforms != null &&
            target.linkTransforms != null &&
            first.linkTransforms.length == second.linkTransforms.length &&
            target.linkTransforms.length == first.linkTransforms.length) {

            for (int i = 0; i < first.linkTransforms.length; i++) {
                target.linkTransforms[i].set(first.linkTransforms[i])
                        .lerp(second.linkTransforms[i], delta);
            }
        }
    }
}
