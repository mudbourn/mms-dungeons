package info.mudbourn.mmsdungeons.client.expedition;

import info.mudbourn.mmsrendercommon.client.panel.RowList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

final class LootRow extends RowList.Row {

    private static final int SLOT = 18;

    private final List<ItemStack> items;
    private int columns = 1;

    LootRow(List<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected int measure(int width) {
        columns = Math.max(
            1,
            width / SLOT
        );

        return SLOT * ((items.size() + columns - 1) / columns);
    }

    @Override
    protected void paint(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        boolean hovered
    ) {
        for (int index = 0; index < items.size(); index++) {
            int x = getContentX() + index % columns * SLOT;
            int y = getContentY() + index / columns * SLOT;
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
