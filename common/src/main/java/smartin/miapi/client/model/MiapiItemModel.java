package smartin.miapi.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import smartin.miapi.client.MiapiClient;
import smartin.miapi.client.model.collision.ModulePos;
import smartin.miapi.client.model.collision.Ray;
import smartin.miapi.client.model.collision.RayDebugHelper;
import smartin.miapi.client.model.module.baked.passes.DeferredGlintRenderPass;
import smartin.miapi.config.MiapiConfig;
import smartin.miapi.datapack.ReloadEvents;
import smartin.miapi.item.modular.VisualModularItem;
import smartin.miapi.modules.ItemModule;
import smartin.miapi.modules.ModuleInstance;
import smartin.miapi.modules.cache.ModularItemCache;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;

@Environment(EnvType.CLIENT)
public class MiapiItemModel implements MiapiModel {
    public static List<ModelSupplier> modelSuppliers = new ArrayList<>();
    public static List<ModelTransformerSupplier> modelTransformersSuppler = new ArrayList<>();
    private static final String CACHE_KEY = "miapi_model_rework";
    public final HashMap<CacheKey, CacheData> localCache = new HashMap<>();
    public static boolean isRendering = false;

    static {
        ModularItemCache.setSupplier(CACHE_KEY, MiapiItemModel::new);
    }

    @Nullable
    public static MiapiItemModel getItemModel(ItemStack stack) {
        return ModularItemCache.getRaw(stack, CACHE_KEY);
    }

    private MiapiItemModel(ItemStack stack) {
        if (!(stack.getItem() instanceof VisualModularItem || VisualModularItem.isVisualModularItem(stack))) {
            throw new RuntimeException("Can only make MiapiModel for Modular Items");
        }
    }

    public void render(PoseStack matrices, ItemStack stack, ItemDisplayContext mode, float tickDelta, MultiBufferSource vertexConsumers, int light, int overlay) {
        render(null, stack, matrices, mode, tickDelta, vertexConsumers, light, overlay);
    }

    @Override
    public void render(RenderContext context) {
        render(null, context.stack(), context.matrices(), context.transformationMode(), context.tickDelta(), context.vertexConsumers(), context.entity(), context.light(), context.overlay());
    }

    public void render(String modelType, ItemStack stack, PoseStack matrices, ItemDisplayContext mode, float tickDelta, MultiBufferSource vertexConsumers, int light, int overlay) {
        render(modelType, stack, matrices, mode, tickDelta, vertexConsumers, null, light, overlay);
    }

    public void render(
            String modelTypeRaw,
            ItemStack stack,
            PoseStack matrices,
            ItemDisplayContext mode,
            float tickDelta,
            MultiBufferSource vertexConsumers,
            @Nullable LivingEntity entity,
            int light,
            int overlay) {
        if (ReloadEvents.isInReload() || !MiapiClient.isClientLoaded) {
            ModuleInstance instance = ItemModule.getModules(stack);
            if (instance != null) {
                instance.cache().clear();
            }
            return;
        }
        isRendering = true;
        assert Minecraft.getInstance().level != null;
        Minecraft.getInstance().getProfiler().push("modular_item");
        Minecraft.getInstance().getProfiler().push("root-logic-model-transformers");
        String modelType = modelTypeRaw == null ? "item" : modelTypeRaw;
        CacheData data = localCache.computeIfAbsent(new CacheKey(modelType, mode), (k -> new CacheData(
                new ModuleModel(ItemModule.getModules(stack), stack, k.key, k.context, null),
                getTransfomers(stack, k.context, k.key))));
        matrices.pushPose();
        for (ModelTransformer transformer : data.transformers) {
            transformer.transform(matrices, tickDelta);
        }
        boolean hasFoil = stack.hasFoil();
        Minecraft.getInstance().getProfiler().pop();
        RenderContext context = new RenderContext(modelType,
                matrices,
                stack,
                mode,
                tickDelta,
                vertexConsumers,
                entity,
                hasFoil,
                light,
                overlay);
        if (!(isRayCasting && debugRayCast)) {
            data.model.render(context);
        }
        if (isRayCasting) {
            rayCastLocalSpace(data, context);
        }
        matrices.popPose();
        //matrices.last().pose().invert();
        if (hasFoil && MiapiConfig.getClientConfig().render.optimisedModel && !isBatching) {
            finishBatch(vertexConsumers);
        }
        Minecraft.getInstance().getProfiler().pop();
        isRendering = false;
    }

    public static boolean isBatching = false;

    public static void startItemBatch() {
        isBatching = true;
    }

    public static void finishBatch(MultiBufferSource multiBufferSource) {
        isRendering = true;
        Minecraft.getInstance().getProfiler().push("Modular Item Batch");
        DeferredGlintRenderPass.flush(multiBufferSource);
        Minecraft.getInstance().getProfiler().pop();
        isBatching = false;
        isRendering = false;
    }

    private static @NotNull List<ModelTransformer> getTransfomers(ItemStack stack, ItemDisplayContext mode, String modelType) {
        List<ModelTransformer> transformersList = new ArrayList<>();
        modelTransformersSuppler.forEach(modelSupplier -> {
            var transformer = modelSupplier.get(stack, modelType, mode);
            if (transformer != null) {
                transformersList.add(transformer);
            }
        });
        return transformersList;
    }

    private static final class CacheKey {

        final String key;
        final ItemDisplayContext context;
        final int hash;

        CacheKey(String key, ItemDisplayContext context) {
            this.key = key;
            this.context = context;

            int h1 = (key == null) ? 0 : key.hashCode();
            int h2 = (context == null) ? 0 : context.hashCode();
            this.hash = (h1 * 31) ^ h2;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof CacheKey other)) return false;

            return (key == other.key ||
                    (key != null && key.equals(other.key)))
                   && (context == other.context ||
                       (context != null && context.equals(other.context)));
        }
    }

    private record CacheData(ModuleModel model, List<ModelTransformer> transformers) {

    }

    public interface ModelSupplier {
        List<MiapiModel> getModels(String key, @Nullable ItemDisplayContext model, ModuleInstance module, ItemStack stack);

        default List<Pair<Matrix4f, MiapiModel>> filter(List<Pair<Matrix4f, MiapiModel>> models, ItemStack stack, ModuleInstance module, String key, ItemDisplayContext context) {
            return models;
        }
    }

    public interface ModelTransformerSupplier {
        ModelTransformer get(ItemStack itemStack, String modelType, @Nullable ItemDisplayContext itemDisplayContext);
    }

    public interface ModelTransformer {
        PoseStack transform(PoseStack matrices, float tickDelta);
    }

    public Optional<ModuleModel.ModuleRayHit> raycast(ItemStack stack, MultiBufferSource multiBufferSource, ItemDisplayContext mode, float tickDelta, Ray ray, Matrix4f modelToRaySpace) {
        return raycast(null, multiBufferSource, stack, mode, tickDelta, ray, modelToRaySpace);
    }


    public Optional<ModuleModel.ModuleRayHit> raycast(@Nullable String modelTypeRaw, MultiBufferSource multiBufferSource, ItemStack stack, ItemDisplayContext mode, float tickDelta, Ray ray, Matrix4f modelToRaySpace) {
        if (ReloadEvents.isInReload() || !MiapiClient.isClientLoaded) {return Optional.empty();}
        String modelType = modelTypeRaw == null ? "item" : modelTypeRaw;
        CacheData data = localCache.computeIfAbsent(
                new CacheKey(modelType, mode), k ->
                        new CacheData(new ModuleModel(ItemModule.getModules(stack), stack, k.key, k.context, null), getTransfomers(stack, k.context, k.key)));
        PoseStack matrices = new PoseStack();
        matrices.last().pose().set(modelToRaySpace);
        matrices.translate(-0.5F, -0.5F, -0.5F);
        //MatrixUtil.mulComponentWise(matrices.last().pose(), 2.0F);
        for (ModelTransformer transformer : data.transformers) {transformer.transform(matrices, tickDelta);}
        MiapiModel.RenderContext renderContext = new MiapiModel.RenderContext(modelType, matrices, stack, mode, tickDelta, multiBufferSource, null, false, 0, 0);
        return data.model.raycast(ray, renderContext, multiBufferSource != null, (pos) -> {});
    }

    @Nullable
    static ModuleModel.ModuleRayHit hit;
    static boolean isRayCasting = false;
    static boolean debugRayCast = false;
    @Nullable
    static Ray currentRay;
    static List<ModulePos> modulePos = new ArrayList<>();

    public static void startRayCastMode(Ray ray, PoseStack withPreTransform) {
        startRayCastMode(ray, withPreTransform, false);
    }

    public static void startRayCastMode(Ray ray, PoseStack withPreTransform, boolean debug) {
        Matrix4f worldToRaySpace = new Matrix4f(withPreTransform.last().pose()).invert();
        currentRay = ray.transform(worldToRaySpace);
        hit = null;
        isRayCasting = true;
        debugRayCast = debug;
        modulePos = new ArrayList<>();
    }

    public static Optional<ModuleModel.ModuleRayHit> collectAndEndRayCastMode() {
        ModuleModel.ModuleRayHit result = hit;
        hit = null;
        isRayCasting = false;
        currentRay = null;
        debugRayCast = false;
        return Optional.ofNullable(result);
    }

    private void rayCastLocalSpace(CacheData data, RenderContext context) {
        if (debugRayCast) {
            Ray objectSpaceRay = currentRay.transform(context.objectSpace());
            RayDebugHelper.renderDebugRay(objectSpaceRay, context.matrices(), context.vertexConsumers(), 1600.0f, 10);
        }
        Optional<ModuleModel.ModuleRayHit> currentHit = data.model.raycast(currentRay, context, debugRayCast, pos -> modulePos.add(pos));
        if (currentHit.isPresent()) {
            if (hit == null || hit.hit().distance() > currentHit.get().hit().distance()) {
                hit = currentHit.get();
            }
        }
    }

    public static List<ModulePos> getAllRenderedModulePosDuringRaycast() {
        return modulePos;
    }


}
