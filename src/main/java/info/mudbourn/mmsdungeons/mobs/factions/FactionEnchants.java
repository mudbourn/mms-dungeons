package info.mudbourn.mmsdungeons.mobs.factions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

// Enchants a human's gear with as many enchantments as an enchanting table would give, drawn mostly from the ones that help in a fight or at work.
final class FactionEnchants {

    private static final int DEFAULT_WEIGHT = 1;
    private static final float MAX_POWER = 30.0f;

    // How likely each enchantment is; unlisted ones from the enchanting table weigh 1, and a weight of 0 never comes up.
    private static final Map<String, Integer> WEIGHTS = Map.ofEntries(
        Map.entry("minecraft:protection", 12),
        Map.entry("minecraft:projectile_protection", 5),
        Map.entry("minecraft:fire_protection", 4),
        Map.entry("minecraft:blast_protection", 4),
        Map.entry("minecraft:feather_falling", 6),
        Map.entry("minecraft:unbreaking", 4),
        Map.entry("minecraft:thorns", 1),
        Map.entry("minecraft:frost_walker", 0),
        Map.entry("minecraft:soul_speed", 0),
        Map.entry("minecraft:swift_sneak", 0),
        Map.entry("minecraft:sharpness", 12),
        Map.entry("minecraft:smite", 3),
        Map.entry("minecraft:bane_of_arthropods", 1),
        Map.entry("minecraft:fire_aspect", 5),
        Map.entry("minecraft:knockback", 2),
        Map.entry("minecraft:sweeping_edge", 3),
        Map.entry("minecraft:looting", 1),
        Map.entry("minecraft:power", 12),
        Map.entry("minecraft:punch", 3),
        Map.entry("minecraft:flame", 5),
        Map.entry("minecraft:infinity", 0),
        Map.entry("minecraft:quick_charge", 10),
        Map.entry("minecraft:piercing", 4),
        Map.entry("minecraft:multishot", 4),
        Map.entry("minecraft:efficiency", 12),
        Map.entry("minecraft:fortune", 1),
        Map.entry("minecraft:silk_touch", 1),
        Map.entry("minecraft:density", 6),
        Map.entry("minecraft:breach", 4),
        Map.entry("minecraft:wind_burst", 2)
    );

    private FactionEnchants() {
    }

    static ItemStack enchant(ItemStack stack, RandomSource random, RegistryAccess access, int power) {
        ItemStack rolled = EnchantmentHelper.enchantItem(random, stack.copy(), power, access, Optional.empty());
        int count = EnchantmentHelper.getEnchantmentsForCrafting(rolled).size();
        if (count == 0) {
            return rolled;
        }
        List<Holder<Enchantment>> pool = new ArrayList<>();
        access.lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.IN_ENCHANTING_TABLE).ifPresent(tag -> tag.forEach(holder -> {
            if (holder.value().canEnchant(stack) && weight(holder) > 0) {
                pool.add(holder);
            }
        }));
        ItemEnchantments.Mutable chosen = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        while (chosen.keySet().size() < count && !pool.isEmpty()) {
            Holder<Enchantment> pick = pick(pool, random);
            pool.remove(pick);
            if (chosen.keySet().stream().allMatch(other -> Enchantment.areCompatible(other, pick))) {
                int max = pick.value().getMaxLevel();
                chosen.set(pick, Mth.clamp(Math.round(max * power / MAX_POWER), 1, max));
            }
        }
        ItemStack result = stack.copy();
        EnchantmentHelper.setEnchantments(result, chosen.toImmutable());
        return result;
    }

    private static Holder<Enchantment> pick(List<Holder<Enchantment>> pool, RandomSource random) {
        int total = pool.stream().mapToInt(FactionEnchants::weight).sum();
        int roll = random.nextInt(total);
        for (Holder<Enchantment> holder : pool) {
            roll -= weight(holder);
            if (roll < 0) {
                return holder;
            }
        }
        return pool.getLast();
    }

    private static int weight(Holder<Enchantment> holder) {
        return holder.unwrapKey().map(key -> WEIGHTS.getOrDefault(key.identifier().toString(), DEFAULT_WEIGHT)).orElse(DEFAULT_WEIGHT);
    }
}
