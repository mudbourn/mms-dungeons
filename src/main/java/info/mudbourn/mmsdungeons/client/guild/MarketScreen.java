package info.mudbourn.mmsdungeons.client.guild;

import info.mudbourn.mmsdungeons.net.MarketPayload;
import info.mudbourn.mmseconomy.economy.Currency;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

public final class MarketScreen extends Screen {

    private static final int BUTTON_WIDTH = 74;
    private static final int BOX_WIDTH = 60;
    private static final int MARGIN = 4;
    private static final int OFFICER_COLUMNS = 5;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int GREEN = 0xFF55FF55;
    private static final int RED = 0xFFFF5555;

    private final Screen parent;
    private MarketPayload state;
    private boolean officerPage;
    private MarketList list;
    private EditBox count;
    private EditBox value;
    private Button confirm;
    private Button pay;
    private Button buy;
    private Button trade;
    private String countText = "1";
    private String valueText = "";

    private MarketScreen(
        Screen parent,
        MarketPayload state
    ) {
        super(Component.translatable("gui.mms_dungeons.market"));
        this.parent = parent;
        this.state = state;
    }

    static void receive(
        Minecraft client,
        MarketPayload payload
    ) {
        Screen screen = client.gui.screen();
        boolean answer = !payload.notice().isEmpty() || !payload.deal().isEmpty();

        if (screen instanceof MarketScreen market) {
            market.show(payload);
        } else if (screen instanceof QuestBoardScreen || !answer && (screen == null || screen instanceof ChatScreen)) {
            client.setScreenAndShow(new MarketScreen(
                screen instanceof QuestBoardScreen ? screen : null,
                payload
            ));
        } else {
            if (!payload.notice().isEmpty()) {
                client.player.sendSystemMessage(Component.literal(payload.notice()));
            }

            if (!payload.deal().isEmpty()) {
                payload.deal().forEach(line -> client.player.sendSystemMessage(Component.literal(line)));
                client.player.sendSystemMessage(Component.translatable(
                    "gui.mms_dungeons.market.confirm_typed",
                    payload.dealId()
                ));
            }
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    private void show(MarketPayload payload) {
        boolean rebuild = payload.officer() != state.officer();

        state = payload;

        if (rebuild) {
            officerPage &= payload.officer();
            rebuildWidgets();
        } else {
            list.setRows(
                payload.rows(),
                officerPage
            );
        }
    }

    @Override
    protected void init() {
        list = addRenderableWidget(new MarketList(
            minecraft,
            width,
            height - 140,
            34
        ));
        list.setRows(
            state.rows(),
            officerPage
        );

        int actions = height - 68;
        int tradeButtons = state.terms().council() ? 3 : 2;

        buy = null;
        trade = null;

        count = box(
            "count",
            officerPage ? officerLeft() : rowLeft(tradeButtons),
            actions,
            countText,
            text -> countText = text
        );

        if (officerPage) {
            officerWidgets(actions);
        } else {
            trade = addRenderableWidget(button(
                "trade",
                rowLeft(tradeButtons) + BOX_WIDTH + 4,
                actions,
                this::trade
            ));

            if (state.terms().council()) {
                buy = addRenderableWidget(button(
                    "buy",
                    rowLeft(tradeButtons) + BOX_WIDTH + 4 + BUTTON_WIDTH + 4,
                    actions,
                    this::buy
                ));
            }
        }

        int bottom = height - 24;

        addRenderableWidget(button(
            "back",
            rowLeft(4),
            bottom,
            this::onClose
        ));
        confirm = addRenderableWidget(button(
            "confirm",
            rowLeft(4) + (BUTTON_WIDTH + 4),
            bottom,
            () -> send("market confirm " + state.dealId())
        ));
        pay = addRenderableWidget(button(
            "pay",
            rowLeft(4) + (BUTTON_WIDTH + 4) * 2,
            bottom,
            () -> send("quota pay " + Currency.format(state.terms().penalty()).substring(1))
        ));

        Button page = addRenderableWidget(button(
            officerPage ? "page.trade" : "page.officer",
            rowLeft(4) + (BUTTON_WIDTH + 4) * 3,
            bottom,
            () -> {
                officerPage = !officerPage;
                rebuildWidgets();
            }
        ));
        page.visible = state.officer();
    }

    private void officerWidgets(int actions) {
        int step = officerButtonWidth() + 4;
        int left = officerLeft() + BOX_WIDTH + 4;

        officerAction(
            "stock.sell",
            left,
            actions,
            () -> stock("sell")
        );
        officerAction(
            "stock.buy",
            left + step,
            actions,
            () -> stock("buy")
        );
        officerAction(
            "route",
            left + step * 2,
            actions,
            this::route
        );
        officerAction(
            "limit",
            left + step * 3,
            actions,
            () -> onSelected(row -> send("limit " + row.item() + " " + countText))
        );
        officerAction(
            "unwant",
            left + step * 4,
            actions,
            () -> onSelected(row -> send("wanted remove " + row.item()))
        );

        int settings = height - 46;

        value = box(
            "value",
            officerLeft(),
            settings,
            valueText,
            text -> valueText = text
        );
        officerAction(
            "want",
            left,
            settings,
            this::want
        );
        officerAction(
            "share",
            left + step,
            settings,
            () -> send("share " + valueText)
        );
        officerAction(
            "reserve",
            left + step * 2,
            settings,
            () -> send("reserve " + valueText)
        );
        officerAction(
            "penalty",
            left + step * 3,
            settings,
            () -> send("penalty " + valueText)
        );
        officerAction(
            "quota",
            left + step * 4,
            settings,
            () -> send("setquota " + valueText)
        );
    }

    private int officerButtonWidth() {
        return Math.min(
            BUTTON_WIDTH,
            (width - MARGIN * 2 - BOX_WIDTH - 4 * OFFICER_COLUMNS) / OFFICER_COLUMNS
        );
    }

    private int officerLeft() {
        return (width - BOX_WIDTH - (officerButtonWidth() + 4) * OFFICER_COLUMNS) / 2;
    }

    private void officerAction(
        String key,
        int x,
        int y,
        Runnable press
    ) {
        addRenderableWidget(button(
            key,
            x,
            y,
            press
        )).setWidth(officerButtonWidth());
    }

    private int rowLeft(int buttons) {
        int rowWidth = buttons == 4
            ? (BUTTON_WIDTH + 4) * 4 - 4
            : BOX_WIDTH + (BUTTON_WIDTH + 4) * (buttons - 1);

        return (width - rowWidth) / 2;
    }

    private EditBox box(
        String key,
        int x,
        int y,
        String text,
        Consumer<String> changed
    ) {
        EditBox box = new EditBox(
            font,
            x,
            y,
            BOX_WIDTH,
            20,
            Component.translatable("gui.mms_dungeons.market." + key)
        );
        box.setHint(Component.translatable("gui.mms_dungeons.market." + key));
        box.setValue(text);
        box.setResponder(changed);

        return addRenderableWidget(box);
    }

    private Button button(
        String key,
        int x,
        int y,
        Runnable press
    ) {
        return Button.builder(
                Component.translatable("gui.mms_dungeons.market." + key),
                pressed -> press.run()
            )
            .bounds(
                x,
                y,
                BUTTON_WIDTH,
                20
            )
            .build();
    }

    private void send(String command) {
        minecraft.player.connection.sendCommand("guild " + command);
    }

    private void onSelected(Consumer<MarketPayload.Row> action) {
        MarketPayload.Row row = list.selectedRow();

        if (row != null) {
            action.accept(row);
        }
    }

    private void trade() {
        onSelected(row -> {
            String kind = row.wantedPrice() > 0L ? "order" : "handin";

            send("market " + kind + " " + row.item() + " " + countText);
        });
    }

    private void buy() {
        onSelected(row -> send("market buy " + row.item() + " " + countText));
    }

    private void stock(String direction) {
        onSelected(row -> send("stock " + direction + " " + row.item() + " " + countText));
    }

    private void route() {
        onSelected(row -> send("route " + row.item() + (row.kept() ? " sent" : " kept")));
    }

    private void want() {
        if (!minecraft.player.getMainHandItem().isEmpty()) {
            String item = BuiltInRegistries.ITEM.getKey(minecraft.player.getMainHandItem().getItem()).toString();

            send("wanted add " + item + " " + valueText + " " + countText);
        }
    }

    @Override
    public void extractRenderState(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        float partialTick
    ) {
        MarketPayload.Terms terms = state.terms();

        confirm.active = !state.deal().isEmpty();
        pay.visible = terms.shortfall() > 0L;

        MarketPayload.Row selected = list.selectedRow();

        if (buy != null) {
            buy.active = selected != null && selected.buyPrice() > 0L;
        }

        if (trade != null) {
            trade.active = selected == null || !selected.always();
        }

        super.extractRenderState(
            graphics,
            mouseX,
            mouseY,
            partialTick
        );
        graphics.centeredText(
            font,
            title,
            width / 2,
            8,
            WHITE
        );
        graphics.centeredText(
            font,
            summary(terms),
            width / 2,
            20,
            GRAY
        );

        int y = height - 102;

        if (!state.notice().isEmpty()) {
            graphics.centeredText(
                font,
                state.notice(),
                width / 2,
                y,
                state.failed() ? RED : GREEN
            );
        }

        for (String line : state.deal()) {
            y += 10;
            graphics.centeredText(
                font,
                line,
                width / 2,
                y,
                WHITE
            );
        }
    }

    private Component summary(MarketPayload.Terms terms) {
        if (terms.council()) {
            return Component.translatable("gui.mms_dungeons.market.terms.council");
        }

        if (officerPage) {
            return Component.translatable(
                "gui.mms_dungeons.market.terms.officer",
                Currency.format(terms.treasury()),
                Currency.format(terms.reserve()),
                terms.share(),
                terms.penaltyPercent()
            );
        }

        if (terms.shortfall() > 0L) {
            return Component.translatable(
                "gui.mms_dungeons.market.terms.owed",
                Currency.format(terms.shortfall()),
                Currency.format(terms.penalty())
            );
        }

        return Component.translatable(
            "gui.mms_dungeons.market.terms",
            terms.share(),
            Currency.format(terms.handed()),
            Currency.format(terms.quota()),
            terms.daysLeft()
        );
    }
}
