package info.mudbourn.mmsdungeons.client.guild;

import info.mudbourn.mmsdungeons.guild.GuildIdentity;
import info.mudbourn.mmsrendercommon.client.panel.RowList;
import info.mudbourn.mmsrendercommon.client.panel.TextFit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

final class EmblemRow extends RowList.Row {

    private static final int SIZE = 36;
    private static final float SCALE = SIZE / 8.0F;
    private static final int MARGIN = 8;
    private static final int GAP = 10;
    private static final int NAME_X = MARGIN + SIZE + GAP;
    private static final int TEXT = 0xFFFFFFFF;

    private final Component icon;
    private final Component name;

    EmblemRow(
        GuildIdentity identity,
        Component name
    ) {
        this.icon = identity.icon();
        this.name = name;
    }

    @Override
    protected int measure(int width) {
        return SIZE + 2 * MARGIN;
    }

    @Override
    protected void paint(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        boolean hovered
    ) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(
            getContentX() + MARGIN,
            getContentY() + MARGIN
        );
        graphics.pose().scale(SCALE);
        graphics.text(
            Minecraft.getInstance().font,
            icon,
            0,
            1,
            TEXT,
            false
        );
        graphics.pose().popMatrix();

        TextFit.draw(
            graphics,
            Minecraft.getInstance().font,
            name,
            getContentX() + NAME_X,
            getContentY() + MARGIN + (SIZE - 8) / 2,
            getContentWidth() - NAME_X,
            TEXT
        );
    }
}
