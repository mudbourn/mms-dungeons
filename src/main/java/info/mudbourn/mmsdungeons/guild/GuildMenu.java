package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmsdungeons.config.GuildsConfig;
import info.mudbourn.mmsdungeons.expedition.GuildsmanRanks;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import info.mudbourn.mmsdungeons.net.BoardNoticePayload;
import info.mudbourn.mmsdungeons.net.GuildMenuActionPayload;
import info.mudbourn.mmsdungeons.net.GuildMenuPayload;
import info.mudbourn.mmseconomy.economy.Currency;
import info.mudbourn.mmseconomy.account.Accounts;
import info.mudbourn.mmseconomy.history.HistoryEntry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.dungeonz.dungeon.Dungeon;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

final class GuildMenu {

    private static final int HISTORY_SHOWN = 50;

    private GuildMenu() {
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(
            GuildMenuPayload.TYPE,
            GuildMenuPayload.CODEC
        );

        PayloadTypeRegistry.serverboundPlay().register(
            GuildMenuActionPayload.TYPE,
            GuildMenuActionPayload.CODEC
        );

        ServerPlayNetworking.registerGlobalReceiver(
            GuildMenuActionPayload.TYPE,
            (payload, context) -> {
                ServerPlayer player = context.player();

                if (Ghosts.isGhost(player)) {
                    return;
                }

                String command = payload.command().strip();

                if (!command.isEmpty() && !command.startsWith("admin")) {
                    run(
                        player,
                        command
                    );
                }

                send(player);
            }
        );
    }

    private static void run(
        ServerPlayer player,
        String command
    ) {
        List<String> lines = new ArrayList<>();
        boolean[] failed = {false};
        CommandSource capture = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                lines.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                failed[0] = true;
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };

        player.level().getServer().getCommands().performPrefixedCommand(
            player.createCommandSourceStack().withSource(capture),
            "guild " + command
        );

        if (!lines.isEmpty()) {
            ServerPlayNetworking.send(
                player,
                new BoardNoticePayload(
                    String.join(
                        "\n",
                        lines
                    ),
                    failed[0]
                )
            );
        }
    }

    static void send(ServerPlayer player) {
        GuildData data = Guilds.data();
        MinecraftServer server = player.level().getServer();
        Guild own = data.guildOf(player.getUUID());
        List<GuildMenuPayload.Row> rows = new ArrayList<>();

        for (Guild guild : data.guilds) {
            rows.add(new GuildMenuPayload.Row(
                guild.name,
                guild.commandName(),
                guild.identity,
                guild.isPublic,
                guild.master == null ? "the admins" : Guilds.nameOf(guild.master),
                guild.members.size(),
                Currency.format(guild.joinFee),
                guild.commissionPercent,
                guild.charter,
                guild.payroll.dues,
                guild.payroll.days,
                guild.isPublic ? 0 : Grades.of(guild)
            ));
        }

        List<GuildMenuPayload.Member> members = new ArrayList<>();
        List<String> banished = new ArrayList<>();
        GuildMenuPayload.Status status = new GuildMenuPayload.Status(
            0,
            0,
            false,
            false,
            false,
            0
        );

        if (own != null) {
            own.members.forEach(member -> members.add(new GuildMenuPayload.Member(
                Guilds.nameOf(member),
                own.rank(member),
                GuildsmanRanks.of(
                    server,
                    member
                ).rank(),
                server.getPlayerList().getPlayer(member) != null,
                quota(
                    own,
                    member
                ),
                own.market.state(member).handed(),
                Quota.shortfall(
                    own,
                    member
                )
            )));
            own.banished.forEach(exile -> banished.add(Guilds.nameOf(exile)));
            status = new GuildMenuPayload.Status(
                own.isPublic ? 0 : GuildClaims.claimCount(
                    server,
                    own
                ),
                own.isPublic ? 0 : Grades.claims(own),
                GuildAccounts.hasDepot(
                    server,
                    own
                ),
                own.portal != null,
                Guilds.canSucceed(
                    player,
                    own
                ),
                GuildsConfig.get().maxCharterLength
            );
        }

        ServerPlayNetworking.send(
            player,
            new GuildMenuPayload(
                rows,
                own == null ? -1 : data.guilds.indexOf(own),
                own == null ? Optional.empty() : Optional.of(Guilds.rankOf(
                    player,
                    own
                )),
                own == null ? "" : Currency.format(GuildAccounts.balance(
                    server,
                    own
                )),
                own == null ? GuildMenuPayload.Ledger.EMPTY : ledger(
                    server,
                    own
                ),
                members,
                banished,
                status,
                own == null || own.isPublic ? GuildMenuPayload.Progress.EMPTY : progress(
                    player,
                    own
                ),
                own == null ? List.of() : clears(own)
            )
        );
    }

    private static GuildMenuPayload.Progress progress(
        ServerPlayer player,
        Guild guild
    ) {
        UUID id = player.getUUID();

        return new GuildMenuPayload.Progress(
            Grades.next(guild),
            quota(
                guild,
                id
            ),
            guild.market.state(id).handed(),
            Quota.shortfall(
                guild,
                id
            ),
            Quota.penalty(
                guild,
                id
            ),
            Paydays.daysLeft(
                player.level().getServer(),
                guild
            )
        );
    }

    private static long quota(
        Guild guild,
        UUID member
    ) {
        return guild.isPublic || member.equals(guild.master) ? 0L : guild.market.quota;
    }

    private static List<GuildClear> clears(Guild guild) {
        return guild.clears.stream()
            .sorted(Comparator.comparing(GuildClear::dungeon)
                .thenComparingInt(GuildMenu::difficultyOrder))
            .toList();
    }

    private static int difficultyOrder(GuildClear clear) {
        Dungeon dungeon = Dungeon.getDungeon(clear.dungeon());

        return dungeon == null ? -1 : dungeon.getDifficultyList().indexOf(clear.difficulty());
    }

    private static GuildMenuPayload.Ledger ledger(
        MinecraftServer server,
        Guild guild
    ) {
        List<GuildMenuPayload.Entry> history = Accounts.get(server).history(guild.id).stream()
            .limit(HISTORY_SHOWN)
            .map(entry -> new GuildMenuPayload.Entry(
                entry.day(),
                describe(entry),
                entry.net()
            ))
            .toList();

        return new GuildMenuPayload.Ledger(
            guild.payroll.pay(GuildRank.MEMBER),
            guild.payroll.pay(GuildRank.BUILDER),
            guild.payroll.pay(GuildRank.OFFICER),
            Paydays.daysLeft(
                server,
                guild
            ),
            history
        );
    }

    private static String describe(HistoryEntry entry) {
        return entry.item().isEmpty()
            ? entry.counterparty()
            : entry.count() + " x " + entry.item() + ", " + entry.counterparty();
    }
}
