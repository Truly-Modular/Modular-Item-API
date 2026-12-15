package smartin.miapi.client.model.module.dynamic.processor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import oshi.annotation.concurrent.NotThreadSafe;
import smartin.miapi.client.model.module.dynamic.DynamicModel;
import smartin.miapi.client.model.module.dynamic.SimulationState;
import smartin.miapi.client.model.module.dynamic.WorldPhysicsAccess;

public interface PhysicsProcessor<S extends SimulationState<S>> {

    @NotThreadSafe
    S getRenderState(double timeStamp, Matrix4f projection, Vec3 cameraPos, Vector3f startWorldPos, Vector3f gravity, boolean worldCollision, @Nullable LivingEntity context,
                     WorldPhysicsAccess physicsAccess);

    void setModel(DynamicModel<S> sDynamicModel);
}