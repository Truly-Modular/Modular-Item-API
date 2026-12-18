package smartin.miapi.client.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.model.BakedQuad;

public interface TransformAbleVC {
    int getTransformAbleHash();
    VertexConsumer getTransformVC();
    BakedQuad[] transformModel(BakedQuad[] model);
}
