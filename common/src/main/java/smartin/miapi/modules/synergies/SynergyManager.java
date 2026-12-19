package smartin.miapi.modules.synergies;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.redpxnda.nucleus.util.Color;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import smartin.miapi.Miapi;
import smartin.miapi.datapack.ReloadEvents;
import smartin.miapi.item.modular.PropertyResolver;
import smartin.miapi.material.MaterialProperty;
import smartin.miapi.material.base.Material;
import smartin.miapi.modules.ModuleInstance;
import smartin.miapi.modules.PropertyHolder;
import smartin.miapi.modules.conditions.ModuleCondition;
import smartin.miapi.modules.properties.tag.ModuleTagProperty;
import smartin.miapi.modules.properties.util.ModuleProperty;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class SynergyManager {
    public static final Map<ResourceLocation, MapCodec<? extends Synergy>> SYNERGY_TYPE_REGISTRY = new ConcurrentHashMap<>();
    protected static final Map<ResourceLocation, List<Synergy>> moduleSynergies = new ConcurrentHashMap<>();
    protected static final Map<ResourceLocation, List<Synergy>> materialSynergies = new ConcurrentHashMap<>();
    protected static final Map<String, List<Synergy>> tagSynergies = new ConcurrentHashMap<>();
    public static final Codec<Synergy> SYNERGY_CODEC = Miapi.ID_CODEC.dispatch(Synergy::getType, SynergyManager::getType);

    public static volatile long synergyOutsideNanos;
    public static volatile long synergyApplyNanos;
    public static volatile long synergyConditionNanos;
    public static volatile long synergyHolderApplyNanos;

    private static synchronized void addSynergyBreakdown(long condition, long holder) {
        synergyConditionNanos += condition;
        synergyHolderApplyNanos += holder;
    }

    private static synchronized void addSynergyTimings(long outside, long apply) {
        synergyOutsideNanos += outside;
        synergyApplyNanos += apply;
    }

    public static void setup() {
        SYNERGY_TYPE_REGISTRY.put(Miapi.id("module"), ModuleSynergy.CODEC);
        SYNERGY_TYPE_REGISTRY.put(Miapi.id("material"), MaterialSynergy.CODEC);
        SYNERGY_TYPE_REGISTRY.put(Miapi.id("tag"), TagSynergy.CODEC);
        PropertyResolver.register("synergies", new PropertyResolver.ConcurrentPropertyProvider() {
            @Override public void resolve(Map<ModuleProperty<?>, Object> mutableMap, ModuleInstance moduleInstance) {
                long totalStart = System.nanoTime();
                long applyTime = 0L;

                if (moduleInstance != null) {
                    var synergies = moduleSynergies.get(moduleInstance.getModule().id());

                    if (synergies != null) {
                        for (Synergy synergy : synergies) {
                            long start = System.nanoTime();
                            synergy.applyMutable(mutableMap, moduleInstance);
                            applyTime += System.nanoTime() - start;
                        }
                    }

                    for (String tag : ModuleTagProperty.getTags(moduleInstance)) {
                        var tagSynergy = tagSynergies.get(tag);

                        if (tagSynergy != null) {
                            for (Synergy synergy : tagSynergy) {
                                long start = System.nanoTime();
                                synergy.applyMutable(mutableMap, moduleInstance);
                                applyTime += System.nanoTime() - start;
                            }
                        }
                    }

                    Material material = MaterialProperty.getMaterial(moduleInstance);

                    if (material != null) {
                        var materialSynergy = materialSynergies.get(material.getID());

                        if (materialSynergy != null) {
                            for (Synergy synergy : materialSynergy) {
                                long start = System.nanoTime();
                                synergy.applyMutable(mutableMap, moduleInstance);
                                applyTime += System.nanoTime() - start;
                            }
                        }
                    }
                }
                long totalTime = System.nanoTime() - totalStart;
                addSynergyTimings(totalTime - applyTime, applyTime);
            }
        });

        ReloadEvents.END.subscribe((isClient, registryAccess, worker) ->

        {
            int totalSynergies = moduleSynergies.values().stream().mapToInt(List::size).sum() + materialSynergies.values().stream().mapToInt(List::size).sum() + tagSynergies.values().stream().mapToInt(List::size).sum();
            Miapi.LOGGER.info("Loaded " + totalSynergies + " Synergies");
        });
    }

    public static MapCodec<? extends Synergy> getType(ResourceLocation id) {
        var codec = SYNERGY_TYPE_REGISTRY.get(id);
        if (codec == null) {
            try {
                throw new DecoderException("Synergy Type " + id + " does not exist!");
            } catch (DecoderException e) {
                throw new RuntimeException(e);
            }
        }
        return codec;
    }

    public static void clear() {
        moduleSynergies.clear();
        materialSynergies.clear();
        tagSynergies.clear();
    }

    public abstract static class Synergy {

        protected ModuleCondition condition;
        protected PropertyHolder holder;
        protected ResourceLocation id;
        protected ResourceLocation path;
        protected Component name = Component.empty();

        protected abstract ResourceLocation getType();

        public void register(ResourceLocation path, boolean isClient) {
            this.path = path;
            holder.load(Miapi.id("synergy." + path.toLanguageKey()), isClient);
            name = Component.translatable("miapi.property.source.synergy", Component.translatableWithFallback("miapi.synergy." + path.toLanguageKey(), Component.translatable("miapi.property.source.synergy.unnamed").getString())).withColor(Color.TEXT_DARK_GRAY.abgr());
        }


        public Map<ModuleProperty<?>, Object> apply(ModuleInstance moduleInstance, Map<ModuleProperty<?>, Object> properties) {
            if (condition.isAllowed(moduleInstance.cache().getContext())) {
                return holder.applyHolder(properties, Optional.of(Component.translatable("miapi.property.source.synergy", Component.translatableWithFallback("miapi.synergy." + path.toLanguageKey(), Component.translatable("miapi.property.source.synergy.unnamed").getString())).withColor(Color.TEXT_DARK_GRAY.abgr())));
            }
            return properties;
        }

        public void applyMutable(Map<ModuleProperty<?>, Object> mutable, ModuleInstance moduleInstance) {
            long conditionTime = 0L;
            long holderTime = 0L;
            long start = System.nanoTime();
            boolean allowed;
            allowed = condition.isAllowed(moduleInstance.cache().getContext());
            conditionTime = System.nanoTime() - start;

            if (allowed) {
                start = System.nanoTime();
                holder.applyMutable(mutable, Optional.of(name));
                holderTime = System.nanoTime() - start;
            }
            addSynergyBreakdown(conditionTime, holderTime);
        }
    }

}
