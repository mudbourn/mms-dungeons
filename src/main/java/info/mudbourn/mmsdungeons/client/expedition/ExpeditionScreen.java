package info.mudbourn.mmsdungeons.client.expedition;

import info.mudbourn.mmsdungeons.client.leaderboard.LeaderboardScreen;
import info.mudbourn.mmsdungeons.expedition.Difficulties;
import info.mudbourn.mmsdungeons.net.BestiaryGroup;
import info.mudbourn.mmsdungeons.net.ExpeditionActionPayload;
import info.mudbourn.mmsdungeons.net.ExpeditionMenuPayload;
import info.mudbourn.mmsrendercommon.client.panel.Dropdown;
import info.mudbourn.mmsrendercommon.client.panel.HeaderRow;
import info.mudbourn.mmsrendercommon.client.panel.LiveButton;
import info.mudbourn.mmsrendercommon.client.panel.NavButton;
import info.mudbourn.mmsrendercommon.client.panel.NavRow;
import info.mudbourn.mmsrendercommon.client.panel.PanelScreen;
import info.mudbourn.mmsrendercommon.client.panel.RowList;
import info.mudbourn.mmsrendercommon.client.panel.SettingRow;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class ExpeditionScreen extends PanelScreen {

    private static final int BUTTON_WIDTH = 62;
    private static final int WIDE_BUTTON_WIDTH = 100;
    private static final int DROPDOWN_WIDTH = 110;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDateTime(
        FormatStyle.MEDIUM,
        FormatStyle.SHORT
    );

    private enum Page {
        DUNGEON,
        CAVERNS,
        AERIAL,
        BESTIARY
    }

    private ExpeditionMenuPayload state;
    private String difficulty = "";
    private Page page = Page.DUNGEON;
    private boolean confirming;

    private ExpeditionScreen(ExpeditionMenuPayload state) {
        super(
            Component.translatable("gui.mms_dungeons.expedition_menu"),
            null
        );
        this.state = state;
    }

    public static void receive(
        Minecraft client,
        ExpeditionMenuPayload payload
    ) {
        if (client.gui.screen() instanceof ExpeditionScreen screen) {
            screen.state = payload;
            screen.rebuildWidgets();
        } else if (payload.open()) {
            client.setScreenAndShow(new ExpeditionScreen(payload));
        }
    }

    private static MutableComponent text(
        String key,
        Object... values
    ) {
        return Component.translatable(
            "gui.mms_dungeons.expedition." + key,
            values
        );
    }

    private static Component difficultyName(String id) {
        return Difficulties.name(id);
    }

    private static SettingRow note(Component message) {
        return new SettingRow(
            message,
            null,
            null
        );
    }

    private ExpeditionMenuPayload.Difficulty chosen() {
        return state.difficulties()
            .stream()
            .filter(each -> each.id().equals(difficulty))
            .findFirst()
            .orElseGet(() -> state.difficulties().isEmpty() ? null : state.difficulties().getFirst());
    }

    private void send(
        ExpeditionActionPayload.Action action,
        String difficultyId
    ) {
        ClientPlayNetworking.send(new ExpeditionActionPayload(
            action,
            difficultyId
        ));
    }

    @Override
    protected int buildHeader() {
        return BAR_HEIGHT;
    }

    @Override
    protected List<NavRow> navigation() {
        List<NavRow> rows = new ArrayList<>();

        for (Page each : Page.values()) {
            rows.add(new NavRow(new NavButton(
                text("type." + each.name().toLowerCase(Locale.ROOT)),
                BUTTON_WIDTH,
                false,
                () -> page == each,
                () -> {
                    page = each;
                    confirming = false;
                    rebuildWidgets();
                }
            )));
        }

        return rows;
    }

    @Override
    protected List<RowList.Row> content() {
        List<RowList.Row> rows = new ArrayList<>();
        state.notice().ifPresent(notice -> rows.add(note(notice)));

        if (page != Page.BESTIARY) {
            rows.add(new HeaderRow(text("type." + page.name().toLowerCase(Locale.ROOT))));
        }

        switch (page) {
            case DUNGEON -> dungeon(rows);
            case CAVERNS -> rows.add(note(text("caverns.description")));
            case AERIAL -> aerial(rows);
            case BESTIARY -> bestiary(rows);
        }

        return rows;
    }

    private void dungeon(List<RowList.Row> rows) {
        ExpeditionMenuPayload.Difficulty chosen = chosen();

        if (chosen == null) {
            rows.add(note(text("none")));

            return;
        }

        rows.add(new SettingRow(
            Component.translatable("gui.mms_dungeons.tier.row"),
            null,
            null,
            difficultyDropdown()
        ));
        rows.add(new SettingRow(
            text("group_size"),
            text(
                "group_size.value",
                chosen.minSize(),
                chosen.maxSize()
            ),
            null
        ));
        rows.add(new SettingRow(
            text("rank.own"),
            state.rank(),
            text("rank.help")
        ));
        chosen.locked()
            .or(chosen::startProblem)
            .ifPresent(problem -> rows.add(note(problem)));

        if (!chosen.loot().isEmpty()) {
            rows.add(new HeaderRow(text("loot")));
            rows.add(new LootRow(chosen.loot()));
        }

        party(
            rows,
            state.party()
        );
    }

    private void aerial(List<RowList.Row> rows) {
        rows.add(note(text("aerial.description")));
        rows.add(new SettingRow(
            text("aerial.regrowth"),
            regrowth(state.aerial().regrowsAt()),
            null
        ));

        if (state.aerial().firstTrip()) {
            rows.add(note(text(confirming ? "aerial.confirm" : "aerial.first_trip")));
        }

        state.aerial()
            .locked()
            .or(state.aerial()::problem)
            .ifPresent(problem -> rows.add(note(problem)));
        party(
            rows,
            state.aerial().party()
        );
    }

    private static Component regrowth(long time) {
        return time <= System.currentTimeMillis()
            ? text("aerial.regrowth.due")
            : Component.literal(DATE.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())));
    }

    private void enterAerialHell() {
        if (state.aerial().firstTrip() && !confirming) {
            confirming = true;
            rebuildWidgets();

            return;
        }

        send(
            ExpeditionActionPayload.Action.AERIAL,
            ""
        );
    }

    private void bestiary(List<RowList.Row> rows) {
        for (BestiaryGroup group : state.bestiary()) {
            rows.add(new HeaderRow(BestiaryRow.text(
                "progress",
                BestiaryRow.text("group." + group.name()),
                group.met(),
                group.entries().size()
            )));

            group.entries().forEach(entry -> rows.add(new BestiaryRow(
                entry,
                group.bosses()
            )));
        }
    }

    private static void party(
        List<RowList.Row> rows,
        List<ExpeditionMenuPayload.Member> members
    ) {
        rows.add(new HeaderRow(text("party")));

        for (ExpeditionMenuPayload.Member member : members) {
            rows.add(new SettingRow(
                Component.literal(member.name()),
                member.problem().orElse(text("ready")),
                null
            ));
        }
    }

    private Dropdown<String> difficultyDropdown() {
        return new Dropdown<>(
            this,
            DROPDOWN_WIDTH,
            () -> state.difficulties()
                .stream()
                .map(ExpeditionMenuPayload.Difficulty::id)
                .toList(),
            () -> chosen().id(),
            ExpeditionScreen::difficultyName,
            id -> {
                difficulty = id;
                rebuildWidgets();
            }
        );
    }

    @Override
    protected List<AbstractWidget> footer() {
        List<AbstractWidget> buttons = new ArrayList<>();

        if (page == Page.CAVERNS) {
            buttons.add(new LiveButton(
                WIDE_BUTTON_WIDTH,
                () -> text("enter"),
                () -> {
                    send(
                        ExpeditionActionPayload.Action.CAVERNS,
                        ""
                    );
                    onClose();
                }
            ));
        } else if (page == Page.AERIAL) {
            buttons.add(new LiveButton(
                WIDE_BUTTON_WIDTH,
                () -> text(confirming ? "enter_anyway" : "enter"),
                this::enterAerialHell
            )
                .enabledWhen(() -> state.aerial().problem().isEmpty())
                .hint(() -> state.aerial().problem().orElse(null)));
        } else if (page == Page.DUNGEON) {
            if (state.joinable()) {
                buttons.add(new LiveButton(
                    WIDE_BUTTON_WIDTH,
                    () -> text("join"),
                    () -> send(
                        ExpeditionActionPayload.Action.JOIN,
                        ""
                    )
                ));
            }

            buttons.add(new LiveButton(
                WIDE_BUTTON_WIDTH,
                () -> text("start"),
                () -> send(
                    ExpeditionActionPayload.Action.START,
                    chosen().id()
                )
            )
                .enabledWhen(() -> chosen() != null && chosen().startProblem().isEmpty())
                .hint(() -> chosen() == null ? null : chosen().startProblem().orElse(null)));
        }

        buttons.add(LeaderboardScreen.button());

        buttons.add(new LiveButton(
            WIDE_BUTTON_WIDTH,
            () -> Component.translatable("gui.mms_dungeons.expedition.close"),
            this::onClose
        ));

        return buttons;
    }
}
