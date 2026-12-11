package smartin.miapi.modules.properties;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.redpxnda.nucleus.codec.auto.AutoCodec;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import smartin.miapi.Miapi;
import smartin.miapi.blocks.IModularWorkbench;
import smartin.miapi.craft.CraftAction;
import smartin.miapi.item.modular.PropertyResolver;
import smartin.miapi.modules.ItemModule;
import smartin.miapi.modules.ModuleInstance;
import smartin.miapi.modules.MutableModuleInstance;
import smartin.miapi.modules.PropertyHolder;
import smartin.miapi.modules.conditions.ConditionManager;
import smartin.miapi.modules.conditions.ModuleCondition;
import smartin.miapi.modules.properties.util.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class CraftingEffectProperty extends CodecProperty<List<CraftingEffectProperty.CraftingEffect>> implements CraftingProperty {
    public static final ResourceLocation KEY = Miapi.id("crafting_effect");
    public static Codec<List<CraftingEffect>> CODEC = Miapi.toListOrSimple(AutoCodec.of(CraftingEffect.class).codec());
    public static final CraftingEffectProperty property = new CraftingEffectProperty();

    public record CraftingEffect(ResourceLocation id, ModuleCondition condition,
                                 PropertyHolder properties) {
    }

    protected CraftingEffectProperty() {
        super(CODEC);
        PropertyResolver.register(KEY, (moduleInstance, properties) -> {
            Map<ModuleProperty<?>, Object> mutable = new HashMap<>(properties);
            Optional<List<CraftingEffect>> optional = getData(properties);
            if (optional.isPresent()) {
                if (moduleInstance.data().getOrDefault(KEY, new JsonObject()) instanceof JsonObject object) {
                    for (CraftingEffect effect : optional.get()) {
                        if (object.has(effect.id().toString())) {
                            if (object.get(effect.id().toString()).isJsonPrimitive()) {
                                if (object.get(effect.id().toString()).getAsJsonPrimitive().isBoolean() &&
                                    object.get(effect.id().toString()).getAsBoolean() ||
                                    object.get(effect.id().toString()).getAsJsonPrimitive().isNumber() &&
                                    object.get(effect.id().toString()).getAsNumber().byteValue() == 1
                                ) {
                                    mutable = effect.properties().applyHolder(mutable, Optional.of(Component.translatable("miapi.crafting_effect." + effect.id().toLanguageKey())));
                                }
                            }
                        }
                    }
                }
            }
            return mutable;
        }, List.of(Miapi.id("material_property"), Miapi.id("skin"), Miapi.id("synergies")));
    }


    @Override public List<CraftingEffect> merge
            (List<CraftingEffect> left, List<CraftingEffect> right, MergeType mergeType) {
        return MergeAble.mergeList(left, right, mergeType);
    }

    @Override public ItemStack preview
            (ItemStack old, ItemStack crafting, Player player, IModularWorkbench bench, CraftAction craftAction, ItemModule module, List<ItemStack> inventory, Map<ResourceLocation, JsonElement> data) {
        ModuleInstance contextInstance = craftAction.getModifyingModuleInstance(crafting);
        if (contextInstance == null) {
            return crafting;
        }
        Map<ResourceLocation, JsonElement> nextData = new HashMap<>(contextInstance.data());
        JsonElement element = nextData.getOrDefault(KEY, new JsonObject());
        if (element instanceof JsonObject object) {
            JsonObject nextObject = object.deepCopy();
            getData(contextInstance).ifPresent(value -> {
                ConditionManager.ConditionContext conditionContext = ConditionManager.fullContext(contextInstance, bench == null ? null : bench.getWorkbenchPos(), player, contextInstance.cache().getInitializedProperties());
                value.forEach(craftingEffect -> {
                    nextObject.addProperty(craftingEffect.id().toString(), craftingEffect.condition().isAllowed(conditionContext) ? 1 : 0);
                });
            });
            nextData.put(KEY, nextObject);
        }
        MutableModuleInstance mutableModuleInstance = contextInstance.asMutable();
        mutableModuleInstance.setDataMap(nextData);
        mutableModuleInstance.toRecord().writeToItem(crafting);
        return crafting;
    }
}
