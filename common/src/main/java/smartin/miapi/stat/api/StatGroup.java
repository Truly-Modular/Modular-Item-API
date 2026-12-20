package smartin.miapi.stat.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import smartin.miapi.Miapi;
import smartin.miapi.registries.DatapackMiapiRegistry;

public class StatGroup {
    public static final DatapackMiapiRegistry<StatGroup> STAT_GROUP_REGISTRY = DatapackMiapiRegistry.getInstance(StatGroup.class);


    public static StatGroup getOrRegister(ResourceLocation id) {
        return getOrRegister(id, 0);
    }

    public static StatGroup getOrRegister(ResourceLocation id, double priority) {
        StatGroup group = STAT_GROUP_REGISTRY.get(id);
        if (group != null) {
            return group;
        }
        return STAT_GROUP_REGISTRY.register(id, new StatGroup(id, priority));
    }

    ResourceLocation id;
    Component name;
    Component description;
    Component prefix;
    double priority;

    protected StatGroup(ResourceLocation id, double priority) {
        this.id = id;
        name = Component.translatable(Miapi.MOD_ID + ".stat.group." + id.getPath() + "." + id.getNamespace().replace("/", "."));
        description = Component.translatable(Miapi.MOD_ID + ".stat.group." + id.getPath() + "." + id.getNamespace().replace("/", ".") + ".description");
        prefix = Component.translatableWithFallback(Miapi.MOD_ID + ".stat.group." + id.getPath() + "." + id.getNamespace().replace("/", ".") + ".prefix", "");
        this.priority = priority;
    }

    public ResourceLocation getID() {
        return id;
    }

    public Component getName() {
        return name;
    }

    public Component getDescription() {
        return description;
    }

    public Component getPrefix() {return prefix;}

    public double getPriority() {
        return priority;
    }
}