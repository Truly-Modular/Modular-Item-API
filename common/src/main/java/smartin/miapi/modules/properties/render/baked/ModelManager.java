package smartin.miapi.modules.properties.render.baked;

import com.google.common.cache.CacheLoader;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.resources.ResourceLocation;
import smartin.miapi.Miapi;
import smartin.miapi.client.model.DynamicBakery;
import smartin.miapi.client.model.ModelLoadAccessor;
import smartin.miapi.item.modular.Transform;
import smartin.miapi.material.MaterialProperty;
import smartin.miapi.mixin.client.ModelLoaderInterfaceAccessor;

import java.io.FileNotFoundException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Utility class to load and manage models easier
 */
public class ModelManager {
    public static final Map<String, UnbakedModelHolder> modelCache = new HashMap<>();
    public static Function<Material, TextureAtlasSprite> textureGetter;

    /**
     * load and unsure a model is loaded even using [material.texture] links.
     * scans all known material variants as well
     * @param filePath
     */
    public static void loadModelsByPath(String filePath) throws FileNotFoundException {
        String materialKey = "[material.texture]";
        Map<String, BlockModel> models = new HashMap<>();
        if (filePath.contains(materialKey)) {
            try {
                String path = filePath.replace(materialKey, "default");
                BlockModel model = loadModelFromFilePath(path);
                models.put("default", model);
            } catch (FileNotFoundException | CacheLoader.InvalidCacheLoadException fileNotFoundException) {
                throw new FileNotFoundException(fileNotFoundException.getMessage());
            }
            MaterialProperty.getTextureKeys().forEach((path) -> {
                try {
                    String fullPath = filePath.replace(materialKey, path);
                    BlockModel model = loadModelFromFilePath(fullPath);
                    if (model != null) {
                        models.put(path, model);
                    }
                } catch (FileNotFoundException | CacheLoader.InvalidCacheLoadException ignored) {
                }
            });
        } else {
            try {
                BlockModel model = loadModelFromFilePath(filePath);
                models.put("default", model);
            } catch (FileNotFoundException | CacheLoader.InvalidCacheLoadException fileNotFoundException) {
                throw new FileNotFoundException(fileNotFoundException.getMessage());
            }
        }
    }

    protected static BlockModel loadModelFromFilePath(String filePath2) throws FileNotFoundException {
        if (modelCache.containsKey(filePath2)) {
            return modelCache.get(filePath2).model();
        }
        if (!filePath2.endsWith(".json")) {
            filePath2 += ".json";
        }
        if (filePath2.contains("item/") && !filePath2.contains("models/")) {
            filePath2 = filePath2.replace("item/", "models/item/");
        }
        ModelBakery loader = ModelLoadAccessor.getLoader();
        filePath2 = filePath2.replace(".json", "");
        filePath2 = filePath2.replace("models/", "");
        ResourceLocation modelId = ResourceLocation.parse(filePath2);
        BlockModel model = ((ModelLoaderInterfaceAccessor) loader).miapiLoadModelFromPath(modelId);
        if (!filePath2.endsWith(".json")) {
            filePath2 += ".json";
        }
        if (filePath2.contains("item/") && !filePath2.contains("models/")) {
            filePath2 = filePath2.replace("item/", "models/item/");
        }
        UnbakedModelHolder holder = new UnbakedModelHolder(model, ModelMetadata.fromPath(ModelBakery.MODEL_LISTER.idToFile(modelId)));
        String finalFilePath = filePath2;
        holder.modelMetadata().modelSources().forEach(path->{
            try {
                loadModelFromFilePath(path);
            } catch (FileNotFoundException e) {
                Miapi.LOGGER.warn("could not load additional modelsources for model " + finalFilePath + " from path "+path);
            }
        });
        modelCache.put(filePath2, holder);
        modelCache.put(modelId.toString(), holder);
        model.getOverrides().forEach(modelOverride -> {
            try {
                loadModelFromFilePath(modelOverride.getModel().toString());
            } catch (FileNotFoundException e) {
                throw new RuntimeException(e);
            }
        });
        loadTextureDependencies(model);
        return model;
    }

    protected static void loadTextureDependencies(BlockModel model) {
        DynamicBakery.bakeModel(model, (identifier) -> textureGetter.apply(identifier), 0, Transform.IDENTITY);
    }
}
