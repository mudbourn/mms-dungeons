package info.mudbourn.mmsdungeons.client.expedition;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

final class ItemGrid {

    private static final int SLOT = 18;

    private ItemGrid() {
    }

    static int columns(int width) {
        return Math.max(
            1,
            width / SLOT
        );
    }

    static int height(
        List<ItemStack> items,
        int columns
    ) {
        return SLOT * ((items.size() + columns - 1) / columns);
    }

    static void paint(
        GuiGraphicsExtractor graphics,
        List<ItemStack> items,
        int columns,
        int left,
        int top,
        int mouseX,
        int mouseY,
        boolean hovered
    ) {
        for (int index = 0; index < items.size(); index++) {
            int x = left + index % columns * SLOT;
            int y = top + index / columns * SLOT;

            graphics.item(
                items.get(index),
                x + 1,
                y + 1
            );

            if (hovered && mouseX >= x && mouseX < x + SLOT && mouseY >= y && mouseY < y + SLOT) {
                graphics.setTooltipForNextFrame(
                    Minecraft.getInstance().font,
                    items.get(index),
                    mouseX,
                    mouseY
                );
            }
        }
    }
}
