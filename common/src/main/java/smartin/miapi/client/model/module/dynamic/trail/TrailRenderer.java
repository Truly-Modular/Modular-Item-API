package smartin.miapi.client.model.module.dynamic.trail;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import smartin.miapi.client.model.MiapiModel;

public interface TrailRenderer {

    void renderTrail(MiapiModel.RenderContext context,
                     Vector3f start,
                     Matrix4f end,
                     TrailState state);
}
