package smartin.miapi.item.modular;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Tuple;
import org.jetbrains.annotations.ApiStatus;
import smartin.miapi.Miapi;
import smartin.miapi.modules.ItemModule;
import smartin.miapi.modules.ModuleInstance;
import smartin.miapi.modules.ModuleInstanceLocalCache;
import smartin.miapi.modules.conditions.ConditionManager;
import smartin.miapi.modules.properties.util.MergeType;
import smartin.miapi.modules.properties.util.ModuleProperty;
import smartin.miapi.modules.properties.util.SourceSetter;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * This class manages Properties for Items
 */
public class PropertyResolver {
    public static List<Tuple<ResourceLocation, PropertyProvider>> registry = Collections.synchronizedList(new ArrayList<>());

    /**
     * Resolves {@link ModuleProperty} maps for an {@link ModuleInstance}
     *
     * @param root the {@link ModuleInstance} to resolve for
     */
    @ApiStatus.Internal public static void resolve(ModuleInstance root) {

        //Map<String, Long> timings = new LinkedHashMap<>();
        //long resolveStart = System.nanoTime();
        //timings.put("cache-reset", System.nanoTime() - resolveStart);

        List<ModuleInstance> flatUnsorted = root.cache().allSubUnsortedModules();
        for (ModuleInstance instance : flatUnsorted) {
            ModuleInstanceLocalCache cache = instance.cache();
            cache.properties = new ConcurrentHashMap<>();
            cache.initialized.clear();
        }

        for (Tuple<ResourceLocation, PropertyProvider> pair : registry) {
            PropertyProvider provider = pair.getB();
            List<ModuleInstance> flat = root.getFlatList();
            //String id = pair.getA().toString();

            //long start = System.nanoTime();
            for (ModuleInstance instance : flat) {
                ModuleInstanceLocalCache cache = instance.cache();

                Map<ModuleProperty<?>, Object> current = cache.getPropertiesRaw(true);
                if (provider instanceof ConcurrentPropertyProvider concurrent) {
                    concurrent.resolve(current, instance);
                    cache.getContext().setContext(ConditionManager.MODULE_PROPERTIES, cache.properties);
                    cache.tags = null;
                    continue;
                }

                Map<ModuleProperty<?>, Object> next = provider.resolve(instance, current);

                if (next != null) {
                    cache.properties = new ConcurrentHashMap<>(next);
                    cache.getContext().setContext(ConditionManager.MODULE_PROPERTIES, cache.properties);
                    cache.tags = null;
                }
            }
            //timings.put("provider/" + id, System.nanoTime() - start);
        }

        /*
        timings.put("synergy condition", SynergyManager.synergyConditionNanos);
        SynergyManager.synergyConditionNanos = 0;

        timings.put("synergy apply", SynergyManager.synergyHolderApplyNanos);
        SynergyManager.synergyHolderApplyNanos = 0;
        timings.put("total", System.nanoTime() - resolveStart);

        Miapi.LOGGER.info("[PropertyResolver] modules={} timings={}", flatUnsorted.size(), formatTimings(timings));
        Miapi.LOGGER.info(ConditionProfiler.report());
         */
    }

    private static String formatTimings(Map<String, Long> timings) {
        StringJoiner result = new StringJoiner(", ");
        timings.forEach((key, nanos) -> result.add(key + "=" + String.format(Locale.ROOT, "%.3fms", nanos / 1_000_000.0)));
        return result.toString();
    }

    /**
     * This method can be used to tick new {@link PropertyProvider} at any position in the resolving chain
     *
     * @param identifier       the ID of the new {@link PropertyProvider}
     * @param propertyProvider the {@link PropertyProvider} to tick
     * @param before           all the entries that should resolve after this entry, it will be registered as late as possible
     * @return the now registered {@link PropertyProvider}
     */
    public static PropertyProvider register(ResourceLocation identifier, PropertyProvider propertyProvider, Collection<ResourceLocation> before) {
        Tuple<ResourceLocation, PropertyProvider> entry = new Tuple<>(identifier, propertyProvider);

        // Remove existing entries with the same identifier
        registry.removeIf(pair -> pair.getA().equals(identifier));

        // Find position to insert after identifiers
        int index = 0;
        for (Tuple<ResourceLocation, PropertyProvider> pair : registry) {
            if (before.contains(pair.getA())) {
                registry.add(index, entry);
                return propertyProvider;
            }
            index++;
        }

        // If after identifiers are not found, append at the end
        registry.add(entry);
        return propertyProvider;
    }

    public static PropertyProvider register(ResourceLocation identifier, PropertyProvider propertyProvider) {
        registry.add(new Tuple<>(identifier, propertyProvider));
        return propertyProvider;
    }

    public static PropertyProvider register(String identifier, PropertyProvider propertyProvider) {
        return register(Miapi.id(identifier), propertyProvider);
    }

    public static Map<ModuleProperty<?>, Object> merge(Map<ModuleProperty<?>, Object> old, Map<ModuleProperty<?>, Object> toMerge, MergeType mergeType) {
        Map<ModuleProperty<?>, Object> merged = new HashMap<>(old);
        return mergeMutable(merged, toMerge, mergeType);
    }

    public static Map<ModuleProperty<?>, Object> mergeMutable(Map<ModuleProperty<?>, Object> mutable, Map<ModuleProperty<?>, Object> toMerge, MergeType mergeType) {
        toMerge.forEach(((property, element) -> {
            if (mutable.containsKey(property)) {
                mutable.put(property, ItemModule.merge(property, mutable.get(property), element, mergeType));
            } else {
                mutable.put(property, element);
            }
        }));
        return mutable;
    }

    public static Map<ModuleProperty<?>, Object> setSource(Map<ModuleProperty<?>, Object> toConvert, Optional<Component> source) {
        return setSource(toConvert, source.orElse(null));
    }

    public static Map<ModuleProperty<?>, Object> setSource(Map<ModuleProperty<?>, Object> toConvert, Component source) {
        if (source == null) {
            return toConvert;
        }
        Map<ModuleProperty<?>, Object> convert = new HashMap<>();
        toConvert.forEach((property, object) -> {
            if (property instanceof SourceSetter<?> setter) {
                convert.put(property, setter.setSourceCast(object, source));
            } else {
                convert.put(property, object);
            }
        });
        return convert;
    }

    /**
     * This interface allows other classes to add Properties to items
     */
    public interface PropertyProvider {
        Map<ModuleProperty<?>, Object> resolve(ModuleInstance moduleInstance, Map<ModuleProperty<?>, Object> properties);
    }

    public interface ConcurrentPropertyProvider extends PropertyProvider {
        default Map<ModuleProperty<?>, Object> resolve(ModuleInstance moduleInstance, Map<ModuleProperty<?>, Object> properties) {
            return properties;
        }

        void resolve(Map<ModuleProperty<?>, Object> mutableMap, ModuleInstance moduleInstance);
    }
}
