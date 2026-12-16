package smartin.miapi.item.modular.items.shield;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;

import java.util.Objects;

public record TowerShieldComponent(int blockCount,long lastTickActive) {
    public static Codec<TowerShieldComponent> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.intRange(0, 255)
                            .fieldOf("allowed")
                            .forGetter(TowerShieldComponent::blockCount),
                    Codec.LONG
                            .fieldOf("last_active_tick")
                            .forGetter(TowerShieldComponent::lastTickActive)
            ).apply(instance, TowerShieldComponent::new));

    public static DataComponentType<TowerShieldComponent> TOWER_SHIELD_COMPONENT =
            DataComponentType.<TowerShieldComponent>builder().persistent(CODEC).networkSynchronized(ByteBufCodecs.fromCodec(CODEC)).build();

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TowerShieldComponent that = (TowerShieldComponent) o;
        return blockCount == that.blockCount && lastTickActive == that.lastTickActive;
    }

    @Override
    public int hashCode() {
        return Objects.hash(blockCount, lastTickActive);
    }


}
