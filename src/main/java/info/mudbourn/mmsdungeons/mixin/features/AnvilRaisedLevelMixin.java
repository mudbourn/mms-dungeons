package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.expedition.RaisedBooks;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AnvilMenu.class)
public abstract class AnvilRaisedLevelMixin {

    @ModifyExpressionValue(
        method = "createResult",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/Enchantment;getMaxLevel()I"
        )
    )
    private int mmsDungeons$keepRaisedLevel(
        int maxLevel,
        @Local Object2IntMap.Entry<Holder<Enchantment>> added,
        @Local ItemEnchantments.Mutable current
    ) {
        int held = Math.max(
            added.getIntValue(),
            current.getLevel(added.getKey())
        );

        return Math.max(
            maxLevel,
            Math.min(
                held,
                RaisedBooks.highest(added.getKey())
            )
        );
    }
}
