package smartin.miapi.client.model;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

@Environment(EnvType.CLIENT) public class ModelTransformer {

    /*
     * 0: X position
     * 1: Y position
     * 2: Z position
     * 3: Color
     * 4: Texture U coordinate
     * 5: Texture V coordinate
     * 6: Lighting value
     * 7: Normals
     */

    @FunctionalInterface public interface FloatTransform {
        float apply(float value);
    }

    private static final Map<BakedModel, List<BakedQuad>> inverseMap = new WeakHashMap<>();
    private static final Map<BakedModel, List<BakedQuad>> reScaledMap = new WeakHashMap<>();
    private static final Map<BakedModel, List<BakedQuad>> inversedRescaledMap = new WeakHashMap<>();

    public static void clearCaches() {
        inverseMap.clear();
        reScaledMap.clear();
        inversedRescaledMap.clear();
    }

    private static List<BakedQuad> getAllQuads(BakedModel model, RandomSource random) {
        List<BakedQuad> quads = new ArrayList<>();

        for (Direction direction : Direction.values()) {
            quads.addAll(model.getQuads(null, direction, random));
        }

        return quads;
    }

    public static List<BakedQuad> getInverse(BakedModel bakedModel, RandomSource random) {
        return inverseMap.computeIfAbsent(bakedModel, model -> getInverse(getAllQuads(model, random)));
    }

    public static BakedQuad[] getInverse(BakedQuad[] quads) {
        BakedQuad[] result = new BakedQuad[quads.length];

        for (int i = 0; i < quads.length; i++) {
            result[i] = inverse(quads[i]);
        }

        return result;
    }

    public static List<BakedQuad> getInverse(List<BakedQuad> quads) {
        List<BakedQuad> result = new ArrayList<>(quads.size());

        for (BakedQuad quad : quads) {
            result.add(inverse(quad));
        }

        return result;
    }

    private static BakedQuad inverse(BakedQuad quad) {
        return new BakedQuad(inverseVertices(quad.getVertices()), quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade());
    }

    private static int[] inverseVertices(int[] raw) {
        int[] copied = raw.clone();

        for (int j = 0; j < 8; j++) {
            copied[j] = raw[2 * 8 + j];
            copied[8 + j] = raw[8 + j];
            copied[2 * 8 + j] = raw[j];
            copied[3 * 8 + j] = raw[3 * 8 + j];
        }

        return copied;
    }

    public static List<BakedQuad> getRescale(BakedModel bakedModel, RandomSource random) {
        return reScaledMap.computeIfAbsent(bakedModel, model -> getRescale(getAllQuads(model, random)));
    }

    public static List<BakedQuad> getRescale(List<BakedQuad> quads) {
        List<BakedQuad> result = new ArrayList<>(quads.size());

        for (BakedQuad quad : quads) {
            float uStart = quad.getSprite().getU0();
            float uScale = 1f / (quad.getSprite().getU1() - uStart);

            float vStart = quad.getSprite().getV0();
            float vScale = 1f / (quad.getSprite().getV1() - vStart);

            result.add(transformUV(quad, u -> (u - uStart) * uScale, v -> (v - vStart) * vScale));
        }

        return result;
    }

    public static List<BakedQuad> getRescaleInverse(BakedModel bakedModel, RandomSource random) {
        return inversedRescaledMap.computeIfAbsent(bakedModel, model -> {
            List<BakedQuad> result = new ArrayList<>();

            for (BakedQuad quad : getAllQuads(model, random)) {
                float uStart = quad.getSprite().getU0();
                float uScale = 1f / (quad.getSprite().getU1() - uStart);

                float vStart = quad.getSprite().getV0();
                float vScale = 1f / (quad.getSprite().getV1() - vStart);

                BakedQuad rescaled = transformUV(quad, u -> (u - uStart) * uScale, v -> (v - vStart) * vScale);

                result.add(inverse(rescaled));
            }

            return result;
        });
    }

    public static BakedQuad transformUV(BakedQuad quad, FloatTransform adjustU, FloatTransform adjustV) {
        return new BakedQuad(transformUV(quad.getVertices(), adjustU, adjustV), quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade());
    }

    public static BakedQuad[] transformUV(BakedQuad[] quads, FloatTransform adjustU, FloatTransform adjustV) {
        BakedQuad[] result = new BakedQuad[quads.length];

        for (int i = 0; i < quads.length; i++) {
            result[i] = transformUV(quads[i], adjustU, adjustV);
        }

        return result;
    }

    public static List<BakedQuad> transformUV(List<BakedQuad> quads, FloatTransform adjustU, FloatTransform adjustV) {
        List<BakedQuad> result = new ArrayList<>(quads.size());

        for (BakedQuad quad : quads) {
            result.add(transformUV(quad, adjustU, adjustV));
        }

        return result;
    }

    private static int[] transformUV(int[] raw, FloatTransform adjustU, FloatTransform adjustV) {
        int[] result = raw.clone();

        for (int i = 0; i < raw.length / 8; i++) {
            int offset = i * 8;

            float u = Float.intBitsToFloat(raw[offset + 4]);
            float v = Float.intBitsToFloat(raw[offset + 5]);

            result[offset + 4] = Float.floatToRawIntBits(adjustU.apply(u));
            result[offset + 5] = Float.floatToRawIntBits(adjustV.apply(v));
        }

        return result;
    }

    public static BakedQuad[] getOffset(BakedQuad[] quads, float uOffset, float vOffset) {
        return transformUV(quads, u -> u + uOffset, v -> v + vOffset);
    }

    public static List<BakedQuad> getOffset(List<BakedQuad> quads, float uOffset, float vOffset) {
        return transformUV(quads, u -> u + uOffset, v -> v + vOffset);
    }
}