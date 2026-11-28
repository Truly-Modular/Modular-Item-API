package smartin.miapi.client.model.module.dynamic.trail;

import org.joml.Vector3f;
import smartin.miapi.client.model.module.dynamic.SimulationState;

import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;

public class TrailState extends SimulationState<TrailState> {

    @Override
    public void copy(TrailState source, TrailState target) {
        target.points.clear();

        for (TrailPoint point : source.points) {
            target.points.addLast(point.copy());
        }

        target.lastSpawnTime = source.lastSpawnTime;
    }

    @Override
    public void interpolate(float delta, TrailState first, TrailState second, TrailState target) {
        copy(first, target);
    }

    public static class TrailPoint {
        public final Vector3f worldPos;
        public final Vector3f up;
        public float age;

        public TrailPoint(Vector3f worldPos, Vector3f up) {
            this.worldPos = worldPos;
            this.up = up;
            this.age = 0f;
        }

        public TrailPoint copy() {
            TrailPoint copy = new TrailPoint(worldPos, up);
            copy.age = age;
            return copy;
        }
    }

    public final Deque<TrailPoint> points = new ConcurrentLinkedDeque<>();
    public float lastSpawnTime = 0f;
}