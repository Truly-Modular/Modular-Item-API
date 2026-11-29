package smartin.miapi.client.model.module.dynamic;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * designed for a DoubleBuffer System.
 */
public abstract class SimulationState<S extends SimulationState<S>> {
    public double timeStamp;
    public Matrix4f projection;
    public Vec3 cameraPos;
    public Vector3f startWorldPos;

    protected SimulationState(double timeStamp, Matrix4f projection, Vec3 cameraPos, Vector3f startWorldPos) {
        this.timeStamp = timeStamp;
        this.projection = new Matrix4f(projection);
        this.cameraPos = cameraPos;
        this.startWorldPos = new Vector3f(startWorldPos);
    }

    public void copy(S source, S target) {
        target.timeStamp = source.timeStamp;
        target.projection.set(source.projection);
        target.cameraPos = source.cameraPos;
        target.startWorldPos.set(source.startWorldPos);
    }

    public void interpolate(float delta, S first, S second, S target) {
        float alpha = Math.clamp(delta, 0.0f, 1.0f);

        target.timeStamp = first.timeStamp
                           + (second.timeStamp - first.timeStamp) * alpha;

        first.projection.lerp(second.projection, alpha, target.projection);

        target.cameraPos = new Vec3(
                first.cameraPos.x + (second.cameraPos.x - first.cameraPos.x) * alpha,
                first.cameraPos.y + (second.cameraPos.y - first.cameraPos.y) * alpha,
                first.cameraPos.z + (second.cameraPos.z - first.cameraPos.z) * alpha
        );

        target.startWorldPos.set(first.startWorldPos)
                .lerp(second.startWorldPos, alpha);
    }
}