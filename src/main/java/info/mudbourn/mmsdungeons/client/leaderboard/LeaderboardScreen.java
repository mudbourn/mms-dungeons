package info.mudbourn.mmsdungeons.client.leaderboard;

import info.mudbourn.mmsdungeons.guild.ExpeditionNames;
import info.mudbourn.mmsdungeons.net.LeaderboardPayload;
import info.mudbourn.mmsdungeons.net.LeaderboardRequestPayload;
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
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;

public final class LeaderboardScreen extends PanelScreen {

    private static final int BUTTON_WIDTH = 100;
    private static final int DROPDOWN_WIDTH = 110;
    private static String dungeon = "";
    private static String difficulty = "";

    private LeaderboardPayload state;

    private LeaderboardScreen(
        LeaderboardPayload state,
        Screen parent
    ) {
        super(
            Component.translatable("gui.mms_dungeons.leaderboard"),
            parent
        );
        this.state = state;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
            LeaderboardPayload.TYPE,
            (payload, context) -> context.client().execute(() -> receive(
                context.client(),
                payload
            ))
        );
    }

    public static LiveButton button() {
        return new LiveButton(
            BUTTON_WIDTH,
            () -> Component.translatable("gui.mms_dungeons.leaderboard"),
            () -> ClientPlayNetworking.send(new LeaderboardRequestPayload())
        );
    }

    private static void receive(
        Minecraft client,
        LeaderboardPayload payload
    ) {
        if (client.gui.screen() instanceof LeaderboardScreen screen) {
            screen.state = payload;
            screen.rebuildWidgets();
        } else {
            client.setScreenAndShow(new LeaderboardScreen(
                payload,
                client.gui.screen()
            ));
        }
    }

    private List<String> dungeons() {
        return state.boards()
            .stream()
            .map(LeaderboardPayload.Board::dungeon)
            .distinct()
            .toList();
    }

    private String chosenDungeon() {
        return dungeons().contains(dungeon) ? dungeon : dungeons().getFirst();
    }

    private List<String> difficulties() {
        return state.boards()
            .stream()
            .filter(board -> board.dungeon().equals(chosenDungeon()))
            .map(LeaderboardPayload.Board::difficulty)
            .toList();
    }

    private String chosenDifficulty() {
        return difficulties().contains(difficulty) ? difficulty : difficulties().getFirst();
    }

    private List<LeaderboardPayload.Row> rows() {
        return state.boards()
            .stream()
            .filter(board -> board.dungeon().equals(chosenDungeon()) && board.difficulty().equals(chosenDifficulty()))
            .findFirst()
            .map(LeaderboardPayload.Board::rows)
            .orElse(List.of());
    }

    @Override
    protected int buildHeader() {
        return BAR_HEIGHT;
    }

    @Override
    protected List<NavRow> navigation() {
        return dungeons()
            .stream()
            .map(each -> new NavRow(new NavButton(
                ExpeditionNames.dungeon(each),
                BUTTON_WIDTH,
                false,
                () -> chosenDungeon().equals(each),
                () -> {
                    dungeon = each;
                    rebuildWidgets();
                }
            )))
            .toList();
    }

    @Override
    protected List<RowList.Row> content() {
        List<RowList.Row> content = new ArrayList<>();
        List<LeaderboardPayload.Row> rows = rows();

        content.add(new SettingRow(
            Component.translatable("gui.mms_dungeons.tier.row"),
            null,
            null,
            new Dropdown<>(
                this,
                DROPDOWN_WIDTH,
                this::difficulties,
                this::chosenDifficulty,
                ExpeditionNames::difficulty,
                id -> {
                    difficulty = id;
                    rebuildWidgets();
                }
            )
        ));

        content.add(new HeaderRow(ExpeditionNames.dungeon(chosenDungeon())));

        if (rows.isEmpty()) {
            content.add(new SettingRow(
                Component.translatable("gui.mms_dungeons.leaderboard.empty"),
                null,
                null
            ));
        }

        for (int index = 0; index < rows.size(); index++) {
            content.add(row(
                index + 1,
                rows.get(index)
            ));
        }

        return content;
    }

    private static SettingRow row(
        int place,
        LeaderboardPayload.Row row
    ) {
        List<Component> tooltip = new ArrayList<>(row.result().details());

        tooltip.add(Component.translatable(
            "gui.mms_dungeons.leaderboard.party",
            String.join(
                ", ",
                row.result().members()
            )
        ));

        return new SettingRow(
            Component.translatable(
                row.own() ? "gui.mms_dungeons.leaderboard.own_row" : "gui.mms_dungeons.leaderboard.row",
                place,
                row.identity().badge(),
                row.guild()
            ),
            Component.translatable(
                "gui.mms_dungeons.leaderboard.result",
                row.result().tier().label(),
                row.result().points(),
                row.result().time()
            ),
            ComponentUtils.formatList(
                tooltip,
                CommonComponents.NEW_LINE
            )
        );
    }

    @Override
    protected List<AbstractWidget> footer() {
        return List.of(new LiveButton(
            BUTTON_WIDTH,
            () -> CommonComponents.GUI_DONE,
            this::onClose
        ));
    }
}
