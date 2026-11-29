package smartin.miapi.client.model.module.dynamic.chain;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import smartin.miapi.client.model.module.dynamic.MatrixHelper;
import smartin.miapi.client.model.module.dynamic.SimulationState;
import smartin.miapi.client.model.module.dynamic.verlet.ChainMover;
import smartin.miapi.client.model.module.dynamic.verlet.ChainNode;
import smartin.miapi.client.model.module.dynamic.verlet.ChainSegment;
import smartin.miapi.client.model.module.dynamic.verlet.ChainSimulationState;

import java.util.List;

public class ChainState extends SimulationState<ChainState> {

    public final ChainSimulationState sim;
    public final Matrix4f lastProjection = new Matrix4f();
    public Matrix4f[] linkTransforms;

    public ChainState(List<ChainModel.ChainEntry> chain, double timeStamp, Matrix4f projection, Vec3 cameraPos, Vector3f startWorldPos, Vector3f gravity) {
        super(timeStamp, projection, cameraPos, startWorldPos);

        sim = new ChainSimulationState();

        Vector3f worldOrigin = new Vector3f(this.startWorldPos);
        Vector3f direction = getInitialDirection(gravity);

        initializeNodes(chain.size() + 1);
        initializeRoot(worldOrigin);
        initializeChain(chain, worldOrigin, direction, projection, cameraPos);
        initializeSimulationState(worldOrigin);

        linkTransforms = new Matrix4f[chain.size()];

        for (int i = 0; i < chain.size(); i++) {
            linkTransforms[i] = new Matrix4f();
        }

        ChainMover.resolveTransforms(projection, this);
    }

    private void copySimulation(ChainSimulationState source, ChainSimulationState target) {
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

    private void initializeChain(List<ChainModel.ChainEntry> chain, Vector3f worldOrigin, Vector3f direction, Matrix4f projection, Vec3 cameraPos) {
        sim.segments = new ChainSegment[chain.size()];

        Vector3f cursor = new Vector3f(worldOrigin);

        float worldLengthScale = getWorldLengthScale(projection, cameraPos);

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

    private float getWorldLengthScale(Matrix4f projection, Vec3 cameraPos) {
        Vector3f origin = MatrixHelper.translateVectorToWorldSpace(new Vector3f(), projection);

        Vector3f offset = MatrixHelper.translateVectorToWorldSpace(new Vector3f(1, 0, 0), projection);

        return offset.sub(origin).length();
    }

    private void initializeSimulationState(Vector3f worldOrigin) {
        sim.handlePos.set(worldOrigin);
        sim.prevHandlePos.set(worldOrigin);
    }

    private void copyLinkTransforms(ChainState source, ChainState target) {
        if (source.linkTransforms == null) {
            target.linkTransforms = null;
            return;
        }

        if (target.linkTransforms == null || target.linkTransforms.length != source.linkTransforms.length) {

            target.linkTransforms = new Matrix4f[source.linkTransforms.length];

            for (int i = 0; i < target.linkTransforms.length; i++) {
                target.linkTransforms[i] = new Matrix4f();
            }
        }

        for (int i = 0; i < source.linkTransforms.length; i++) {
            target.linkTransforms[i].set(source.linkTransforms[i]);
        }
    }

    @Override public void copy(ChainState source, ChainState target) {
        super.copy(source, target);

        target.lastProjection.set(source.lastProjection);

        target.copySimulation(source.sim, target.sim);

        copyLinkTransforms(source, target);
    }

    @Override public void interpolate(float delta, ChainState first, ChainState second, ChainState target) {
        if (first.sim.nodes.length != second.sim.nodes.length || first.sim.segments.length != second.sim.segments.length || first.sim.nodes.length != target.sim.nodes.length || first.sim.segments.length != target.sim.segments.length) {

            copy(first, target);
            return;
        }

        // Interpolate the common SimulationState fields.
        super.interpolate(delta, first, second, target);

        delta = Math.clamp(delta, 0.0f, 1.0f);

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

        if (first.linkTransforms == null || second.linkTransforms == null || first.linkTransforms.length != second.linkTransforms.length) {

            copyLinkTransforms(first, target);
            return;
        }

        if (target.linkTransforms == null || target.linkTransforms.length != first.linkTransforms.length) {

            target.linkTransforms = new Matrix4f[first.linkTransforms.length];

            for (int i = 0; i < target.linkTransforms.length; i++) {
                target.linkTransforms[i] = new Matrix4f();
            }
        }

        for (int i = 0; i < first.linkTransforms.length; i++) {
            target.linkTransforms[i].set(first.linkTransforms[i]).lerp(second.linkTransforms[i], delta);
        }
    }
}