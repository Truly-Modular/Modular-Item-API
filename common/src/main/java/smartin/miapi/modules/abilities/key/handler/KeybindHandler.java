package smartin.miapi.modules.abilities.key.handler;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import smartin.miapi.modules.abilities.key.MiapiBinding;

public interface KeybindHandler {
    Codec<KeybindHandler> HANDLER_CODEC =
            ResourceLocation.CODEC.partialDispatch(
                    "type",
                    handler -> DataResult.success(handler.type().id()),
                    id -> {
                        KeybindHandlerType<?> type = KeybindHandlerTypes.REGISTRY.get(id);
                        if (type == null) {
                            return DataResult.error(()->"Unknown keybind handler type: " + id);
                        }
                        return DataResult.success(type.codec());
                    }
            );

    default void tick(Minecraft minecraft, LocalPlayer player, MiapiBinding binding) {}

    default void onPress(
            Minecraft minecraft,
            LocalPlayer player,
            MiapiBinding binding
    ) {
    }

    default void onRelease(
            Minecraft minecraft,
            LocalPlayer player,
            MiapiBinding binding
    ) {
    }

    KeybindHandlerType<?> type();

    default void whileHeld(
            Minecraft minecraft,
            LocalPlayer player,
            MiapiBinding binding
    ) {
    }
}