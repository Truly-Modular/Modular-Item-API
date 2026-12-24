package smartin.miapi.item;

import dev.architectury.event.EventResult;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import smartin.miapi.Miapi;
import smartin.miapi.datapack.ReloadEvents;
import smartin.miapi.events.MiapiEvents;
import smartin.miapi.item.modular.ModularItem;
import smartin.miapi.registries.RegistryInventory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The ModularItemStackConverter class provides a mechanism to convert an ItemStack into its modular version.
 * It utilizes a list of ModularConverter instances to perform the conversion.
 */
public class ModularItemStackConverter {
    public static Map<ItemStack, RegistryOps.RegistryInfoLookup> lookupMap = new WeakHashMap<>();
    private static final Map<Item, ItemStack> nonModifiedConverter = new ConcurrentHashMap<>();
    private static final Set<Item> rejectedWithoutPatch = ConcurrentHashMap.newKeySet();

    static {
        MiapiEvents.CLEAR_CACHE.register(new MiapiEvents.EmptyEvent() {
            @Override public EventResult onReload() {
                clearCaches();
                return EventResult.pass();
            }
        });
    }

    /**
     * A list of ModularConverter instances that will be used to convert the ItemStack.
     */
    public static List<ModularConverter> converters = new ArrayList<>();

    /**
     * Converts the original ItemStack into its modular version by applying the conversions from the list of converters.
     *
     * @param original The original ItemStack to be converted.
     * @return The modular version of the ItemStack.
     */
    public static ItemStack getModularVersion(ItemStack original) {
        if (original.is(RegistryInventory.MIAPI_FORBIDDEN_TAG)) {
            return original;
        }
        if (ReloadEvents.isInReload()) {
            return original;
        }
        if (ModularItem.isModularItem(original)) {
            return original;
        }
        if (original.getComponentsPatch().isEmpty()) {
            Item item = original.getItem();
            if (rejectedWithoutPatch.contains(item)) {
                return original;
            }
            ItemStack fastConvert = nonModifiedConverter.computeIfAbsent(item, i -> {
                ItemStack convert = actualConvert(original);
                convert.setCount(1);
                return convert;
            }).copy();
            fastConvert.setCount(original.getCount());
            return fastConvert;
        }
        return actualConvert(original);
    }

    public static void clearCaches() {
        nonModifiedConverter.clear();
        rejectedWithoutPatch.clear();
    }

    private static ItemStack actualConvert(ItemStack original) {
        ItemStack converted = original.copy();
        if (original.getItem().getDefaultInstance().has(DataComponents.ATTRIBUTE_MODIFIERS)) {
            var oldEntries = original.getItem().getDefaultInstance().get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers();
            converted.update(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY, (old) -> new ItemAttributeModifiers(
                    old.modifiers().stream().filter(a -> !oldEntries.contains(a)).toList(),
                    old.showInTooltip()
            ));
        }
        for (ModularConverter converter : converters) {
            try {
                converted = converter.convert(converted);
            } catch (RuntimeException e) {
                Miapi.LOGGER.warn("failed to convert item" + original.getItem(), e);
            }
        }
        if (ModularItem.isModularItem(converted)) {
            return converted;
        }
        if (original.getComponentsPatch().isEmpty()) {
            rejectedWithoutPatch.add(original.getItem());
        }
        return original;
    }

    /**
     * The interface for converting an ItemStack into its modular version.
     */
    public interface ModularConverter {

        /**
         * Converts the given ItemStack into its modular version.
         *
         * @param stack The ItemStack to be converted.
         * @return The modular version of the ItemStack.
         */
        ItemStack convert(ItemStack stack);
    }
}
