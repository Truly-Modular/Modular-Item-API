package smartin.miapi.client.model.module.dynamic;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import smartin.miapi.client.model.MiapiModel;

/**
 * designed for a DoubleBuffer System, so render and physics states are seperated with clear current ownership and modification rules.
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

    /**
     * copies all information to target.
     * No Objects should be shared
     */
    public void copy(S source, S target) {
        target.timeStamp = source.timeStamp;
        target.projection.set(source.projection);
        target.cameraPos = source.cameraPos;
        target.startWorldPos.set(source.startWorldPos);
    }

    /**
     * interpolates between first and second
     * 0 represents first, 1 represent target.
     * values may range from - to + infinity
     * only physic-relevant data needs to be interpolated,
     * things exclusivly created/read by the {@link DynamicModel#renderDynamic(MiapiModel.RenderContext, Vector3f, Matrix4f, SimulationState)}
     * dont have to be interpolated
     */
    public void interpolate(float delta, S first, S second, S target) {

        target.timeStamp = first.timeStamp
                           + (second.timeStamp - first.timeStamp) * delta;

        first.projection.lerp(second.projection, delta, target.projection);

        target.cameraPos = new Vec3(
                first.cameraPos.x + (second.cameraPos.x - first.cameraPos.x) * delta,
                first.cameraPos.y + (second.cameraPos.y - first.cameraPos.y) * delta,
                first.cameraPos.z + (second.cameraPos.z - first.cameraPos.z) * delta
        );

        target.startWorldPos.set(first.startWorldPos)
                .lerp(second.startWorldPos, delta);
    }
}