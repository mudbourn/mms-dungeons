package info.mudbourn.mmsdungeons.client.guild;

import info.mudbourn.mmsdungeons.client.leaderboard.LeaderboardScreen;
import info.mudbourn.mmsdungeons.expedition.RunResult;
import info.mudbourn.mmsdungeons.guild.ExpeditionNames;
import info.mudbourn.mmsdungeons.guild.GuildClear;
import info.mudbourn.mmsdungeons.guild.GuildColor;
import info.mudbourn.mmsdungeons.guild.GuildEmblem;
import info.mudbourn.mmsdungeons.guild.GuildIdentity;
import info.mudbourn.mmsdungeons.guild.GuildRank;
import info.mudbourn.mmsdungeons.net.GuildMenuActionPayload;
import info.mudbourn.mmsdungeons.net.GuildMenuPayload;
import info.mudbourn.mmseconomy.economy.Currency;
import info.mudbourn.mmsrendercommon.client.panel.Dropdown;
import info.mudbourn.mmsrendercommon.client.panel.HeaderRow;
import info.mudbourn.mmsrendercommon.client.panel.LiveButton;
import info.mudbourn.mmsrendercommon.client.panel.NavButton;
import info.mudbourn.mmsrendercommon.client.panel.NavRow;
import info.mudbourn.mmsrendercommon.client.panel.PanelScreen;
import info.mudbourn.mmsrendercommon.client.panel.RowList;
import info.mudbourn.mmsrendercommon.client.panel.SettingRow;
import info.mudbourn.mmsrendercommon.client.panel.ValueBox;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.Nullable;

public final class GuildMenuScreen extends PanelScreen {

    private static final int TAB_WIDTH = 76;
    private static final int SEARCH_WIDTH = 120;
    private static final int BUTTON_WIDTH = 54;
    private static final int MOVE_BUTTON_WIDTH = 20;
    private static final int WIDE_BUTTON_WIDTH = 100;
    private static final int RANK_WIDTH = 84;
    private static final int DROPDOWN_WIDTH = 130;
    private static final int MONEY_WIDTH = 70;
    private static final int TEXT_WIDTH = 150;
    private static final int NAME_LENGTH = 32;
    private static final int MAX_COMMISSION = 50;
    private static final int MONEY_LENGTH = 12;

    private @Nullable GuildMenuPayload state;
    private @Nullable Object shownState;
    private Page page = Page.OVERVIEW;
    private boolean ownTab;

    public GuildMenuScreen(@Nullable Screen parent) {
        super(
            Component.translatable("gui.mms_dungeons.guild_menu"),
            parent
        );
    }

    static void receive(
        Minecraft client,
        GuildMenuPayload payload
    ) {
        if (client.gui.screen() instanceof GuildMenuScreen screen) {
            screen.show(payload);
        }
    }

    private static void send(String command) {
        ClientPlayNetworking.send(new GuildMenuActionPayload(command));
    }

    private static String quoted(String text) {
        String escaped = text.replace(
            "\\",
            "\\\\"
        ).replace(
            "\"",
            "\\\""
        );

        return "\"" + escaped + "\"";
    }

    private static MutableComponent text(
        String key,
        Object... values
    ) {
        return Component.translatable(
            "gui.mms_dungeons.guild." + key,
            values
        );
    }

    private void show(GuildMenuPayload payload) {
        boolean joined = payload.mine() >= 0 && (state == null || state.mine() < 0);

        state = payload;
        ownTab = payload.mine() >= 0 && (ownTab || joined);
        rebuild();
    }

    private void rebuild() {
        shownState = liveState();
        rebuildWidgets();
    }

    private @Nullable Object liveState() {
        if (!ownTab || page != Page.LAND || !GuildLand.available()) {
            return null;
        }

        return Arrays.asList(
            GuildLand.claimed(),
            GuildLand.chunk(),
            GuildLand.chunkOwner(),
            GuildLand.ownsChunk(),
            GuildLand.subclaims()
        );
    }

    private void selectTab(boolean own) {
        ownTab = own;
        clearQuery();
        rebuild();
    }

    private void selectPage(Page next) {
        page = next;
        rebuild();
    }

    private GuildMenuPayload.Row guild() {
        return state.guilds().get(state.mine());
    }

    private boolean ranked(GuildRank needed) {
        return state.rank().filter(rank -> rank.atLeast(needed)).isPresent();
    }

    private void confirm(
        Component question,
        Component detail,
        String command
    ) {
        minecraft.setScreenAndShow(new ConfirmScreen(
            accepted -> {
                minecraft.setScreenAndShow(this);

                if (accepted) {
                    send(command);
                }
            },
            question,
            detail
        ));
    }

    @Override
    protected void init() {
        if (state == null) {
            send("");
        }

        super.init();
    }

    @Override
    public void tick() {
        if (!Objects.equals(
            liveState(),
            shownState
        )) {
            rebuild();
        }

        super.tick();
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    protected int buildHeader() {
        if (state == null) {
            return BAR_HEIGHT;
        }

        addTab(
            text("tab.all"),
            GAP,
            false
        );

        if (state.mine() >= 0) {
            addTab(
                text("tab.mine"),
                GAP + TAB_WIDTH,
                true
            );
        }

        if (!ownTab) {
            addSearch(
                width - SEARCH_WIDTH - GAP,
                GAP,
                SEARCH_WIDTH
            );
        }

        return BAR_HEIGHT;
    }

    private void addTab(
        Component label,
        int x,
        boolean own
    ) {
        NavButton button = new NavButton(
            label,
            TAB_WIDTH,
            true,
            () -> ownTab == own,
            () -> selectTab(own)
        );
        button.setPosition(
            x,
            GAP
        );
        addRenderableWidget(button);
    }

    @Override
    protected List<NavRow> navigation() {
        if (!ownTab) {
            return List.of();
        }

        List<Page> pages = pages();

        if (!pages.contains(page)) {
            page = Page.OVERVIEW;
        }

        return pages.stream()
            .map(each -> new NavRow(new NavButton(
                each.label(),
                BUTTON_WIDTH,
                false,
                () -> each == page,
                () -> selectPage(each)
            )))
            .toList();
    }

    private List<Page> pages() {
        List<Page> pages = new ArrayList<>(List.of(
            Page.OVERVIEW,
            Page.MEMBERS,
            Page.LAND,
            Page.MONEY,
            Page.EXPEDITIONS
        ));

        if (ranked(GuildRank.OFFICER)) {
            pages.add(Page.BANISHED);
        }

        return pages;
    }

    @Override
    protected List<RowList.Row> content() {
        if (state == null) {
            return List.of(note(text("loading")));
        }

        if (!ownTab) {
            return allGuilds();
        }

        return switch (page) {
            case OVERVIEW -> overview();
            case MEMBERS -> members();
            case LAND -> land();
            case MONEY -> money();
            case EXPEDITIONS -> expeditions();
            case BANISHED -> banished();
        };
    }

    @Override
    protected List<AbstractWidget> footer() {
        return List.of(
            LeaderboardScreen.button(),
            new LiveButton(
                WIDE_BUTTON_WIDTH,
                () -> CommonComponents.GUI_DONE,
                this::onClose
            )
        );
    }

    private List<RowList.Row> allGuilds() {
        List<RowList.Row> rows = new ArrayList<>();
        boolean free = state.mine() < 0;

        if (free) {
            rows.add(submitRow(
                text("found"),
                text("found.detail"),
                text("found.button"),
                new ValueBox(
                    TEXT_WIDTH,
                    text("found"),
                    NAME_LENGTH,
                    () -> "",
                    name -> !name.isBlank(),
                    () -> true,
                    name -> send("found " + quoted(name.strip()))
                )
            ));
        }

        List<GuildMenuPayload.Row> shown = state.guilds().stream()
            .filter(guild -> guild.name().toLowerCase(Locale.ROOT).contains(query()))
            .toList();

        if (shown.isEmpty()) {
            rows.add(note(text(state.guilds().isEmpty() ? "none" : "no_match")));
        }

        for (GuildMenuPayload.Row guild : shown) {
            Component detail = text(
                guild.isPublic() ? "summary.public" : "summary",
                guild.master(),
                guild.members(),
                guild.fee()
            );

            if (!guild.isPublic()) {
                detail = text(
                    "summary.grade",
                    guild.grade(),
                    detail
                );
            }

            Component charter = guild.charter().isEmpty() ? null : Component.literal(guild.charter());

            rows.add(free
                ? new SettingRow(
                    titled(guild),
                    detail,
                    charter,
                    joinButton(guild)
                )
                : new SettingRow(
                    titled(guild),
                    detail,
                    charter
                ));
        }

        return rows;
    }

    private LiveButton joinButton(GuildMenuPayload.Row guild) {
        return button(
            "join",
            () -> confirm(
                guild.dues() > 0L
                    ? text(
                        "join.confirm.dues",
                        guild.name(),
                        guild.fee(),
                        Currency.format(guild.dues()),
                        guild.paydayDays()
                    )
                    : text(
                        "join.confirm",
                        guild.name(),
                        guild.fee()
                    ),
                guild.charter().isEmpty() ? text("charter.none") : Component.literal(guild.charter()),
                "join " + quoted(guild.commandName()) + " confirm"
            )
        );
    }

    private List<RowList.Row> overview() {
        List<RowList.Row> rows = new ArrayList<>();
        GuildMenuPayload.Row guild = guild();

        rows.add(new SettingRow(
            titled(guild),
            text(
                "led_by",
                guild.master(),
                guild.members()
            ),
            null
        ));

        state.rank().ifPresent(rank -> rows.add(new SettingRow(
            text(
                "your_rank",
                rankLabel(rank)
            ),
            text("rank." + rank.getSerializedName() + ".detail"),
            null
        )));

        rows.addAll(progress(guild));

        if (ranked(GuildRank.GUILDMASTER)) {
            rows.addAll(identity());
        }

        rows.add(new HeaderRow(text("charter")));
        rows.add(note(guild.charter().isEmpty() ? text("charter.none") : Component.literal(guild.charter())));

        if (ranked(GuildRank.OFFICER)) {
            rows.add(commandRow(
                "charter.edit",
                TEXT_WIDTH,
                state.status().charterLimit(),
                guild.charter(),
                charter -> !charter.isBlank(),
                charter -> "charter " + charter
            ));
        }

        if (state.status().canSucceed()) {
            rows.add(new SettingRow(
                text("succeed"),
                text(
                    "succeed.detail",
                    guild.master()
                ),
                null,
                button(
                    "succeed.button",
                    () -> confirm(
                        text(
                            "succeed.confirm",
                            guild.name()
                        ),
                        text(
                            "succeed.detail",
                            guild.master()
                        ),
                        "succeed"
                    )
                )
            ));
        }

        if (!guild.master().equals(minecraft.player.getGameProfile().name())) {
            rows.add(new SettingRow(
                text("leave"),
                null,
                null,
                button(
                    "leave.button",
                    () -> confirm(
                        text(
                            "leave.confirm",
                            guild.name()
                        ),
                        text("leave.detail"),
                        "leave"
                    )
                )
            ));
        }

        return rows;
    }

    private List<RowList.Row> progress(GuildMenuPayload.Row guild) {
        List<RowList.Row> rows = new ArrayList<>();
        GuildMenuPayload.Progress progress = state.progress();

        if (guild.isPublic()) {
            return rows;
        }

        rows.add(new SettingRow(
            text(
                "grade",
                guild.grade()
            ),
            progress.nextGrade().isEmpty() ? null : Component.literal(progress.nextGrade()),
            null
        ));

        if (progress.quota() > 0L) {
            rows.add(new SettingRow(
                text(
                    "quota",
                    Currency.format(progress.handed()),
                    Currency.format(progress.quota())
                ),
                text(
                    "quota.detail",
                    progress.daysLeft()
                ),
                null
            ));
        }

        if (progress.shortfall() > 0L) {
            rows.add(new SettingRow(
                text(
                    "quota.owed",
                    Currency.format(progress.shortfall())
                ),
                text(
                    "quota.owed.detail",
                    Currency.format(progress.penalty())
                ),
                null,
                button(
                    "quota.pay",
                    () -> send("quota pay " + Currency.format(progress.penalty()).substring(1))
                )
            ));
        }

        return rows;
    }

    private List<RowList.Row> identity() {
        GuildIdentity identity = guild().identity();

        return List.of(
            new HeaderRow(text("identity")),
            commandRow(
                "tag",
                MONEY_WIDTH,
                GuildIdentity.MAX_TAG_LENGTH,
                identity.tag(),
                GuildIdentity::validTag,
                tag -> "tag " + tag
            ),
            new EmblemRow(
                identity,
                Component.empty()
                    .append(identity.badge())
                    .append(" ")
                    .append(minecraft.player.getDisplayName())
            ),
            choiceRow(
                "emblem",
                List.of(GuildEmblem.values()),
                identity.emblem(),
                GuildMenuScreen::emblemLabel
            ),
            choiceRow(
                "color",
                GuildColor.READABLE,
                identity.color(),
                GuildMenuScreen::colorLabel
            ),
            symbolRow(identity),
            positionRow(identity),
            choiceRow(
                "symbolcolor",
                List.of(GuildColor.values()),
                identity.symbolColor(),
                GuildMenuScreen::colorLabel
            )
        );
    }

    private RowList.Row symbolRow(GuildIdentity identity) {
        List<Optional<GuildEmblem>> options = Stream.concat(
            Stream.of(Optional.<GuildEmblem>empty()),
            Arrays.stream(GuildEmblem.values()).map(Optional::of)
        ).toList();

        return new SettingRow(
            text("symbol"),
            text("symbol.detail"),
            null,
            new Dropdown<>(
                this,
                DROPDOWN_WIDTH,
                () -> options,
                identity::symbol,
                option -> option.map(GuildMenuScreen::emblemLabel).orElseGet(() -> text("symbol.none")),
                option -> send("symbol " + option.map(GuildEmblem::getSerializedName).orElse("none"))
            )
        );
    }

    private static RowList.Row positionRow(GuildIdentity identity) {
        return new SettingRow(
            text("symbolposition"),
            text("symbolposition.detail"),
            null,
            moveButton(
                identity,
                "\u2190",
                -1,
                0
            ),
            moveButton(
                identity,
                "\u2191",
                0,
                1
            ),
            moveButton(
                identity,
                "\u2193",
                0,
                -1
            ),
            moveButton(
                identity,
                "\u2192",
                1,
                0
            ),
            button(
                "symbolposition.center",
                () -> placeSymbol(
                    0,
                    0
                )
            ).enabledWhen(() -> identity.symbol().isPresent() && (identity.symbolX() != 0 || identity.symbolY() != 0))
        );
    }

    private static LiveButton moveButton(
        GuildIdentity identity,
        String arrow,
        int right,
        int up
    ) {
        int x = identity.symbolX() + right;
        int y = identity.symbolY() + up;

        return new LiveButton(
            MOVE_BUTTON_WIDTH,
            () -> Component.literal(arrow),
            () -> placeSymbol(
                x,
                y
            )
        ).enabledWhen(() -> identity.symbol().isPresent()
            && Math.max(
                Math.abs(x),
                Math.abs(y)
            ) <= GuildIdentity.MAX_SYMBOL_OFFSET);
    }

    private static void placeSymbol(
        int x,
        int y
    ) {
        send("symbolposition " + x + " " + y);
    }

    private <T extends StringRepresentable> RowList.Row choiceRow(
        String key,
        List<T> options,
        T current,
        Function<T, Component> label
    ) {
        return new SettingRow(
            text(key),
            text(key + ".detail"),
            null,
            new Dropdown<>(
                this,
                DROPDOWN_WIDTH,
                () -> options,
                () -> current,
                label,
                option -> send(key + " " + option.getSerializedName())
            )
        );
    }

    private static Component emblemLabel(GuildEmblem emblem) {
        return GuildIdentity.glyph(emblem.sprite())
            .append(" ")
            .append(text("emblem." + emblem.getSerializedName()));
    }

    private static Component colorLabel(GuildColor color) {
        return text("color." + color.getSerializedName()).withColor(color.rgb);
    }

    private static Component titled(GuildMenuPayload.Row guild) {
        return Component.empty()
            .append(guild.identity().badge())
            .append(" " + guild.name());
    }

    private List<RowList.Row> members() {
        List<RowList.Row> rows = new ArrayList<>();

        state.members().stream()
            .sorted((first, second) -> second.rank().compareTo(first.rank()))
            .map(this::memberRow)
            .forEach(rows::add);

        return rows;
    }

    private SettingRow memberRow(GuildMenuPayload.Member member) {
        String name = member.name();
        List<AbstractWidget> controls = new ArrayList<>();
        boolean below = state.rank().filter(rank -> !member.rank().atLeast(rank)).isPresent();

        if (ranked(GuildRank.OFFICER) && below) {
            controls.add(new Dropdown<>(
                this,
                RANK_WIDTH,
                this::assignableRanks,
                member::rank,
                GuildMenuScreen::rankLabel,
                rank -> assign(
                    member,
                    rank
                )
            ));
            controls.add(memberButton(
                "kick",
                name
            ));
            controls.add(memberButton(
                "banish",
                name
            ));
        }

        return new SettingRow(
            Component.literal(name),
            memberDetail(member),
            null,
            controls.toArray(AbstractWidget[]::new)
        );
    }

    private Component memberDetail(GuildMenuPayload.Member member) {
        MutableComponent detail = Component.empty().append(text(
            member.online() ? "member.online" : "member.offline",
            rankLabel(member.rank())
        )).append(". ").append(text(
            "member.tier",
            RunResult.Tier.ofRank(member.tier()).label()
        ));

        if (member.quota() > 0L) {
            detail.append(". ").append(text(
                "quota",
                Currency.format(member.handed()),
                Currency.format(member.quota())
            ));
        }

        if (member.shortfall() > 0L) {
            detail.append(". ").append(text(
                "member.owes",
                Currency.format(member.shortfall())
            ));
        }

        return detail;
    }

    private void assign(
        GuildMenuPayload.Member member,
        GuildRank rank
    ) {
        if (rank == member.rank()) {
            return;
        }

        if (rank == GuildRank.GUILDMASTER) {
            confirm(
                text(
                    "transfer.confirm",
                    guild().name(),
                    member.name()
                ),
                text("transfer.detail"),
                "transfer " + member.name()
            );

            return;
        }

        send("rank " + member.name() + " " + rank.getSerializedName());
    }

    private List<GuildRank> assignableRanks() {
        return ranked(GuildRank.GUILDMASTER)
            ? List.of(GuildRank.values())
            : List.of(
                GuildRank.MEMBER,
                GuildRank.BUILDER
            );
    }

    private LiveButton memberButton(
        String action,
        String name
    ) {
        return button(
            action,
            () -> confirm(
                text(
                    action + ".confirm",
                    name
                ),
                text(action + ".detail"),
                action + " " + name
            )
        );
    }

    private List<RowList.Row> land() {
        List<RowList.Row> rows = new ArrayList<>();

        if (!guild().isPublic()) {
            if (GuildLand.available()) {
                rows.addAll(claims());
            } else {
                rows.add(note(text("land.unavailable")));
            }
        }

        rows.add(new HeaderRow(text("places")));
        rows.add(place(
            "depot",
            state.status().hasDepot() ? "depot.set" : "depot.unset",
            "depot"
        ));

        if (ranked(GuildRank.OFFICER)) {
            if (ranked(GuildRank.GUILDMASTER) && state.status().hasDepot()) {
                rows.add(new SettingRow(
                    text("depot.release"),
                    text("depot.release.detail"),
                    text("depot.release.hint"),
                    button(
                        "depot.release.button",
                        () -> confirm(
                            text("depot.release.confirm"),
                            text("depot.release.detail"),
                            "depot release"
                        )
                    )
                ));
            }

            rows.add(place(
                "board",
                "board.detail",
                "bind"
            ));
        }

        rows.add(new SettingRow(
            text("portal"),
            text(state.status().hasPortal() ? "portal.set" : "portal.unset"),
            null
        ));

        return rows;
    }

    private List<RowList.Row> claims() {
        List<RowList.Row> rows = new ArrayList<>();
        rows.add(note(text(
            "claimed",
            GuildLand.claimed(),
            state.status().claimLimit()
        )));

        if (ranked(GuildRank.BUILDER)) {
            rows.add(new SettingRow(
                text("claim_as_guild"),
                text("claim_as_guild.detail"),
                null,
                LiveButton.toggle(
                    BUTTON_WIDTH,
                    GuildLand::claiming,
                    GuildLand::claimAsGuild
                )
            ));

            rows.add(new SettingRow(
                text("subclaim"),
                text("subclaim.detail"),
                null,
                new Dropdown<>(
                    this,
                    DROPDOWN_WIDTH,
                    GuildLand::subclaims,
                    GuildLand::subclaim,
                    GuildLand::subclaimLabel,
                    id -> GuildLand.selectSubclaim(
                        id,
                        this
                    )
                )
            ));

            rows.add(new SettingRow(
                GuildLand.chunkOwner(),
                text(
                    "chunk",
                    GuildLand.chunk().x(),
                    GuildLand.chunk().z()
                ),
                null,
                button(
                    GuildLand.ownsChunk() ? "unclaim" : "claim",
                    GuildLand::toggleChunk
                ).enabledWhen(GuildLand::canToggleChunk)
            ));
        }

        if (ranked(GuildRank.OFFICER)) {
            rows.add(new SettingRow(
                text("claim_settings"),
                text("claim_settings.detail"),
                null,
                button(
                    "open",
                    () -> GuildLand.openSettings(this)
                )
            ));
        }

        return rows;
    }

    private SettingRow place(
        String key,
        String detail,
        String command
    ) {
        return ranked(GuildRank.OFFICER)
            ? new SettingRow(
                text(key),
                text(detail),
                text(key + ".hint"),
                button(
                    "set",
                    () -> send(command)
                )
            )
            : new SettingRow(
                text(key),
                text(detail),
                null
            );
    }

    private List<RowList.Row> money() {
        List<RowList.Row> rows = new ArrayList<>();
        rows.add(note(text(
            "treasury",
            state.treasury()
        )));

        rows.add(commandRow(
            "deposit",
            MONEY_WIDTH,
            MONEY_LENGTH,
            "",
            amount -> Currency.parse(amount) > 0,
            amount -> "deposit " + amount
        ));

        if (ranked(GuildRank.GUILDMASTER)) {
            rows.add(commandRow(
                "withdraw",
                MONEY_WIDTH,
                MONEY_LENGTH,
                "",
                amount -> Currency.parse(amount) > 0,
                amount -> "withdraw " + amount
            ));

            rows.add(new HeaderRow(text("terms")));

            rows.add(commandRow(
                "fee",
                MONEY_WIDTH,
                MONEY_LENGTH,
                guild().fee().substring(1),
                fee -> Currency.parse(fee) >= 0,
                fee -> "fee " + fee
            ));

            rows.add(commandRow(
                "commission",
                MONEY_WIDTH,
                2,
                Integer.toString(guild().commission()),
                percent -> percent.matches("[0-9]+") && Integer.parseInt(percent) <= MAX_COMMISSION,
                percent -> "commission " + percent
            ));
        } else {
            rows.add(new HeaderRow(text("terms")));
            rows.add(note(text(
                "terms.current",
                guild().fee(),
                guild().commission()
            )));
        }

        if (!guild().isPublic()) {
            rows.addAll(payroll());
        }

        rows.add(new HeaderRow(text("history")));

        if (state.ledger().history().isEmpty()) {
            rows.add(note(text("history.none")));
        }

        for (GuildMenuPayload.Entry entry : state.ledger().history()) {
            rows.add(new SettingRow(
                Component.literal(entry.text()),
                text(
                    entry.change() < 0L ? "history.out" : "history.in",
                    entry.day(),
                    Currency.format(Math.abs(entry.change()))
                ),
                null
            ));
        }

        return rows;
    }

    private List<RowList.Row> payroll() {
        GuildMenuPayload.Ledger ledger = state.ledger();
        List<RowList.Row> rows = new ArrayList<>();
        rows.add(new HeaderRow(text("payroll")));
        rows.add(note(text(
            "payroll.next",
            guild().paydayDays(),
            ledger.daysLeft()
        )));

        if (!ranked(GuildRank.GUILDMASTER)) {
            rows.add(note(text(
                "payroll.dues",
                Currency.format(guild().dues())
            )));
            rows.add(note(text(
                "payroll.pay",
                Currency.format(ledger.memberPay()),
                Currency.format(ledger.builderPay()),
                Currency.format(ledger.officerPay())
            )));

            return rows;
        }

        rows.add(commandRow(
            "payday",
            MONEY_WIDTH,
            2,
            Integer.toString(guild().paydayDays()),
            days -> days.matches("[0-9]+") && Integer.parseInt(days) > 0,
            days -> "payday " + days
        ));
        rows.add(moneyRow(
            "dues",
            guild().dues(),
            "dues"
        ));
        rows.add(moneyRow(
            "pay.member",
            ledger.memberPay(),
            "pay member"
        ));
        rows.add(moneyRow(
            "pay.builder",
            ledger.builderPay(),
            "pay builder"
        ));
        rows.add(moneyRow(
            "pay.officer",
            ledger.officerPay(),
            "pay officer"
        ));

        return rows;
    }

    private SettingRow moneyRow(
        String key,
        long value,
        String command
    ) {
        return commandRow(
            key,
            MONEY_WIDTH,
            MONEY_LENGTH,
            Currency.format(value).substring(1),
            amount -> Currency.parse(amount) >= 0,
            amount -> command + " " + amount
        );
    }

    private List<RowList.Row> banished() {
        if (state.banished().isEmpty()) {
            return List.of(note(text("banished.none")));
        }

        List<RowList.Row> rows = new ArrayList<>();

        for (String exile : state.banished()) {
            rows.add(new SettingRow(
                Component.literal(exile),
                null,
                null,
                button(
                    "pardon",
                    () -> send("pardon " + exile)
                )
            ));
        }

        return rows;
    }

    private List<RowList.Row> expeditions() {
        if (state.clears().isEmpty()) {
            return List.of(note(text("expeditions.none")));
        }

        List<RowList.Row> rows = new ArrayList<>();

        for (GuildClear clear : state.clears()) {
            rows.add(new SettingRow(
                ExpeditionNames.dungeon(clear.dungeon()),
                text(
                    "expeditions.clears",
                    ExpeditionNames.difficulty(clear.difficulty()),
                    clear.count()
                ),
                null
            ));
        }

        return rows;
    }

    private SettingRow commandRow(
        String key,
        int width,
        int maxLength,
        String value,
        Predicate<String> valid,
        UnaryOperator<String> command
    ) {
        return submitRow(
            text(key),
            text(key + ".detail"),
            text(key + ".button"),
            new ValueBox(
                width,
                text(key),
                maxLength,
                () -> value,
                typed -> valid.test(typed.strip()),
                () -> true,
                typed -> send(command.apply(typed.strip()))
            )
        );
    }

    private SettingRow submitRow(
        Component label,
        Component detail,
        Component action,
        ValueBox box
    ) {
        return new SettingRow(
            label,
            detail,
            null,
            box,
            new LiveButton(
                BUTTON_WIDTH,
                () -> action,
                box::submit
            ).enabledWhen(box::canSubmit)
        );
    }

    private static SettingRow note(Component message) {
        return new SettingRow(
            message,
            null,
            null
        );
    }

    private static LiveButton button(
        String key,
        Runnable action
    ) {
        return new LiveButton(
            BUTTON_WIDTH,
            () -> text(key),
            action
        );
    }

    private static Component rankLabel(GuildRank rank) {
        return text("rank." + rank.getSerializedName());
    }

    private enum Page {
        OVERVIEW,
        MEMBERS,
        LAND,
        MONEY,
        EXPEDITIONS,
        BANISHED;

        private Component label() {
            return text("page." + name().toLowerCase(Locale.ROOT));
        }
    }
}
