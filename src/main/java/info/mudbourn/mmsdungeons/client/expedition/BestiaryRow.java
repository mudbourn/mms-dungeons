package info.mudbourn.mmsdungeons.client.expedition;

import info.mudbourn.mmsdungeons.expedition.RunResult;
import info.mudbourn.mmsdungeons.guild.ExpeditionNames;
import info.mudbourn.mmsdungeons.net.BestiaryGroup;
import info.mudbourn.mmsrendercommon.client.panel.RowList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

final class BestiaryRow extends RowList.Row {

    private static final int PICTURE_WIDTH = 44;
    private static final int PICTURE_HEIGHT = 52;
    private static final int GAP = 8;
    private static final int LINE_HEIGHT = 10;
    private static final int NAME = 0xFFFFFFFF;
    private static final int DETAIL = 0xFFA0A0A0;

    private final BestiaryGroup.Entry entry;
    private final boolean boss;
    private final MobPicture picture;
    private final List<ItemStack> drops;
    private List<FormattedCharSequence> lines = List.of();
    private int columns = 1;

    BestiaryRow(
        BestiaryGroup.Entry entry,
        boolean boss
    ) {
        this.entry = entry;
        this.boss = boss;
        picture = new MobPicture(
            entry.mob(),
            !entry.met()
        );
        drops = entry.drops().orElse(List.of());
    }

    static Component text(
        String key,
        Object... values
    ) {
        return Component.translatable(
            "gui.mms_dungeons.bestiary." + key,
            values
        );
    }

    // Text //

        private Component about(String part) {
            return text((boss ? "boss." : "mob.") + entry.mob().getPath() + "." + part);
        }

        private Component name() {
            return entry.met()
                ? BuiltInRegistries.ENTITY_TYPE.getValue(entry.mob()).getDescription()
                : text("unknown");
        }

        private List<Component> details() {
            if (!entry.met()) {
                return List.of(about("clue"));
            }

            if (entry.kills() == 0) {
                return List.of(text(boss ? "met_boss" : "met"));
            }

            List<Component> details = new ArrayList<>();

            details.add(entry.armor() > 0 ? text(
                "stats.armored",
                entry.health(),
                entry.armor()
            ) : text(
                "stats",
                entry.health()
            ));

            details.add(about("attack"));

            details.add(about("tip"));

            if (!boss) {
                details.add(text(
                    "kills",
                    entry.kills()
                ));
            }

            for (BestiaryGroup.Clear clear : entry.clears()) {
                details.add(text(
                    "clear",
                    ExpeditionNames.difficulty(clear.difficulty()),
                    clear.count(),
                    RunResult.time(clear.fastest())
                ));
            }

            if (entry.drops().isEmpty()) {
                details.add(text(
                    "drops.unknown",
                    BestiaryGroup.KILLS_FOR_DROPS - entry.kills()
                ));
            } else {
                details.add(text(drops.isEmpty() ? "drops.none" : "drops"));
            }

            return details;
        }

    // END //

    @Override
    protected int measure(int width) {
        Font font = Minecraft.getInstance().font;
        int textWidth = width - PICTURE_WIDTH - GAP;

        lines = details().stream()
            .flatMap(detail -> font.split(
                detail,
                textWidth
            ).stream())
            .toList();

        columns = ItemGrid.columns(textWidth);

        return Math.max(
            PICTURE_HEIGHT,
            (lines.size() + 1) * LINE_HEIGHT + ItemGrid.height(
                drops,
                columns
            )
        );
    }

    @Override
    protected void paint(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        boolean hovered
    ) {
        Font font = Minecraft.getInstance().font;
        int x = getContentX() + PICTURE_WIDTH + GAP;
        int y = getContentY() + 1;

        picture.paint(
            graphics,
            getContentX(),
            getContentY(),
            PICTURE_WIDTH,
            PICTURE_HEIGHT
        );

        graphics.text(
            font,
            name(),
            x,
            y,
            NAME
        );

        for (FormattedCharSequence line : lines) {
            y += LINE_HEIGHT;

            graphics.text(
                font,
                line,
                x,
                y,
                DETAIL
            );
        }

        ItemGrid.paint(
            graphics,
            drops,
            columns,
            x,
            y + LINE_HEIGHT - 1,
            mouseX,
            mouseY,
            hovered
        );
    }
}
