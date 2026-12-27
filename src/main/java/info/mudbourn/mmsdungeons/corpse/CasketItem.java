package info.mudbourn.mmsdungeons.corpse;

import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

public final class CasketItem extends BlockItem {

    private static final long MINUTE = 60_000L;

    CasketItem(
        Block block,
        Properties properties
    ) {
        super(
            block,
            properties
        );
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        ItemStack stack = context.getItemInHand();

        if (context.getLevel() instanceof ServerLevel level) {
            Caskets.clearStale(
                level.getServer(),
                stack
            );
        }

        Seal seal = stack.get(Caskets.SEAL);
        InteractionResult result = super.place(context);

        if (seal != null && result.consumesAction() && context.getPlayer() instanceof ServerPlayer player) {
            Caskets.placed(
                player,
                context.getClickedPos(),
                seal
            );
        }

        return result;
    }

    @Override
    public void onDestroyed(ItemEntity entity) {
        Seal seal = entity.getItem().get(Caskets.SEAL);

        if (seal != null && entity.level() instanceof ServerLevel level) {
            Caskets.drift(
                level.getServer(),
                seal
            );
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(
        ItemStack stack,
        TooltipContext context,
        TooltipDisplay display,
        Consumer<Component> builder,
        TooltipFlag flag
    ) {
        Seal seal = stack.get(Caskets.SEAL);

        if (seal == null) {
            return;
        }

        builder.accept(Component.translatable(
            "gui.mms_dungeons.casket.tooltip.owner",
            seal.owner()
        ));

        if (seal.drifts() == 0L) {
            return;
        }

        long minutes = Math.max(
            0L,
            (seal.drifts() - System.currentTimeMillis()) / MINUTE
        );

        builder.accept(Component.translatable(
            "gui.mms_dungeons.casket.tooltip.drifts",
            minutes / 60,
            minutes % 60
        ));
    }
}
