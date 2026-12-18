package smartin.miapi.client.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import smartin.miapi.client.model.ModelTransformer;

@Environment(EnvType.CLIENT)
public class RescaledVertexConsumer implements VertexConsumer, TransformAbleVC {
    public VertexConsumer delegate;
    float uStart;
    float uScale;
    float vStart;
    float vScale;
    int hash;

    public RescaledVertexConsumer(VertexConsumer delegate, TextureAtlasSprite sprite) {
        this.delegate = delegate;
        setSprite(sprite);
    }

    public void setSprite(TextureAtlasSprite sprite) {
        uStart = sprite.getU0();
        uScale = 1 / (sprite.getU1() - sprite.getU0());
        vStart = sprite.getV0();
        vScale = 1 / (sprite.getV1() - sprite.getV0());
        hash = calculateHash();
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int packedOverlay, int packedLight, float normalX, float normalY, float normalZ) {
        u = ((u - uStart) * uScale);
        v = ((v - vStart) * vScale);
        //Minecraft.getInstance().getProfiler().push("Actual Vertex");
        this.addVertex(x, y, z);
        this.setColor(color);
        this.setUv(u, v);
        this.setOverlay(packedOverlay);
        this.setLight(packedLight);
        this.setNormal(normalX, normalY, normalZ);
        //Minecraft.getInstance().getProfiler().pop();
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        return delegate.addVertex(x, y, z);
    }


    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        return delegate.setColor(red, green, blue, alpha);
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        return delegate.setUv(u, v);
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return delegate.setUv1(u, v);
    }

    @Override
    public VertexConsumer setOverlay(int v) {
        return delegate.setOverlay(v);
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        return delegate.setUv2(u, v);
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        return delegate.setNormal(x, y, z);
    }

    @Override
    public VertexConsumer setLight(int light) {
        return delegate.setLight(light);
    }

    @Override public int getTransformAbleHash() {
        return hash;
    }

    private int calculateHash() {
        int h = 0;

        h = addWord(h, Float.floatToIntBits(uScale));
        h = addWord(h, Float.floatToIntBits(vScale));
        h = addWord(h, Float.floatToIntBits(uStart));
        h = addWord(h, Float.floatToIntBits(vStart));

        return finish(h, 16);
    }

    private static int addWord(int h, int k) {
        k *= 0xcc9e2d51;
        k = Integer.rotateLeft(k, 15);
        k *= 0x1b873593;

        h ^= k;
        h = Integer.rotateLeft(h, 13);
        return h * 5 + 0xe6546b64;
    }

    private static int finish(int h, int length) {
        h ^= length;

        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;

        return h;
    }

    @Override public VertexConsumer getTransformVC() {
        return delegate;
    }

    @Override public BakedQuad[] transformModel(BakedQuad[] model) {
        return ModelTransformer.transformUV(model, (u) -> ((u - uStart) * uScale), (v) -> ((v - vStart) * vScale));
    }
}
