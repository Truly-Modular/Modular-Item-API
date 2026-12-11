
package smartin.miapi.client.model.collision;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class RayDebugHelper {

    private static final float EPSILON = 1.0E-6F;

    private static final float ARROW_SIZE = 0.08F;
    private static final float TARGET_ARROW_SIZE = 0.25F;

    private static final float MIN_TARGET_ARROW_LENGTH = 8.0F;
    private static final float MAX_TARGET_ARROW_LENGTH = 1000.0F;
    // Half the square's side length, in model-local units.
    private static final float MIDPOINT_SQUARE_HALF_SIZE = 96.0F;

    private static final float DEFAULT_LINE_WIDTH = 2.0F;

    private RayDebugHelper() {
    }

    /**
     * Renders a debug ray in model-local coordinates.
     *
     * The current PoseStack transformation is applied once
     * when the vertices are submitted.
     */
    public static void renderDebugRay(
            Ray ray,
            PoseStack matrices,
            MultiBufferSource buffers,
            float length
    ) {
        renderDebugRay(
                ray,
                matrices,
                buffers,
                length,
                DEFAULT_LINE_WIDTH
        );
    }

    /**
     * @param ray             Ray in model-local coordinates.
     * @param matrices        Current model PoseStack.
     * @param buffers         Vertex buffer source.
     * @param length          Ray length in local units.
     * @param lineWidthPixels Screen-space line width in pixels.
     */
    public static void renderDebugRay(
            Ray ray,
            PoseStack matrices,
            MultiBufferSource buffers,
            float length,
            float lineWidthPixels
    ) {
        if (ray == null
            || matrices == null
            || buffers == null
            || !Float.isFinite(length)
            || !Float.isFinite(lineWidthPixels)
            || length <= 0.0F
            || lineWidthPixels <= 0.0F) {
            return;
        }

        // The ray is already in model-local space.
        Vector3f start = new Vector3f(ray.origin());
        Vector3f end = new Vector3f(ray.at(length));

        float rayLength = new Vector3f(end)
                .sub(start)
                .length();

        if (rayLength < EPSILON) {
            return;
        }

        // RenderType.lines() uses Minecraft's screen-space line shader.
        // This width is read when the buffered RenderType is flushed.
        RenderSystem.lineWidth(lineWidthPixels);

        PoseStack.Pose pose = matrices.last();

        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        // Large yellow square, perpendicular to the ray, at its midpoint.
        drawRayMidpointSquare(
                lines,
                pose,
                start,
                end,
                MIDPOINT_SQUARE_HALF_SIZE
        );

        // Red: original ray.
        drawArrow(
                lines, pose, start, end,
                255, 0, 0,
                ARROW_SIZE
        );

        float targetArrowLength = Math.min(
                Math.max(
                        rayLength * 0.25F,
                        MIN_TARGET_ARROW_LENGTH
                ),
                MAX_TARGET_ARROW_LENGTH
        );

        // Blue: from above, pointing down.
        Vector3f topStart = new Vector3f(end)
                .add(0.0F, targetArrowLength, 0.0F);

        drawArrow(
                lines, pose, topStart, end,
                0, 100, 255,
                TARGET_ARROW_SIZE
        );

        // Green: from the right, pointing left.
        Vector3f rightStart = new Vector3f(end)
                .add(targetArrowLength, 0.0F, 0.0F);

        drawArrow(
                lines, pose, rightStart, end,
                0, 255, 0,
                TARGET_ARROW_SIZE
        );
    }

    private static void drawRayMidpointSquare(
            VertexConsumer lines,
            PoseStack.Pose pose,
            Vector3f start,
            Vector3f end,
            float halfSize
    ) {
        Vector3f direction = new Vector3f(end).sub(start);

        if (direction.lengthSquared() < EPSILON * EPSILON) {
            return;
        }

        direction.normalize();

        // Calculate two perpendicular axes.
        // These define the square's plane.
        Vector3f reference = Math.abs(direction.y) < 0.9F
                ? new Vector3f(0.0F, 1.0F, 0.0F)
                : new Vector3f(1.0F, 0.0F, 0.0F);

        Vector3f right = new Vector3f(direction)
                .cross(reference)
                .normalize();

        Vector3f up = new Vector3f(right)
                .cross(direction)
                .normalize();

        // Center of the ray.
        Vector3f center = new Vector3f(start)
                .add(end)
                .mul(0.5F);

        Vector3f rightOffset = new Vector3f(right).mul(halfSize);
        Vector3f upOffset = new Vector3f(up).mul(halfSize);

        // Four corners.
        Vector3f p0 = new Vector3f(center)
                .sub(rightOffset)
                .sub(upOffset);

        Vector3f p1 = new Vector3f(center)
                .add(rightOffset)
                .sub(upOffset);

        Vector3f p2 = new Vector3f(center)
                .add(rightOffset)
                .add(upOffset);

        Vector3f p3 = new Vector3f(center)
                .sub(rightOffset)
                .add(upOffset);

        // Bright yellow outline.
        int r = 255;
        int g = 255;
        int b = 0;

        // Square outline.
        drawDebugLine(lines, pose, p0, p1, r, g, b);
        drawDebugLine(lines, pose, p1, p2, r, g, b);
        drawDebugLine(lines, pose, p2, p3, r, g, b);
        drawDebugLine(lines, pose, p3, p0, r, g, b);

        // Diagonal cross.
        drawDebugLine(lines, pose, p0, p2, r, g, b);
        drawDebugLine(lines, pose, p1, p3, r, g, b);
    }

    private static void drawArrow(
            VertexConsumer lines,
            PoseStack.Pose pose,
            Vector3f start,
            Vector3f end,
            int red,
            int green,
            int blue,
            float headSize
    ) {
        Vector3f direction = new Vector3f(end)
                .sub(start);

        float arrowLength = direction.length();

        if (arrowLength < EPSILON) {
            return;
        }

        direction.div(arrowLength);

        // Arrow shaft.
        drawDebugLine(
                lines, pose, start, end,
                red, green, blue
        );

        float headLength = arrowLength * headSize;

        // Calculate arrowhead perpendicular.
        Vector3f side = new Vector3f(direction)
                .cross(0.0F, 1.0F, 0.0F);

        if (side.lengthSquared() < EPSILON) {
            side.set(direction)
                    .cross(1.0F, 0.0F, 0.0F);
        }

        side.normalize().mul(headLength * 0.5F);

        Vector3f base = new Vector3f(end)
                .fma(-headLength, direction);

        drawDebugLine(
                lines, pose, end,
                new Vector3f(base).add(side),
                red, green, blue
        );

        drawDebugLine(
                lines, pose, end,
                new Vector3f(base).sub(side),
                red, green, blue
        );
    }

    private static void drawDebugLine(
            VertexConsumer lines,
            PoseStack.Pose pose,
            Vector3f start,
            Vector3f end,
            int red,
            int green,
            int blue
    ) {
        Vector3f direction = new Vector3f(end)
                .sub(start);

        if (direction.lengthSquared() < EPSILON * EPSILON) {
            return;
        }

        /*
         * Transform the direction using the same matrix as the positions.
         *
         * Do NOT use the normal matrix here.
         * The shader needs a direction vector, not a surface normal.
         */
        pose.pose().transformDirection(direction);

        if (direction.lengthSquared() < EPSILON * EPSILON) {
            return;
        }

        direction.normalize();

        /*
         * Positions are supplied in local space.
         * addVertex applies pose.pose() exactly once.
         *
         * Direction is already transformed, so setNormal()
         * must receive it directly, without another transformation.
         */

        addLineVertex(
                lines, pose, start, direction,
                red, green, blue
        );

        addLineVertex(
                lines, pose, end, direction,
                red, green, blue
        );
    }

    private static void addLineVertex(
            VertexConsumer lines,
            PoseStack.Pose pose,
            Vector3f position,
            Vector3f direction,
            int red,
            int green,
            int blue
    ) {
        lines.addVertex(
                        pose.pose(),
                        position.x,
                        position.y,
                        position.z
                )
                .setColor(red, green, blue, 255)
                .setNormal(
                        direction.x,
                        direction.y,
                        direction.z
                );
    }
}
