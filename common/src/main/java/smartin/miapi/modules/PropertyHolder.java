package smartin.miapi.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import smartin.miapi.Miapi;
import smartin.miapi.item.modular.PropertyResolver;
import smartin.miapi.item.modular.StatResolver;
import smartin.miapi.modules.properties.util.MergeType;
import smartin.miapi.modules.properties.util.ModuleProperty;
import smartin.miapi.registries.RegistryInventory;

import java.util.*;
import java.util.stream.Collectors;

public class PropertyHolder {
    public static final Codec<ModuleProperty<?>> PROPERTY_CODEC =
            Miapi.ID_CODEC.flatXmap(
                    r -> {
                        ModuleProperty<?> property = RegistryInventory.MODULE_PROPERTY_MIAPI_REGISTRY.get(r);

                        if (property == null) {
                            return DataResult.error(() -> "Could not find property for key: " + r);
                        }

                        return DataResult.success(property);
                    },
                    property -> {
                        var key = RegistryInventory.MODULE_PROPERTY_MIAPI_REGISTRY.findKey(property);

                        if (key == null) {
                            return DataResult.error(() -> "Could not find registry key for property: " + property);
                        }

                        return DataResult.success(key);
                    }
            );

    public static final Codec<Map<ModuleProperty<?>, Object>> PROPERTY_MAP_CODEC =
            Codec.dispatchedMap(
                    PROPERTY_CODEC,
                    property -> StatResolver.Codecs.JSONELEMENT_CODEC.flatXmap(
                            json -> {
                                if (json == null) {
                                    return DataResult.error(() -> "JSON element to decode is null");
                                }

                                try {
                                    return DataResult.success(property.decodeAndLoad(json));
                                } catch (RuntimeException e) {
                                    return DataResult.error(() -> "Failed to decode and load JSON for property: " + property + ": " + e.getMessage());
                                }
                            },
                            obj -> {
                                if (obj == null) {
                                    return DataResult.error(() -> "Object to encode is null");
                                }

                                try {
                                    return DataResult.success(property.encodeCast(obj));
                                } catch (RuntimeException e) {
                                    return DataResult.error(() -> "Failed to encode object for property: " + property + ": " + e.getMessage());
                                }
                            }
                    )
            );


    public static final MapCodec<PropertyHolder> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            PROPERTY_MAP_CODEC.optionalFieldOf("replace", new HashMap<>()).forGetter(PropertyHolder::getReplace),
            PROPERTY_MAP_CODEC.optionalFieldOf("merge", new HashMap<>()).forGetter(PropertyHolder::getMerge),
            Codec.list(PROPERTY_CODEC).optionalFieldOf("remove", new ArrayList<>()).forGetter(PropertyHolder::getRemove)
    ).apply(instance, PropertyHolder::new));

    public static final Codec<PropertyHolder> CODEC = MAP_CODEC.codec();

    private Map<ModuleProperty<?>, Object> replace;
    private Map<ModuleProperty<?>, Object> merge;
    private List<ModuleProperty<?>> remove;

    public PropertyHolder() {
        this(new HashMap<>(), new HashMap<>(), new ArrayList<>());
    }

    public PropertyHolder(Map<ModuleProperty<?>, Object> replace, Map<ModuleProperty<?>, Object> merge, List<ModuleProperty<?>> remove) {
        this.replace = replace;
        this.merge = merge;
        this.remove = remove;
    }

    public void load(ResourceLocation id, boolean isClient) {
        replace = load(replace, id, isClient);
        merge = load(merge, id, isClient);
    }

    private static Map<ModuleProperty<?>, Object> load(Map<ModuleProperty<?>, Object> replace, ResourceLocation id, boolean isClient) {
        return replace.entrySet().stream()
                .filter(entry -> {
                    try {

                        return entry.getKey().load(id, removeJsonNulls(entry.getKey().encodeCast(entry.getValue())), isClient);
                    } catch (Exception ignored) {
                        Miapi.LOGGER.warn(
                                "could not load Property " +
                                entry.getKey().getClass() + " " +
                                RegistryInventory.MODULE_PROPERTY_MIAPI_REGISTRY.findKey(entry.getKey()),
                                ignored
                        );
                        Miapi.LOGGER.warn("json " + entry.getValue());
                        return false;
                    }
                }).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public Map<ModuleProperty<?>, Object> getReplace() {
        return replace;
    }

    public Map<ModuleProperty<?>, Object> getMerge() {
        return merge;
    }

    public List<ModuleProperty<?>> getRemove() {
        return remove;
    }

    public Map<ModuleProperty<?>, Object> applyHolder(Map<ModuleProperty<?>, Object> oldMap, Optional<Component> component) {
        Map<ModuleProperty<?>, Object> newMap = new HashMap<>(oldMap);
        remove.forEach(newMap::remove);
        PropertyResolver.setSource(merge, component).forEach((key, value) -> {
            if (newMap.containsKey(key)) {
                newMap.put(key, ItemModule.merge(key, newMap.get(key), value, MergeType.SMART));
            } else {
                newMap.put(key, value);
            }
        });
        newMap.putAll(PropertyResolver.setSource(replace, component));
        return newMap;
    }

    public void applyMutable(Map<ModuleProperty<?>, Object> mutableMap, Optional<Component> component) {
        remove.forEach(mutableMap::remove);
        PropertyResolver.setSource(merge, component).forEach((key, value) -> {
            if (mutableMap.containsKey(key)) {
                mutableMap.put(key, ItemModule.merge(key, mutableMap.get(key), value, MergeType.SMART));
            } else {
                mutableMap.put(key, value);
            }
        });
        mutableMap.putAll(PropertyResolver.setSource(replace, component));
    }

    private static JsonElement removeJsonNulls(JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            element.getAsJsonObject().entrySet().forEach(entry -> {
                if (!entry.getValue().isJsonNull()) {
                    result.add(entry.getKey(), removeJsonNulls(entry.getValue()));
                }
            });
            return result;
        }

        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            element.getAsJsonArray().forEach(value -> {
                if (!value.isJsonNull()) {
                    result.add(removeJsonNulls(value));
                }
            });
            return result;
        }

        return element.deepCopy();
    }
}
