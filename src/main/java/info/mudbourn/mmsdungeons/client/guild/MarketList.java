package info.mudbourn.mmsdungeons.client.guild;

import info.mudbourn.mmsdungeons.net.MarketPayload;
import info.mudbourn.mmseconomy.economy.Currency;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

final class MarketList extends ObjectSelectionList<MarketList.Entry> {

    private static final int ROW_HEIGHT = 30;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int GREEN = 0xFF55FF55;

    private boolean stock;

    MarketList(
        Minecraft minecraft,
        int width,
        int height,
        int y
    ) {
        super(
            minecraft,
            width,
            height,
            y,
            ROW_HEIGHT
        );
    }

    @Override
    public int getRowWidth() {
        return Math.min(
            this.width - 40,
            380
        );
    }

    void setRows(
        List<MarketPayload.Row> rows,
        boolean officerPage
    ) {
        String keep = selectedRow() == null ? null : selectedRow().item();
        double scrolled = scrollAmount();

        stock = officerPage;
        clearEntries();

        for (MarketPayload.Row row : rows) {
            Entry entry = new Entry(row);
            addEntry(entry);

            if (row.item().equals(keep)) {
                setSelected(entry);
            }
        }

        setScrollAmount(scrolled);
    }

    MarketPayload.Row selectedRow() {
        Entry entry = getSelected();

        return entry == null ? null : entry.row;
    }

    final class Entry extends ObjectSelectionList.Entry<Entry> {

        private final MarketPayload.Row row;
        private final ItemStack stack;

        Entry(MarketPayload.Row row) {
            this.row = row;
            this.stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(row.item())));
        }

        @Override
        public Component getNarration() {
            return stack.getHoverName();
        }

        private Component money() {
            if (row.always()) {
                return Component.translatable(
                    "gui.mms_dungeons.market.price",
                    Currency.format(row.buyPrice())
                );
            }

            if (row.wantedPrice() > 0L) {
                return Component.translatable(
                    "gui.mms_dungeons.market.wanted",
                    Currency.format(row.wantedPrice()),
                    Currency.format(row.share()),
                    row.wanted()
                );
            }

            if (row.buyPrice() > 0L) {
                return Component.translatable(
                    "gui.mms_dungeons.market.special",
                    Currency.format(row.worth()),
                    Currency.format(row.share()),
                    Currency.format(row.buyPrice())
                );
            }

            return Component.translatable(
                "gui.mms_dungeons.market.worth",
                Currency.format(row.worth()),
                Currency.format(row.share())
            );
        }

        private Component held() {
            if (row.always()) {
                return Component.translatable("gui.mms_dungeons.market.always_in_stock");
            }

            return stock
                ? Component.translatable(
                    "gui.mms_dungeons.market.stock",
                    row.inDepot(),
                    row.stock()
                )
                : Component.translatable(
                    "gui.mms_dungeons.market.carried",
                    row.carried()
                );
        }

        @Override
        public void extractContent(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            boolean hovered,
            float partialTick
        ) {
            Minecraft mc = Minecraft.getInstance();
            int x = getContentX();
            int y = getContentY();
            int width = getContentWidth();

            graphics.item(
                stack,
                x + 4,
                y + 4
            );
            graphics.text(
                mc.font,
                stack.getHoverName(),
                x + 28,
                y + 3,
                WHITE,
                true
            );

            Component money = money();

            graphics.text(
                mc.font,
                money,
                x + 28,
                y + 14,
                GRAY,
                false
            );

            Component held = held();

            graphics.text(
                mc.font,
                held,
                x + width - 4 - mc.font.width(held),
                y + 3,
                row.carried() > 0 || stock && row.inDepot() > 0 ? GREEN : GRAY,
                false
            );

            if (stock && row.wantedPrice() == 0L) {
                Component route = Component.translatable(
                    row.kept() ? "gui.mms_dungeons.market.kept" : "gui.mms_dungeons.market.sent",
                    row.limit() == 0 ? "-" : String.valueOf(row.limit())
                );

                graphics.text(
                    mc.font,
                    route,
                    x + width - 4 - mc.font.width(route),
                    y + 14,
                    GRAY,
                    false
                );
            }
        }
    }
}
