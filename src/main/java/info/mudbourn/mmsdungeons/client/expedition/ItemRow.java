package info.mudbourn.mmsdungeons.client.expedition;

import info.mudbourn.mmsrendercommon.client.panel.RowList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

final class ItemRow extends RowList.Row {

    private static final int HEIGHT = 18;
    private static final int TEXT_LEFT = 22;
    private static final int TEXT_TOP = 5;

    private final ItemStack stack;
    private final Component label;
    private final int color;

    ItemRow(
        ItemStack stack,
        Component label,
        int color
    ) {
        this.stack = stack;
        this.label = label;
        this.color = color;
    }

    @Override
    protected int measure(int width) {
        return HEIGHT;
    }

    @Override
    protected void paint(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        boolean hovered
    ) {
        graphics.item(
            stack,
            getContentX(),
            getContentY() + 1
        );
        graphics.text(
            Minecraft.getInstance().font,
            label,
            getContentX() + TEXT_LEFT,
            getContentY() + TEXT_TOP,
            color
        );
    }
}
