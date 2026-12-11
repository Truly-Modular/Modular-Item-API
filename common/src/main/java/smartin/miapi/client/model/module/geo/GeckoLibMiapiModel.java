package smartin.miapi.client.model.module.geo;
/*
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.joml.Matrix4f;
import smartin.miapi.client.model.MiapiModel;
import smartin.miapi.client.model.ModelHolder;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;

import java.util.Optional;

@Environment(EnvType.CLIENT)
public class GeckoLibMiapiModel implements MiapiModel {
    public GeoModel geoModel;
    public String attachedBone = "bone";
    public boolean attachSubmodelToBone = false;
    public GeoRenderer renderer;
    ModelHolder modelHolder;

    public GeckoLibMiapiModel() {
    }

    @Override
    public void render(RenderContext context) {
        renderer.defaultRender(
                context.matrices(),
                null,
                context.vertexConsumers(),
                null,
                null,
                0,
                context.tickDelta(),
                context.light());
    }

    public Matrix4f individualSubModuleMatrix(RenderContext context) {
        if (attachSubmodelToBone) {
            Optional<GeoBone> bone = geoModel.getBone(attachedBone);
            return bone.get().getLocalSpaceMatrix();
        }
        return new Matrix4f();
    }
}

 */
