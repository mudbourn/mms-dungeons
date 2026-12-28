package info.mudbourn.mmsdungeons.client.expedition;

import info.mudbourn.mmsrendercommon.client.panel.RowList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

final class LootRow extends RowList.Row {

    private final List<ItemStack> items;
    private int columns = 1;

    LootRow(List<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected int measure(int width) {
        columns = ItemGrid.columns(width);

        return ItemGrid.height(
            items,
            columns
        );
    }

    @Override
    protected void paint(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        boolean hovered
    ) {
        ItemGrid.paint(
            graphics,
            items,
            columns,
            getContentX(),
            getContentY(),
            mouseX,
            mouseY,
            hovered
        );
    }
}
