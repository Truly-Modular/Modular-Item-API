
package smartin.miapi.client.model.module.dynamic.trail;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import smartin.miapi.client.model.module.dynamic.SimulationState;

import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;

public class TrailState extends SimulationState<TrailState> {

    public final Deque<TrailPoint> points = new ConcurrentLinkedDeque<>();
    public float lastSpawnTime = 0f;

    public TrailState(
            double timeStamp,
            Matrix4f projection,
            Vec3 cameraPos,
            Vector3f startWorldPos
    ) {
        super(timeStamp, projection, cameraPos, startWorldPos);
    }

    @Override
    public void copy(TrailState source, TrailState target) {
        super.copy(source, target);

        target.points.clear();

        for (TrailPoint point : source.points) {
            target.points.addLast(point.copy());
        }

        target.lastSpawnTime = source.lastSpawnTime;
    }

    @Override
    public void interpolate(
            float delta,
            TrailState first,
            TrailState second,
            TrailState target
    ) {
        super.interpolate(delta, first, second, target);

        // Trail points are discrete simulation data.
        // Use the first state as the interpolation base.
        target.points.clear();

        for (TrailPoint point : first.points) {
            target.points.addLast(point.copy());
        }

        target.lastSpawnTime =
                first.lastSpawnTime
                + (second.lastSpawnTime - first.lastSpawnTime)
                  * Math.clamp(delta, 0.0f, 1.0f);
    }

    public static class TrailPoint {
        public final Vector3f worldPos;
        public final Vector3f up;
        public float age;

        public TrailPoint(Vector3f worldPos, Vector3f up) {
            this.worldPos = new Vector3f(worldPos);
            this.up = new Vector3f(up);
            this.age = 0f;
        }

        public TrailPoint copy() {
            TrailPoint copy = new TrailPoint(worldPos, up);
            copy.age = age;
            return copy;
        }

        public void interpolate(float delta, TrailPoint first, TrailPoint second) {
            float alpha = Math.clamp(delta, 0.0f, 1.0f);

            worldPos.set(first.worldPos).lerp(second.worldPos, alpha);
            up.set(first.up).lerp(second.up, alpha);
            age = first.age + (second.age - first.age) * alpha;
        }
    }
}
