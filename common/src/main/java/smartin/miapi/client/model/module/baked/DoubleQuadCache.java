package smartin.miapi.client.model.module.baked;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import smartin.miapi.client.atlas.VertexConsumerProvider;
import smartin.miapi.client.renderer.TransformAbleVC;
import smartin.miapi.config.MiapiConfig;

/**
 * containts all the quads of one sprite for a Baked Model.
 * used in the optimised model logic by {@link BakedModelCache}
 */
public class DoubleQuadCache {
    public TextureAtlasSprite sprite;
    public BakedQuad[] original;
    public VertexConsumerProvider vcProvider;
    public BakedQuad[] moved;
    public int transformedHash;
    public boolean tryTransformingModel = MiapiConfig.getClientConfig().render.enableModelTransform;

    public DoubleQuadCache(BakedQuad[] forward, VertexConsumerProvider vertexConsumerProvider, TextureAtlasSprite sprite) {
        this.original = forward;
        this.vcProvider = vertexConsumerProvider;
        this.sprite = sprite;
    }

    public void render(MultiBufferSource bufferSource, PoseStack.Pose pose, float red, float green, float blue, float alpha, int packedLight, int packedOverlay) {
        Minecraft.getInstance().getProfiler().push("vc");
        VertexConsumer vc = vcProvider.getRenderSaveVC.apply(bufferSource);
        if(tryTransformingModel && vc instanceof TransformAbleVC transformAbleVC) {
            int desiredHash = transformAbleVC.getTransformAbleHash();
            if(desiredHash != transformedHash) {
                moved = transformAbleVC.transformModel(original);
                transformedHash = desiredHash;
            }
            Minecraft.getInstance().getProfiler().pop();
            Minecraft.getInstance().getProfiler().push("quads");
            for (BakedQuad bakedQuad : moved) {
                transformAbleVC.getTransformVC().putBulkData(pose, bakedQuad, red, green, blue, alpha, packedLight, packedOverlay);
            }
            Minecraft.getInstance().getProfiler().pop();
            return;
        }
        Minecraft.getInstance().getProfiler().pop();
        Minecraft.getInstance().getProfiler().push("quads");
        for (BakedQuad bakedQuad : original) {
            vc.putBulkData(pose, bakedQuad, red, green, blue, alpha, packedLight, packedOverlay);
        }
        Minecraft.getInstance().getProfiler().pop();
    }
}
