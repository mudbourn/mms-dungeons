package info.mudbourn.mmsdungeons.client.guild;

import info.mudbourn.mmsdungeons.guild.GuildIdentity;
import info.mudbourn.mmsrendercommon.client.panel.RowList;
import info.mudbourn.mmsrendercommon.client.panel.TextFit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

final class EmblemRow extends RowList.Row {

    private static final int SIZE = 36;
    private static final int GAP = 10;
    private static final int TEXT = 0xFFFFFFFF;

    private final GuildIdentity identity;
    private final Component name;

    EmblemRow(
        GuildIdentity identity,
        Component name
    ) {
        this.identity = identity;
        this.name = name;
    }

    @Override
    protected int measure(int width) {
        return SIZE;
    }

    @Override
    protected void paint(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        boolean hovered
    ) {
        layer(
            graphics,
            identity.emblem().sprite(),
            identity.color().rgb
        );
        identity.symbol().ifPresent(symbol -> layer(
            graphics,
            symbol.smallSprite(),
            identity.symbolColor().rgb
        ));

        TextFit.draw(
            graphics,
            Minecraft.getInstance().font,
            name,
            getContentX() + SIZE + GAP,
            getContentY() + (SIZE - 8) / 2,
            getContentWidth() - SIZE - GAP,
            TEXT
        );
    }

    private void layer(
        GuiGraphicsExtractor graphics,
        Identifier sprite,
        int rgb
    ) {
        graphics.blitSprite(
            RenderPipelines.GUI_TEXTURED,
            sprite,
            getContentX(),
            getContentY(),
            SIZE,
            SIZE,
            ARGB.opaque(rgb)
        );
    }
}
