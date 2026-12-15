package smartin.miapi.client.model.module.dynamic.trail;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.redpxnda.nucleus.util.Color;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import smartin.miapi.client.atlas.VertexConsumerProvider;
import smartin.miapi.client.model.module.dynamic.DynamicModel;
import smartin.miapi.client.model.module.dynamic.MatrixHelper;
import smartin.miapi.client.model.module.dynamic.WorldPhysicsAccess;
import smartin.miapi.client.model.module.dynamic.chain.ChainModel;
import smartin.miapi.client.model.module.dynamic.processor.SyncronusPhysicsProcessor;
import smartin.miapi.config.MiapiConfig;
import smartin.miapi.item.modular.Transform;
import smartin.miapi.modules.ModuleInstance;
import smartin.miapi.modules.properties.render.colorproviders.ColorProvider;

import java.util.Iterator;
import java.util.List;

public class TrailModel extends DynamicModel<TrailState> {

    private final int maxPoints;
    private final float pointLifetime;
    private final float sampleInterval;
    private final float thickness;

    private final Color color;
    private final Transform transform;
    private final TextureAtlasSprite texture;

    public final ColorProvider colorProvider;
    public final ModuleInstance moduleInstance;

    private final boolean debug;
    private final List<ItemDisplayContext> whiteList;

    private final VertexConsumerProvider provider = new VertexConsumerProvider();

    private final boolean enabled = MiapiConfig.getClientConfig().render.enableTrailRendering;

    public TrailModel(int maxPoints, float pointLifetime, float sampleInterval, float thickness, Color color, boolean debug, ResourceLocation texture, Transform transform, ColorProvider colorProvider, ModuleInstance moduleInstance, List<ItemDisplayContext> whiteList) {
        super(new SyncronusPhysicsProcessor<>());

        this.maxPoints = maxPoints;
        this.pointLifetime = pointLifetime;
        this.sampleInterval = sampleInterval;
        this.thickness = thickness;

        this.color = color;
        this.transform = transform;
        this.texture = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture);

        this.colorProvider = colorProvider;
        this.moduleInstance = moduleInstance;

        this.debug = debug;
        this.whiteList = whiteList;
    }

    @Override public TrailState createState(double timeStamp, Matrix4f projection, Vec3 campos, Vector3f startWorldPos, Vector3f gravity) {
        return new TrailState(timeStamp, projection, campos, startWorldPos);
    }

    @Override public void updatePhysics(TrailState lastState, Vec3 camPos, Vector3f startPos, Vector3f gravity, boolean worldCollision, WorldPhysicsAccess physicsAccess, double currentTick) {
        // Calculate elapsed simulation time.
        float delta = (float) Math.max(0.0, currentTick - lastState.timeStamp);

        lastState.timeStamp = currentTick;
        lastState.cameraPos = camPos;
        lastState.startWorldPos.set(startPos);

        // Age existing points and remove expired ones.
        Iterator<TrailState.TrailPoint> iterator = lastState.points.iterator();

        while (iterator.hasNext()) {
            TrailState.TrailPoint point = iterator.next();

            point.age += delta;

            if (point.age >= pointLifetime) {
                iterator.remove();
            }
        }

        // Do not sample until the sampling interval has elapsed.
        if (currentTick - lastState.lastSpawnTime < sampleInterval) {
            return;
        }

        lastState.lastSpawnTime = (float) currentTick;

        // Reconstruct the complete model transformation.
        // This is equivalent to:
        // poseStack.mulPose(transform.toMatrix())
        Matrix4f modelMatrix = new Matrix4f(lastState.projection).mul(transform.toMatrix());

        // Calculate both edges of the trail in world space.
        Vector3f worldPos = MatrixHelper.translatePositionToWorldSpace(new Vector3f(0, -thickness, 0), camPos, modelMatrix);

        Vector3f worldPos2 = MatrixHelper.translatePositionToWorldSpace(new Vector3f(0, thickness, 0), camPos, modelMatrix);

        lastState.points.addLast(new TrailState.TrailPoint(worldPos, worldPos2));

        // Enforce maximum trail length.
        while (lastState.points.size() > maxPoints) {
            lastState.points.removeFirst();
        }
    }

    @Override protected Matrix4f computeEnd(TrailState state, PoseStack poseStack) {
        return new Matrix4f().identity();
    }

    @Override protected void renderDynamic(RenderContext context, Vector3f start, Matrix4f end, TrailState state) {
        if (!enabled || !whiteList.contains(context.transformationMode()) || state.points.size() < 2) {
            return;
        }

        PoseStack poseStack = context.matrices();

        poseStack.pushPose();

        try {
            poseStack.mulPose(transform.toMatrix());

            Vec3 camPos = state.cameraPos;

            colorProvider.getConsumer(texture, context.stack(), moduleInstance, context.transformationMode(), provider);

            VertexConsumer vc = provider.getRenderSaveVC.apply(context.vertexConsumers());

            // Current trail position.
            TrailState.TrailPoint prev = new TrailState.TrailPoint(MatrixHelper.translatePositionToWorldSpace(poseStack, new Vector3f(0, -thickness, 0), camPos), MatrixHelper.translatePositionToWorldSpace(poseStack, new Vector3f(0, thickness, 0), camPos));

            // Iterate from newest to oldest.
            Iterator<TrailState.TrailPoint> iterator = state.points.descendingIterator();

            while (iterator.hasNext()) {
                TrailState.TrailPoint point = iterator.next();

                float alpha = getAlpha(point.age);
                float alpha2 = getAlpha(prev.age);

                Vector3f a = MatrixHelper.translatePositionToLocalSpace(poseStack, prev.worldPos, camPos);

                Vector3f b = MatrixHelper.translatePositionToLocalSpace(poseStack, prev.up, camPos);

                Vector3f c = MatrixHelper.translatePositionToLocalSpace(poseStack, point.up, camPos);

                Vector3f d = MatrixHelper.translatePositionToLocalSpace(poseStack, point.worldPos, camPos);

                if (debug) {
                    ChainModel.drawLine(poseStack, context.vertexConsumers(), a, b, 1f, 0f, 0f, 1f);

                    ChainModel.drawLine(poseStack, context.vertexConsumers(), b, c, 0f, 1f, 0f, 1f);

                    ChainModel.drawLine(poseStack, context.vertexConsumers(), c, d, 0f, 0f, 1f, 1f);

                    ChainModel.drawLine(poseStack, context.vertexConsumers(), d, a, 1f, 1f, 1f, 1f);
                }

                // First triangle.
                submitVertex(vc, poseStack, a, alpha2, context, 0, 0);
                submitVertex(vc, poseStack, b, alpha2, context, 1, 0);
                submitVertex(vc, poseStack, c, alpha, context, 1, 1);

                submitVertex(vc, poseStack, d, alpha, context, 0, 1);

                // Second triangle.
                submitVertex(vc, poseStack, c, alpha, context, 1, 1);
                submitVertex(vc, poseStack, b, alpha2, context, 1, 0);
                submitVertex(vc, poseStack, a, alpha2, context, 0, 0);

                submitVertex(vc, poseStack, d, alpha, context, 0, 1);

                prev = point;
            }
        } finally {
            poseStack.popPose();
        }
    }

    private float getAlpha(float age) {
        if (pointLifetime <= 0f) {
            return 0f;
        }

        return Math.max(0f, Math.min(1f, 1f - age / pointLifetime));
    }

    private void submitVertex(VertexConsumer vc, PoseStack poseStack, Vector3f pos, float alpha, RenderContext context, float u, float v) {
        float uu = u == 0 ? texture.getU0() : texture.getU1();
        float vv = v == 0 ? texture.getV0() : texture.getV1();

        Vector3f actualPos = poseStack.last().pose().transformPosition(pos, new Vector3f());

        vc.addVertex(actualPos.x, actualPos.y, actualPos.z, color.withAlpha(alpha * color.alphaAsFloat()).abgr(), uu, vv, context.overlay(), context.light(), 0, 0, -1);
    }
}
