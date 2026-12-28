package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmseconomy.economy.Gems;
import info.mudbourn.mmseconomy.market.ServerBuyList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

final class Haul {

    private Haul() {
    }

    static Map<String, Integer> count(Iterable<ItemStack> stacks) {
        Map<String, Integer> counts = new HashMap<>();

        for (ItemStack stack : stacks) {
            count(
                stack,
                1,
                counts
            );
        }

        return counts;
    }

    private static void count(
        ItemStack stack,
        int times,
        Map<String, Integer> counts
    ) {
        if (stack.isEmpty()) {
            return;
        }

        int amount = stack.getCount() * times;

        counts.merge(
            BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
            amount,
            Integer::sum
        );

        stack.getOrDefault(
            DataComponents.CONTAINER,
            ItemContainerContents.EMPTY
        ).nonEmptyItemCopyStream().forEach(inner -> count(
            inner,
            amount,
            counts
        ));

        stack.getOrDefault(
            DataComponents.BUNDLE_CONTENTS,
            BundleContents.EMPTY
        ).itemCopies().forEach(inner -> count(
            inner,
            amount,
            counts
        ));
    }

    static long value(Map<String, Integer> counts) {
        return counts.entrySet()
            .stream()
            .mapToLong(entry -> Math.max(
                0,
                entry.getValue()
            ) * price(entry.getKey()))
            .sum();
    }

    static long inside(
        ServerLevel level,
        BlockPos pos
    ) {
        return level.getBlockEntity(pos) instanceof Container container ? value(count(container)) : 0;
    }

    private static long price(String id) {
        long coins = Gems.value(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));

        return coins > 0 ? coins : ServerBuyList.priceOf(id);
    }
}
