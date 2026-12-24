package info.mudbourn.mmsdungeons.client.expedition;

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
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class ExpeditionScreen extends PanelScreen {

    private static final int BUTTON_WIDTH = 54;
    private static final int WIDE_BUTTON_WIDTH = 100;
    private static final int DROPDOWN_WIDTH = 110;
    private static final int ENOUGH = 0xFFFFFFFF;
    private static final int SHORT = 0xFFFF5555;

    private ExpeditionMenuPayload state;
    private String selected = "";
    private String difficulty = "";
    private boolean caverns;

    private ExpeditionScreen(ExpeditionMenuPayload state) {
        super(
            Component.translatable("gui.mms_dungeons.expedition_menu"),
            null
        );
        this.state = state;
        state.running().ifPresent(running -> {
            selected = running.dungeon();
            difficulty = running.difficulty();
        });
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

    private static Component dungeonName(String dungeon) {
        return Component.translatable("dungeon." + dungeon);
    }

    private static Component difficultyName(String id) {
        return Component.translatable("dungeonz.difficulty." + id);
    }

    private static SettingRow note(Component message) {
        return new SettingRow(
            message,
            null,
            null
        );
    }

    private ExpeditionMenuPayload.Entry entry() {
        return state.dungeons()
            .stream()
            .filter(each -> each.dungeon().equals(selected))
            .findFirst()
            .orElseGet(() -> state.dungeons().isEmpty() ? null : state.dungeons().getFirst());
    }

    private ExpeditionMenuPayload.Difficulty chosen() {
        ExpeditionMenuPayload.Entry entry = entry();

        if (entry == null || entry.difficulties().isEmpty()) {
            return null;
        }

        return entry.difficulties()
            .stream()
            .filter(each -> each.id().equals(difficulty))
            .findFirst()
            .orElse(entry.difficulties().getFirst());
    }

    private void select(
        String dungeon,
        boolean toCaverns
    ) {
        selected = dungeon;
        caverns = toCaverns;
        rebuildWidgets();
    }

    private void send(
        ExpeditionActionPayload.Action action,
        String dungeon,
        String difficultyId
    ) {
        ClientPlayNetworking.send(new ExpeditionActionPayload(
            action,
            dungeon,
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

        for (ExpeditionMenuPayload.Entry each : state.dungeons()) {
            rows.add(new NavRow(new NavButton(
                dungeonName(each.dungeon()),
                BUTTON_WIDTH,
                false,
                () -> !caverns && entry() != null && entry().dungeon().equals(each.dungeon()),
                () -> select(
                    each.dungeon(),
                    false
                )
            )));
        }

        rows.add(new NavRow(new NavButton(
            text("caverns"),
            BUTTON_WIDTH,
            false,
            () -> caverns,
            () -> select(
                selected,
                true
            )
        )));

        return rows;
    }

    @Override
    protected List<RowList.Row> content() {
        List<RowList.Row> rows = new ArrayList<>();
        state.notice().ifPresent(notice -> rows.add(note(notice)));

        if (caverns) {
            rows.add(new HeaderRow(text("caverns")));
            rows.add(note(text("caverns.description")));

            return rows;
        }

        ExpeditionMenuPayload.Entry entry = entry();

        if (entry == null) {
            rows.add(note(text("none")));

            return rows;
        }

        state.running().ifPresent(running -> rows.add(note(text(
            "running",
            dungeonName(running.dungeon()),
            difficultyName(running.difficulty())
        ))));
        rows.add(new HeaderRow(dungeonName(entry.dungeon())));
        description(entry.dungeon()).forEach(line -> rows.add(note(line)));
        rows.add(new SettingRow(
            text("group_size"),
            text(
                "group_size.value",
                entry.minSize(),
                entry.maxSize()
            ),
            null
        ));

        if (entry.cooldownSeconds() > 0) {
            rows.add(note(text(
                "cooldown",
                entry.cooldownSeconds() / 3600,
                entry.cooldownSeconds() / 60 % 60,
                entry.cooldownSeconds() % 60
            )));
        }

        ExpeditionMenuPayload.Difficulty chosen = chosen();

        if (chosen == null) {
            return rows;
        }

        rows.add(new SettingRow(
            Component.translatable("dungeonz.difficulty"),
            null,
            null,
            difficultyDropdown(entry)
        ));

        if (state.running().isEmpty()) {
            chosen.startProblem().ifPresent(problem -> rows.add(note(problem)));
        } else {
            state.running()
                .flatMap(ExpeditionMenuPayload.Running::joinProblem)
                .ifPresent(problem -> rows.add(note(problem)));
        }

        addItems(
            rows,
            chosen
        );
        rows.add(new HeaderRow(text("party")));

        for (ExpeditionMenuPayload.Member member : chosen.members()) {
            rows.add(new SettingRow(
                Component.literal(member.name()),
                member.problem().orElse(text("ready")),
                null
            ));
        }

        return rows;
    }

    private Dropdown<String> difficultyDropdown(ExpeditionMenuPayload.Entry entry) {
        return new Dropdown<>(
            this,
            DROPDOWN_WIDTH,
            () -> entry.difficulties()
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

    private static void addItems(
        List<RowList.Row> rows,
        ExpeditionMenuPayload.Difficulty chosen
    ) {
        if (!chosen.required().isEmpty()) {
            rows.add(new HeaderRow(text("required")));

            for (ExpeditionMenuPayload.Required required : chosen.required()) {
                rows.add(new ItemRow(
                    required.stack(),
                    text(
                        "required.value",
                        required.stack().getHoverName(),
                        required.held(),
                        required.stack().getCount()
                    ),
                    required.held() >= required.stack().getCount() ? ENOUGH : SHORT
                ));
            }
        }

        if (!chosen.loot().isEmpty()) {
            rows.add(new HeaderRow(text("loot")));
            rows.add(new LootRow(chosen.loot()));
        }
    }

    private static List<Component> description(String dungeon) {
        List<Component> lines = new ArrayList<>();
        String prefix = "dungeon." + dungeon + ".description.";

        for (int number = 1; Language.getInstance().has(prefix + number); number++) {
            if (!Language.getInstance().getOrDefault(prefix + number).isBlank()) {
                lines.add(Component.translatable(prefix + number));
            }
        }

        if (!lines.isEmpty() && lines.getLast().getString().endsWith(":")) {
            lines.removeLast();
        }

        return lines;
    }

    @Override
    protected List<AbstractWidget> footer() {
        List<AbstractWidget> buttons = new ArrayList<>();

        if (caverns) {
            buttons.add(new LiveButton(
                WIDE_BUTTON_WIDTH,
                () -> text("enter"),
                () -> {
                    send(
                        ExpeditionActionPayload.Action.CAVERNS,
                        "",
                        ""
                    );
                    onClose();
                }
            ));
        } else if (state.running().isPresent()) {
            buttons.add(new LiveButton(
                WIDE_BUTTON_WIDTH,
                () -> text("join"),
                () -> send(
                    ExpeditionActionPayload.Action.JOIN,
                    "",
                    ""
                )
            )
                .enabledWhen(() -> state.running().flatMap(ExpeditionMenuPayload.Running::joinProblem).isEmpty())
                .hint(() -> state.running().flatMap(ExpeditionMenuPayload.Running::joinProblem).orElse(null)));
        } else {
            buttons.add(new LiveButton(
                WIDE_BUTTON_WIDTH,
                () -> text("start"),
                () -> send(
                    ExpeditionActionPayload.Action.START,
                    entry().dungeon(),
                    chosen().id()
                )
            )
                .enabledWhen(() -> chosen() != null && chosen().startProblem().isEmpty())
                .hint(() -> chosen() == null ? null : chosen().startProblem().orElse(null)));
        }

        buttons.add(new LiveButton(
            WIDE_BUTTON_WIDTH,
            () -> Component.translatable("gui.mms_dungeons.expedition.close"),
            this::onClose
        ));

        return buttons;
    }
}
