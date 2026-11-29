package smartin.miapi.client.model.module.dynamic.processor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import smartin.miapi.client.model.module.dynamic.DynamicModel;
import smartin.miapi.client.model.module.dynamic.SimulationState;
import smartin.miapi.client.model.module.dynamic.WorldPhysicsAccess;

public class SyncronusPhysicsProcessor<S extends SimulationState<S>> implements PhysicsProcessor<S> {
    S state;
    double lastTick;
    DynamicModel<S> model;

    @Override public S getRenderState(double timeStamp, Matrix4f projection, Vec3 cameraPos, Vector3f startWorldPos, Vector3f gravity, boolean worldCollision, @Nullable LivingEntity context, WorldPhysicsAccess physicsAccess) {
        if (state == null) {
            state = model.createState(timeStamp, projection, cameraPos, startWorldPos, gravity);
            lastTick = timeStamp;
        }
        model.updatePhysics(state, cameraPos, startWorldPos, gravity, false, WorldPhysicsAccess.CLIENT_WORLD, timeStamp);
        return state;
    }

    @Override public void setModel(DynamicModel<S> dynamicModel) {
        this.model = dynamicModel;
    }
}
