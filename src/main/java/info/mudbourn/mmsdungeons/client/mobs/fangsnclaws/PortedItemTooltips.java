package info.mudbourn.mmsdungeons.client.mobs.fangsnclaws;

import info.mudbourn.mmsdungeons.mobs.RegistryAliases;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

// Adds grey hint lines under the name of a ported item from tooltip.item.<ns>.<item>.<n>, then a credit line for the original mod.
public final class PortedItemTooltips {

    private PortedItemTooltips() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            String namespace = id.getNamespace();
            if (!RegistryAliases.isPorted(namespace)) {
                return;
            }
            int position = 1;
            for (int line = 1; Language.getInstance().has(key(id, line)); line++) {
                Component hint = Component.translatable(key(id, line)).withStyle(ChatFormatting.GRAY);
                lines.add(Math.min(position++, lines.size()), hint);
            }
            lines.add(Component.translatable("tooltip.credit." + namespace).withStyle(ChatFormatting.DARK_BLUE, ChatFormatting.ITALIC));
        });
    }

    private static String key(Identifier id, int line) {
        return "tooltip.item." + id.getNamespace() + "." + id.getPath() + "." + line;
    }
}
