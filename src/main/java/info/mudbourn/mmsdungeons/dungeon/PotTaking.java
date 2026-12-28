package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;

public final class PotTaking {

    private static SoundEvent TAKE;

    private PotTaking() {
    }

    static void register() {
        Identifier id = MmsDungeons.id("pot_take");

        TAKE = Registry.register(
            BuiltInRegistries.SOUND_EVENT,
            id,
            SoundEvent.createVariableRangeEvent(id)
        );
    }

    public static boolean take(
        Level level,
        BlockPos pos,
        Player player
    ) {
        if (level.isClientSide() || !player.getMainHandItem().isEmpty()) {
            return false;
        }

        if (!(level.getBlockEntity(pos) instanceof DecoratedPotBlockEntity pot)) {
            return false;
        }

        ItemStack held = pot.getTheItem();

        if (held.isEmpty()) {
            return false;
        }

        pot.setTheItem(ItemStack.EMPTY);

        pot.setChanged();

        player.setItemInHand(
            InteractionHand.MAIN_HAND,
            held
        );

        pot.wobble(DecoratedPotBlockEntity.WobbleStyle.POSITIVE);

        level.playSound(
            null,
            pos,
            TAKE,
            SoundSource.BLOCKS,
            1.0F,
            1.0F
        );

        level.gameEvent(
            player,
            GameEvent.BLOCK_CHANGE,
            pos
        );

        return true;
    }
}
