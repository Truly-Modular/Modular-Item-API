package smartin.miapi.modules.properties.mining.mode;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import smartin.miapi.modules.properties.mining.MiningShapeProperty;
import smartin.miapi.modules.properties.mining.modifier.MiningModifier;
import smartin.miapi.modules.properties.util.InitializeAble;

import java.util.List;

/**
 * Mining Modes are supposed to control how sth is mined.
 * They control the actual mining Part
 * They are not meant to filter the mining allowed
 * {@link MiningModifier} is meant to filter allowed from the shape
 * @header Mining Mode
 * @path /data_types/properties/mining/shape/mode
 * @description_start
 * A Mode controls the Mining directly, basically this is the way allowed are mined.
 * @description_end
 */
public interface MiningMode extends InitializeAble<MiningMode> {

    void execute(List<BlockPos> posList, Level world, ServerPlayer player, BlockPos origin, ItemStack itemStack);

    default void removeDurability(double durability, ItemStack itemStack, Level world, ServerPlayer player) {
        double additionalChance = durability - Math.floor(durability);
        if (additionalChance > 0) {
            if (world.random.nextDouble() > additionalChance) {
                durability++;
            }
        }
        if (Math.floor(durability) > 0) {
            itemStack.hurtAndBreak((int) Math.floor(durability), player, EquipmentSlot.MAINHAND);
        }
    }

    ResourceLocation getID();

    default boolean tryBreakBlock(ServerPlayer player, BlockPos pos) {
        MiningShapeProperty.blockedPositions.add(pos);
        boolean didBreak = player.gameMode.destroyBlock(pos);
        MiningShapeProperty.blockedPositions.remove(pos);
        return didBreak;
    }

}
