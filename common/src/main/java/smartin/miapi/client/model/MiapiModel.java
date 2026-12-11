package smartin.miapi.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import smartin.miapi.client.model.collision.Ray;
import smartin.miapi.client.model.collision.RayHit;

import java.util.Objects;
import java.util.Optional;

/**
 * default model to implement Module level Models.
 * Should be registered at {@link MiapiItemModel#modelSuppliers}
 */
@Environment(EnvType.CLIENT)
public interface MiapiModel {

    void render(RenderContext context);

    /**
     * return true if {@link MiapiModel#collectiveSubModuleMatrix(RenderContext)} is animated,
     * if false it will be called once an saved, if true will be called per render
     */
    default boolean hasAnimatedModuleMatrix() {
        return false;
    }

    /**
     * moves all submodules.
     * for dynamic per render animation set {@link MiapiModel#hasAnimatedModuleMatrix()} to true
     */
    default Matrix4f collectiveSubModuleMatrix(RenderContext context) {
        return new Matrix4f();
    }

    /**
     * return true if {@link MiapiModel#individualSubModuleMatrix(String, RenderContext)} should be called.
     * otherwise the call is skipped.
     */
    default boolean hasIndividualSubmoduleMatrix() {
        return false;
    }

    /**
     * use with care! called per frame per submodule
     * @param slotId is null when module is root module
     */
    default Matrix4f individualSubModuleMatrix(@Nullable String slotId, RenderContext context) {
        return new Matrix4f();
    }

    record RenderContext(@Nullable String modelType,
                         PoseStack matrices,
                         Matrix4f objectSpace,
                         ItemStack stack,
                         ItemDisplayContext transformationMode,
                         float tickDelta,
                         MultiBufferSource vertexConsumers,
                         @Nullable LivingEntity entity,
                         boolean glint,
                         int light,
                         int overlay) {

        public RenderContext(@Nullable String modelType,
                             PoseStack matrices,
                             ItemStack stack,
                             ItemDisplayContext transformationMode,
                             float tickDelta,
                             MultiBufferSource vertexConsumers,
                             @Nullable LivingEntity entity,
                             int light,
                             int overlay) {
            this(modelType, matrices, matrices.last().pose(), stack, transformationMode, tickDelta, vertexConsumers, entity, stack.hasFoil(), light, overlay);
        }

        public RenderContext(@Nullable String modelType,
                             PoseStack matrices,
                             ItemStack stack,
                             ItemDisplayContext transformationMode,
                             float tickDelta,
                             MultiBufferSource vertexConsumers,
                             @Nullable LivingEntity entity,
                             boolean glint,
                             int light,
                             int overlay) {
            this(modelType, matrices, matrices.last().pose(), stack, transformationMode, tickDelta, vertexConsumers, entity, glint, light, overlay);
        }

        @Nullable
        public LivingEntity entity() {
            return entity;
        }

        public LivingEntity getEntitySave() {
            return entity == null ? Minecraft.getInstance().player : entity;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof RenderContext other)) return false;

            return Objects.equals(modelType, other.modelType)
                   && stack == other.stack
                   && transformationMode == other.transformationMode
                   && entity == other.entity;
        }

        @Override
        public int hashCode() {
            return 7 * Objects.hashCode(modelType)
                   + 31 * System.identityHashCode(stack)
                   + 17 * transformationMode.hashCode()
                   + 13 * System.identityHashCode(entity);
        }
    }

    default Optional<RayHit> raycast(Ray ray, RenderContext context, boolean debug) {
        return Optional.empty();
    }

}
