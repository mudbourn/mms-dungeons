package info.mudbourn.mmsdungeons.guild;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import info.mudbourn.mmsdungeons.config.GuildsConfig;
import info.mudbourn.mmsdungeons.dungeon.DungeonBlocks;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.dungeon.DungeonPortals;
import info.mudbourn.mmsdungeons.expedition.Leaderboard;
import info.mudbourn.mmsdungeons.party.Parties;
import info.mudbourn.mmsdungeons.party.PartyData;
import info.mudbourn.mmseconomy.block.DepotBlockEntity;
import info.mudbourn.mmseconomy.economy.Billing;
import info.mudbourn.mmseconomy.economy.Currency;
import info.mudbourn.mmseconomy.economy.Tax;
import info.mudbourn.mmseconomy.economy.TaxKind;
import info.mudbourn.mmseconomy.economy.Wallet;
import info.mudbourn.mmseconomy.history.History;
import info.mudbourn.mmseconomy.history.HistoryCategory;
import info.mudbourn.mmseconomy.history.HistoryEntry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class GuildCommands {

    private static final GuildColor[] TAG_COLORS = GuildColor.READABLE.toArray(GuildColor[]::new);
    private static final double LOOK_REACH = 6.0;

    private GuildCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("gc")
            .then(chatMessage()));
        dispatcher.register(Commands.literal("guild")
            .then(Commands.literal("chat")
                .then(chatMessage()))
            .then(Commands.literal("found")
                .then(Commands.argument(
                        "name",
                        StringArgumentType.string()
                    )
                    .executes(ctx -> found(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "name"
                        )
                    ))))
            .then(Commands.literal("join")
                .then(guildArgument("name")
                    .executes(ctx -> join(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "name"
                        ),
                        false
                    ))
                    .then(Commands.literal("confirm")
                        .executes(ctx -> join(
                            ctx,
                            StringArgumentType.getString(
                                ctx,
                                "name"
                            ),
                            true
                        )))))
            .then(Commands.literal("leave")
                .executes(GuildCommands::leave))
            .then(Commands.literal("leaderboard")
                .executes(GuildCommands::leaderboard))
            .then(Commands.literal("kick")
                .then(memberArgument()
                    .executes(ctx -> kick(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "player"
                        )
                    ))))
            .then(Commands.literal("banish")
                .then(Commands.argument(
                        "player",
                        StringArgumentType.word()
                    )
                    .executes(ctx -> banish(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "player"
                        )
                    ))))
            .then(Commands.literal("pardon")
                .then(Commands.argument(
                        "player",
                        StringArgumentType.word()
                    )
                    .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                        banishedNames(ctx),
                        builder
                    ))
                    .executes(ctx -> pardon(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "player"
                        )
                    ))))
            .then(Commands.literal("rank")
                .then(memberArgument()
                    .then(Commands.literal(GuildRank.OFFICER.getSerializedName())
                        .executes(ctx -> rank(
                            ctx,
                            StringArgumentType.getString(
                                ctx,
                                "player"
                            ),
                            GuildRank.OFFICER
                        )))
                    .then(Commands.literal(GuildRank.BUILDER.getSerializedName())
                        .executes(ctx -> rank(
                            ctx,
                            StringArgumentType.getString(
                                ctx,
                                "player"
                            ),
                            GuildRank.BUILDER
                        )))
                    .then(Commands.literal(GuildRank.MEMBER.getSerializedName())
                        .executes(ctx -> rank(
                            ctx,
                            StringArgumentType.getString(
                                ctx,
                                "player"
                            ),
                            GuildRank.MEMBER
                        )))))
            .then(Commands.literal("charter")
                .then(Commands.argument(
                        "text",
                        StringArgumentType.greedyString()
                    )
                    .executes(ctx -> charter(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "text"
                        )
                    ))))
            .then(Commands.literal("tag")
                .then(Commands.argument(
                        "tag",
                        StringArgumentType.word()
                    )
                    .executes(ctx -> tag(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "tag"
                        )
                    ))))
            .then(Commands.literal("color")
                .then(choice(TAG_COLORS)
                    .executes(ctx -> pick(
                        ctx,
                        "color",
                        TAG_COLORS,
                        GuildIdentity::withColor
                    ))))
            .then(Commands.literal("emblem")
                .then(choice(GuildEmblem.values())
                    .executes(ctx -> pick(
                        ctx,
                        "emblem",
                        GuildEmblem.values(),
                        GuildIdentity::withEmblem
                    ))))
            .then(Commands.literal("symbol")
                .then(Commands.literal("none")
                    .executes(ctx -> restyle(
                        ctx,
                        "symbol",
                        "none",
                        identity -> identity.withSymbol(Optional.empty())
                    )))
                .then(choice(GuildEmblem.values())
                    .executes(ctx -> pick(
                        ctx,
                        "symbol",
                        GuildEmblem.values(),
                        (identity, symbol) -> identity.withSymbol(Optional.of(symbol))
                    ))))
            .then(Commands.literal("symbolcolor")
                .then(choice(GuildColor.values())
                    .executes(ctx -> pick(
                        ctx,
                        "symbol color",
                        GuildColor.values(),
                        GuildIdentity::withSymbolColor
                    ))))
            .then(Commands.literal("symbolposition")
                .then(symbolOffset("x")
                    .then(symbolOffset("y")
                        .executes(ctx -> placeSymbol(
                            ctx,
                            IntegerArgumentType.getInteger(
                                ctx,
                                "x"
                            ),
                            IntegerArgumentType.getInteger(
                                ctx,
                                "y"
                            )
                        )))))
            .then(Commands.literal("fee")
                .then(Commands.argument(
                        "amount",
                        StringArgumentType.word()
                    )
                    .executes(ctx -> fee(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "amount"
                        )
                    ))))
            .then(Commands.literal("commission")
                .then(Commands.argument(
                        "percent",
                        IntegerArgumentType.integer(
                            0,
                            50
                        )
                    )
                    .executes(ctx -> commission(
                        ctx,
                        IntegerArgumentType.getInteger(
                            ctx,
                            "percent"
                        )
                    ))))
            .then(Commands.literal("dues")
                .then(Commands.argument(
                        "amount",
                        StringArgumentType.word()
                    )
                    .executes(ctx -> dues(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "amount"
                        )
                    ))))
            .then(Commands.literal("pay")
                .then(Commands.literal(GuildRank.MEMBER.getSerializedName())
                    .then(Commands.argument(
                            "amount",
                            StringArgumentType.word()
                        )
                        .executes(ctx -> rankPay(
                            ctx,
                            GuildRank.MEMBER,
                            StringArgumentType.getString(
                                ctx,
                                "amount"
                            )
                        ))))
                .then(Commands.literal(GuildRank.BUILDER.getSerializedName())
                    .then(Commands.argument(
                            "amount",
                            StringArgumentType.word()
                        )
                        .executes(ctx -> rankPay(
                            ctx,
                            GuildRank.BUILDER,
                            StringArgumentType.getString(
                                ctx,
                                "amount"
                            )
                        ))))
                .then(Commands.literal(GuildRank.OFFICER.getSerializedName())
                    .then(Commands.argument(
                            "amount",
                            StringArgumentType.word()
                        )
                        .executes(ctx -> rankPay(
                            ctx,
                            GuildRank.OFFICER,
                            StringArgumentType.getString(
                                ctx,
                                "amount"
                            )
                        )))))
            .then(Commands.literal("payday")
                .then(Commands.argument(
                        "days",
                        IntegerArgumentType.integer(1)
                    )
                    .executes(ctx -> payday(
                        ctx,
                        IntegerArgumentType.getInteger(
                            ctx,
                            "days"
                        )
                    ))))
            .then(Commands.literal("transfer")
                .then(memberArgument()
                    .executes(ctx -> transfer(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "player"
                        )
                    ))))
            .then(Commands.literal("succeed")
                .executes(GuildCommands::succeed))
            .then(Commands.literal("withdraw")
                .then(Commands.argument(
                        "amount",
                        StringArgumentType.word()
                    )
                    .executes(ctx -> withdraw(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "amount"
                        )
                    ))))
            .then(Commands.literal("deposit")
                .then(Commands.argument(
                        "amount",
                        StringArgumentType.word()
                    )
                    .executes(ctx -> deposit(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "amount"
                        )
                    ))))
            .then(Commands.literal("depot")
                .executes(ctx -> depot(
                    ctx,
                    null
                ))
                .then(Commands.literal("release")
                    .executes(GuildCommands::releaseDepot)))
            .then(Commands.literal("bind")
                .executes(ctx -> bind(
                    ctx,
                    null
                )))
            .then(Commands.literal("info")
                .executes(ctx -> info(
                    ctx,
                    null
                ))
                .then(guildArgument("name")
                    .executes(ctx -> info(
                        ctx,
                        StringArgumentType.getString(
                            ctx,
                            "name"
                        )
                    ))))
            .then(Commands.literal("list")
                .executes(GuildCommands::list))
            .then(Commands.literal("admin")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("create")
                    .then(Commands.argument(
                            "name",
                            StringArgumentType.string()
                        )
                        .executes(ctx -> adminCreate(
                            ctx,
                            StringArgumentType.getString(
                                ctx,
                                "name"
                            )
                        ))))
                .then(Commands.literal("tag")
                    .then(guildArgument("guild")
                        .then(Commands.argument(
                                "tag",
                                StringArgumentType.word()
                            )
                            .executes(ctx -> adminTag(
                                ctx,
                                StringArgumentType.getString(
                                    ctx,
                                    "guild"
                                ),
                                StringArgumentType.getString(
                                    ctx,
                                    "tag"
                                )
                            )))))
                .then(Commands.literal("portal")
                    .then(guildArgument("guild")
                        .then(Commands.literal("set")
                            .executes(ctx -> portalSet(
                                ctx,
                                StringArgumentType.getString(
                                    ctx,
                                    "guild"
                                )
                            )))
                        .then(Commands.literal("clear")
                            .executes(ctx -> portalClear(
                                ctx,
                                StringArgumentType.getString(
                                    ctx,
                                    "guild"
                                )
                            )))))
                .then(Commands.literal("transfer")
                    .then(guildArgument("guild")
                        .then(Commands.argument(
                                "player",
                                StringArgumentType.word()
                            )
                            .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                namesOf(Guilds.data().byName(StringArgumentType.getString(
                                    ctx,
                                    "guild"
                                ))),
                                builder
                            ))
                            .executes(ctx -> adminTransfer(
                                ctx,
                                StringArgumentType.getString(
                                    ctx,
                                    "guild"
                                ),
                                StringArgumentType.getString(
                                    ctx,
                                    "player"
                                )
                            )))))
                .then(Commands.literal("bind")
                    .then(guildArgument("guild")
                        .executes(ctx -> bind(
                            ctx,
                            StringArgumentType.getString(
                                ctx,
                                "guild"
                            )
                        ))))
                .then(Commands.literal("depot")
                    .then(guildArgument("guild")
                        .executes(ctx -> depot(
                            ctx,
                            StringArgumentType.getString(
                                ctx,
                                "guild"
                            )
                        ))))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> chatMessage() {
        return Commands.argument(
                "message",
                StringArgumentType.greedyString()
            )
            .executes(ctx -> chat(
                ctx,
                StringArgumentType.getString(
                    ctx,
                    "message"
                )
            ));
    }

    private static int chat(
        CommandContext<CommandSourceStack> ctx,
        String message
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = Guilds.data().guildOf(player.getUUID());

        if (guild == null) {
            return fail(
                ctx,
                "You are not in a guild."
            );
        }

        MinecraftServer server = ctx.getSource().getServer();
        Component line = Component.translatable(
            "chat.mms_dungeons.guild",
            GuildNames.chat(
                player,
                player.getDisplayName()
            ),
            message
        );

        for (ServerPlayer member : server.getPlayerList().getPlayers()) {
            if (guild.has(member.getUUID())) {
                member.sendSystemMessage(line);
            }
        }

        server.sendSystemMessage(line);

        return 1;
    }

    public static RequiredArgumentBuilder<CommandSourceStack, String> guildArgument(String argument) {
        return Commands.argument(
                argument,
                StringArgumentType.string()
            )
            .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                Guilds.data().guilds.stream().map(Guild::commandName).toList(),
                builder
            ));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> memberArgument() {
        return Commands.argument(
                "player",
                StringArgumentType.word()
            )
            .suggests((ctx, builder) -> {
                ServerPlayer player = ctx.getSource().getPlayer();
                Guild guild = player == null ? null : managed(
                    player,
                    GuildRank.OFFICER
                );

                return SharedSuggestionProvider.suggest(
                    namesOf(guild),
                    builder
                );
            });
    }

    private static Iterable<String> namesOf(Guild guild) {
        return guild == null ? List.of() : guild.members.stream().map(Guilds::nameOf).toList();
    }

    private static Iterable<String> banishedNames(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        Guild guild = player == null ? null : managed(
            player,
            GuildRank.OFFICER
        );

        return guild == null ? List.of() : guild.banished.stream().map(Guilds::nameOf).toList();
    }

    private static int found(
        CommandContext<CommandSourceStack> ctx,
        String name
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        MinecraftServer server = ctx.getSource().getServer();
        GuildData data = Guilds.data();
        GuildsConfig config = GuildsConfig.get();
        String problem = checkName(
            data,
            name
        );

        if (problem != null) {
            return fail(
                ctx,
                problem
            );
        }

        if (data.guildOf(player.getUUID()) != null) {
            return fail(
                ctx,
                "You already belong to a guild."
            );
        }

        DepotBlockEntity depot = GuildAccounts.depotNearby(
            player,
            player.getUUID()
        );

        if (depot == null) {
            return fail(
                ctx,
                "Stand at a depot you own, or look at it, so it can become the guild depot."
            );
        }

        long cost = config.foundingCostPice;

        if (!Wallet.canAfford(
            player,
            cost
        )) {
            return fail(
                ctx,
                "Founding a guild costs " + Currency.format(cost) + "."
            );
        }

        Guild guild = new Guild(
            UUID.randomUUID(),
            name,
            false,
            player.getUUID(),
            config.contractCommissionPercent
        );
        guild.payroll.restart(Billing.today(server));

        GuildAccounts.open(
            server,
            guild
        );

        if (cost > 0) {
            pay(
                player,
                guild,
                cost,
                "Founding " + guild.name
            );
        }

        data.add(guild);

        Milestones.joinedGuild(
            player,
            guild
        );

        GuildAccounts.transfer(
            player,
            depot,
            guild.id,
            guild.name
        );

        GuildClaims.setUp(
            server,
            guild
        );

        GuildNames.refresh(
            server,
            guild.members
        );

        GuildPortals.announceNeeded(
            server,
            guild
        );

        return ok(
            ctx,
            "You founded " + guild.name + ". An operator will assign its dungeon portal. "
                + "Claim up to " + Grades.claims(guild) + " chunks for it in Open Parties and Claims party claim mode."
        );
    }

    static void pay(
        ServerPlayer player,
        Guild guild,
        long cost,
        String label
    ) {
        Tax.Settlement settlement = Tax.settleTaxedOffline(
            player,
            cost,
            TaxKind.PAY
        );
        MinecraftServer server = player.level().getServer();

        GuildAccounts.move(
            server,
            guild,
            settlement.net(),
            label + " (" + player.getName().getString() + ")"
        );

        History.log(
            player,
            new HistoryEntry(
                Billing.today(server),
                HistoryCategory.PAYMENT,
                "",
                0,
                settlement.gross(),
                settlement.tax(),
                -settlement.gross(),
                label
            )
        );
    }

    private static int join(
        CommandContext<CommandSourceStack> ctx,
        String name,
        boolean confirm
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        GuildData data = Guilds.data();
        Guild guild = data.byName(name);

        if (guild == null) {
            return fail(
                ctx,
                "No guild is called " + name + "."
            );
        }

        if (data.guildOf(player.getUUID()) != null) {
            return fail(
                ctx,
                "You already belong to a guild. Leave it first."
            );
        }

        if (guild.banished.contains(player.getUUID())) {
            return fail(
                ctx,
                "You are banished from " + guild.name + "."
            );
        }

        if (!confirm) {
            String charter = guild.charter.isEmpty() ? "(no charter set)" : guild.charter;

            return ok(
                ctx,
                guild.name + " charter: " + charter + "\nJoin fee: " + Currency.format(guild.joinFee)
                    + (guild.isPublic ? "" : payrollTerms(guild))
                    + "\nType /guild join " + guild.commandName() + " confirm to accept the charter and pay."
            );
        }

        if (guild.joinFee > 0) {
            if (!Wallet.canAfford(
                player,
                guild.joinFee
            )) {
                return fail(
                    ctx,
                    "The join fee is " + Currency.format(guild.joinFee) + "."
                );
            }

            pay(
                player,
                guild,
                guild.joinFee,
                "Joining " + guild.name
            );
        }

        guild.members.add(player.getUUID());
        guild.payroll.newcomers.add(player.getUUID());
        data.setDirty();

        Milestones.joinedGuild(
            player,
            guild
        );

        GuildNames.refresh(
            ctx.getSource().getServer(),
            List.of(player.getUUID())
        );

        return ok(
            ctx,
            "You joined " + guild.name + "."
        );
    }

    private static int leaderboard(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Leaderboard.show(ctx.getSource().getPlayerOrException());

        return 1;
    }

    private static int leave(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = Guilds.data().guildOf(player.getUUID());

        if (guild == null) {
            return fail(
                ctx,
                "You are not in a guild."
            );
        }

        if (player.getUUID().equals(guild.master)) {
            return fail(
                ctx,
                "Transfer the guild to someone else before leaving."
            );
        }

        removeMember(
            ctx.getSource().getServer(),
            guild,
            player.getUUID()
        );

        return ok(
            ctx,
            "You left " + guild.name + "."
        );
    }

    private static int kick(
        CommandContext<CommandSourceStack> ctx,
        String name
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        MinecraftServer server = ctx.getSource().getServer();
        Guild guild = managed(
            player,
            GuildRank.OFFICER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.OFFICER
            );
        }

        UUID target = memberByName(
            guild,
            name
        );

        if (target == null) {
            return fail(
                ctx,
                name + " is not in " + guild.name + "."
            );
        }

        if (target.equals(guild.master)) {
            return fail(
                ctx,
                "The guildmaster cannot be kicked."
            );
        }

        if (!outranks(
            player,
            guild,
            target
        )) {
            return fail(
                ctx,
                "You can only kick members ranked below you."
            );
        }

        removeMember(
            server,
            guild,
            target
        );

        tell(
            server,
            target,
            "You were removed from " + guild.name + "."
        );

        return ok(
            ctx,
            "Removed " + name + " from " + guild.name + "."
        );
    }

    private static int rank(
        CommandContext<CommandSourceStack> ctx,
        String name,
        GuildRank rank
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = managed(
            player,
            GuildRank.OFFICER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.OFFICER
            );
        }

        UUID target = memberByName(
            guild,
            name
        );

        if (target == null) {
            return fail(
                ctx,
                name + " is not in " + guild.name + "."
            );
        }

        if (target.equals(guild.master)) {
            return fail(
                ctx,
                "The guildmaster changes only with /guild transfer."
            );
        }

        GuildRank actor = Guilds.rankOf(
            player,
            guild
        );

        if (!outranks(
            player,
            guild,
            target
        ) || rank.atLeast(actor)) {
            return fail(
                ctx,
                "You can only give ranks below yours, to members ranked below you."
            );
        }

        guild.setRank(
            target,
            rank
        );

        Guilds.data().setDirty();

        tell(
            ctx.getSource().getServer(),
            target,
            "Your rank in " + guild.name + " is now " + rank.label() + "."
        );

        return ok(
            ctx,
            "The rank of " + name + " in " + guild.name + " is now " + rank.label() + "."
        );
    }

    private static boolean outranks(
        ServerPlayer player,
        Guild guild,
        UUID target
    ) {
        GuildRank other = guild.rank(target);

        return other == null || !other.atLeast(Guilds.rankOf(
            player,
            guild
        ));
    }

    private static void tell(
        MinecraftServer server,
        UUID target,
        String message
    ) {
        ServerPlayer online = server.getPlayerList().getPlayer(target);

        if (online != null) {
            online.sendSystemMessage(Component.literal(message));
            GuildMenu.send(online);
        }
    }

    static void announce(
        MinecraftServer server,
        Guild guild,
        ServerPlayer except,
        String message
    ) {
        for (UUID member : guild.members) {
            if (except == null || !except.getUUID().equals(member)) {
                tell(
                    server,
                    member,
                    message
                );
            }
        }
    }

    private static void removeMember(
        MinecraftServer server,
        Guild guild,
        UUID member
    ) {
        guild.removeMember(member);

        GuildNames.refresh(
            server,
            List.of(member)
        );

        ServerPlayer online = server.getPlayerList().getPlayer(member);

        if (online == null) {
            if (!guild.moveOut.contains(member)) {
                guild.moveOut.add(member);
            }
        } else {
            GuildClaims.moveOut(
                online,
                guild
            );
        }

        Guilds.data().setDirty();
    }

    private static int banish(
        CommandContext<CommandSourceStack> ctx,
        String name
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        MinecraftServer server = ctx.getSource().getServer();
        Guild guild = managed(
            player,
            GuildRank.OFFICER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.OFFICER
            );
        }

        UUID target = resolve(
            server,
            guild,
            name
        );

        if (target == null) {
            return fail(
                ctx,
                "No player called " + name + " is known."
            );
        }

        if (target.equals(guild.master)) {
            return fail(
                ctx,
                "The guildmaster cannot be banished."
            );
        }

        if (target.equals(player.getUUID())) {
            return fail(
                ctx,
                "You cannot banish yourself."
            );
        }

        if (!outranks(
            player,
            guild,
            target
        )) {
            return fail(
                ctx,
                "You can only banish members ranked below you."
            );
        }

        if (guild.banished.contains(target)) {
            return fail(
                ctx,
                name + " is already banished."
            );
        }

        guild.banished.add(target);

        if (guild.has(target)) {
            removeMember(
                server,
                guild,
                target
            );
        }

        Guilds.data().setDirty();

        tell(
            server,
            target,
            "You were banished from " + guild.name + ". Its land is hostile to you."
        );

        return ok(
            ctx,
            name + " is banished from " + guild.name + "."
        );
    }

    private static int pardon(
        CommandContext<CommandSourceStack> ctx,
        String name
    ) throws CommandSyntaxException {
        Guild guild = managed(
            ctx.getSource().getPlayerOrException(),
            GuildRank.OFFICER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.OFFICER
            );
        }

        UUID target = resolve(
            ctx.getSource().getServer(),
            guild,
            name
        );

        if (target == null || !guild.banished.remove(target)) {
            return fail(
                ctx,
                name + " is not banished."
            );
        }

        Guilds.data().setDirty();

        return ok(
            ctx,
            name + " is no longer banished from " + guild.name + "."
        );
    }

    private static UUID resolve(
        MinecraftServer server,
        Guild guild,
        String name
    ) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);

        if (online != null) {
            return online.getUUID();
        }

        UUID member = memberByName(
            guild,
            name
        );

        if (member != null) {
            return member;
        }

        PartyData parties = Parties.data();

        return parties == null ? null : parties.findKnown(name);
    }

    private static int charter(
        CommandContext<CommandSourceStack> ctx,
        String text
    ) throws CommandSyntaxException {
        Guild guild = managed(
            ctx.getSource().getPlayerOrException(),
            GuildRank.OFFICER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.OFFICER
            );
        }

        int max = GuildsConfig.get().maxCharterLength;

        if (text.length() > max) {
            return fail(
                ctx,
                "The charter is limited to " + max + " characters."
            );
        }

        guild.charter = text;
        Guilds.data().setDirty();

        return ok(
            ctx,
            "The charter of " + guild.name + " is updated."
        );
    }

    private static int tag(
        CommandContext<CommandSourceStack> ctx,
        String typed
    ) throws CommandSyntaxException {
        Guild guild = managed(
            ctx.getSource().getPlayerOrException(),
            GuildRank.GUILDMASTER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.GUILDMASTER
            );
        }

        return setTag(
            ctx,
            guild,
            typed
        );
    }

    private static int adminTag(
        CommandContext<CommandSourceStack> ctx,
        String name,
        String typed
    ) {
        Guild guild = Guilds.data().byName(name);

        if (guild == null) {
            return fail(
                ctx,
                "No guild is called " + name + "."
            );
        }

        return setTag(
            ctx,
            guild,
            typed
        );
    }

    private static int setTag(
        CommandContext<CommandSourceStack> ctx,
        Guild guild,
        String typed
    ) {
        String tag = typed.toUpperCase(Locale.ROOT);

        if (!GuildIdentity.validTag(tag)) {
            return fail(
                ctx,
                "A guild tag is " + GuildIdentity.MIN_TAG_LENGTH + " to " + GuildIdentity.MAX_TAG_LENGTH
                    + " letters and digits."
            );
        }

        if (GuildsConfig.get().reserved(tag)) {
            return fail(
                ctx,
                "The tag " + tag + " is reserved."
            );
        }

        if (Guilds.data().tagTaken(
            tag,
            guild
        )) {
            return fail(
                ctx,
                "Another guild uses the tag " + tag + "."
            );
        }

        identify(
            ctx,
            guild,
            guild.identity.withTag(tag)
        );

        return ok(
            ctx,
            "The tag of " + guild.name + " is now " + tag + "."
        );
    }

    private static <T extends StringRepresentable> int pick(
        CommandContext<CommandSourceStack> ctx,
        String what,
        T[] values,
        BiFunction<GuildIdentity, T, GuildIdentity> change
    ) throws CommandSyntaxException {
        String name = StringArgumentType.getString(
            ctx,
            "choice"
        );
        Optional<T> choice = Arrays.stream(values)
            .filter(value -> value.getSerializedName().equals(name))
            .findFirst();

        if (choice.isEmpty()) {
            return fail(
                ctx,
                "Choose one of these: " + String.join(
                    ", ",
                    names(values)
                ) + "."
            );
        }

        return restyle(
            ctx,
            what,
            name,
            identity -> change.apply(
                identity,
                choice.get()
            )
        );
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> symbolOffset(String axis) {
        return Commands.argument(
            axis,
            IntegerArgumentType.integer(
                -GuildIdentity.MAX_SYMBOL_OFFSET,
                GuildIdentity.MAX_SYMBOL_OFFSET
            )
        );
    }

    private static int placeSymbol(
        CommandContext<CommandSourceStack> ctx,
        int x,
        int y
    ) throws CommandSyntaxException {
        return restyle(
            ctx,
            "symbol position",
            x + " " + y,
            identity -> identity.withSymbolAt(
                x,
                y
            )
        );
    }

    private static int restyle(
        CommandContext<CommandSourceStack> ctx,
        String what,
        String name,
        UnaryOperator<GuildIdentity> change
    ) throws CommandSyntaxException {
        Guild guild = managed(
            ctx.getSource().getPlayerOrException(),
            GuildRank.GUILDMASTER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.GUILDMASTER
            );
        }

        GuildIdentity identity = change.apply(guild.identity);

        if (identity.symbolHidden()) {
            return fail(
                ctx,
                "The symbol needs a different color from the emblem, or it cannot be seen."
            );
        }

        identify(
            ctx,
            guild,
            identity
        );

        return ok(
            ctx,
            "The " + what + " of " + guild.name + " is now " + name + "."
        );
    }

    private static void identify(
        CommandContext<CommandSourceStack> ctx,
        Guild guild,
        GuildIdentity identity
    ) {
        guild.identity = identity;
        Guilds.data().setDirty();

        GuildNames.refresh(
            ctx.getSource().getServer(),
            guild.members
        );
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> choice(StringRepresentable[] values) {
        return Commands.argument(
            "choice",
            StringArgumentType.word()
        ).suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
            names(values),
            builder
        ));
    }

    private static List<String> names(StringRepresentable[] values) {
        return Arrays.stream(values).map(StringRepresentable::getSerializedName).toList();
    }

    private static int fee(
        CommandContext<CommandSourceStack> ctx,
        String amount
    ) throws CommandSyntaxException {
        Guild guild = managed(
            ctx.getSource().getPlayerOrException(),
            GuildRank.GUILDMASTER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.GUILDMASTER
            );
        }

        long pice = Currency.parse(amount);

        if (pice < 0) {
            return fail(
                ctx,
                "Write the fee like 5 or 5.25."
            );
        }

        guild.joinFee = pice;
        Guilds.data().setDirty();

        return ok(
            ctx,
            "The join fee of " + guild.name + " is now " + Currency.format(pice) + "."
        );
    }

    private static int commission(
        CommandContext<CommandSourceStack> ctx,
        int percent
    ) throws CommandSyntaxException {
        Guild guild = managed(
            ctx.getSource().getPlayerOrException(),
            GuildRank.GUILDMASTER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.GUILDMASTER
            );
        }

        guild.commissionPercent = percent;
        Guilds.data().setDirty();

        return ok(
            ctx,
            "The contract commission of " + guild.name + " is now " + percent + "%."
        );
    }

    private static int dues(
        CommandContext<CommandSourceStack> ctx,
        String amount
    ) throws CommandSyntaxException {
        Guild guild = payrollGuild(ctx);

        if (guild == null) {
            return 0;
        }

        long pice = Currency.parse(amount);
        long max = GuildsConfig.get().maxDuesPice;

        if (pice < 0 || pice > max) {
            return fail(
                ctx,
                "Set dues from 0 to " + Currency.format(max) + "."
            );
        }

        MinecraftServer server = ctx.getSource().getServer();
        boolean raised = pice > guild.payroll.dues;
        guild.payroll.dues = pice;

        if (raised) {
            guild.payroll.restart(Billing.today(server));
        }

        return payrollChanged(
            ctx,
            guild,
            "The dues of " + guild.name + " are now " + Currency.format(pice) + " every " + guild.payroll.days
                + " in-game days. Next payday in " + Paydays.daysLeft(
                    server,
                    guild
                ) + "."
        );
    }

    private static int rankPay(
        CommandContext<CommandSourceStack> ctx,
        GuildRank rank,
        String amount
    ) throws CommandSyntaxException {
        Guild guild = payrollGuild(ctx);

        if (guild == null) {
            return 0;
        }

        long pice = Currency.parse(amount);

        if (pice < 0) {
            return fail(
                ctx,
                "Write the pay like 5 or 5.25."
            );
        }

        guild.payroll.pay.put(
            rank,
            pice
        );

        return payrollChanged(
            ctx,
            guild,
            "The " + rank.getSerializedName() + " pay of " + guild.name + " is now " + Currency.format(pice)
                + " every " + guild.payroll.days + " in-game days."
        );
    }

    private static int payday(
        CommandContext<CommandSourceStack> ctx,
        int days
    ) throws CommandSyntaxException {
        Guild guild = payrollGuild(ctx);

        if (guild == null) {
            return 0;
        }

        GuildsConfig config = GuildsConfig.get();

        if (days < config.minPaydayDays || days > config.maxPaydayDays) {
            return fail(
                ctx,
                "Set payday to every " + config.minPaydayDays + " to " + config.maxPaydayDays + " in-game days."
            );
        }

        guild.payroll.days = days;
        guild.payroll.restart(Billing.today(ctx.getSource().getServer()));

        return payrollChanged(
            ctx,
            guild,
            "Payday at " + guild.name + " is now every " + days + " in-game days, starting today."
        );
    }

    private static Guild payrollGuild(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Guild guild = managed(
            ctx.getSource().getPlayerOrException(),
            GuildRank.GUILDMASTER
        );

        if (guild == null) {
            refuse(
                ctx,
                GuildRank.GUILDMASTER
            );

            return null;
        }

        if (guild.isPublic) {
            fail(
                ctx,
                "The public guild has no dues or pay."
            );

            return null;
        }

        return guild;
    }

    private static int payrollChanged(
        CommandContext<CommandSourceStack> ctx,
        Guild guild,
        String message
    ) {
        Guilds.data().setDirty();

        announce(
            ctx.getSource().getServer(),
            guild,
            ctx.getSource().getPlayer(),
            message
        );

        return ok(
            ctx,
            message
        );
    }

    private static String payrollTerms(Guild guild) {
        List<String> pay = new ArrayList<>();

        for (GuildRank rank : GuildRank.values()) {
            if (guild.payroll.pay(rank) > 0L) {
                pay.add(rank.getSerializedName() + " " + Currency.format(guild.payroll.pay(rank)));
            }
        }

        return "\nDues: " + Currency.format(guild.payroll.dues) + " every " + guild.payroll.days + " in-game days"
            + "\nPay: " + (pay.isEmpty() ? "none" : String.join(
                ", ",
                pay
            ));
    }

    private static int transfer(
        CommandContext<CommandSourceStack> ctx,
        String name
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = managed(
            player,
            GuildRank.GUILDMASTER
        );

        if (guild == null) {
            return fail(
                ctx,
                "Only the guildmaster can transfer the guild."
            );
        }

        return appoint(
            ctx,
            guild,
            name,
            guild.isPublic && Guilds.isAdmin(player)
        );
    }

    private static int adminTransfer(
        CommandContext<CommandSourceStack> ctx,
        String guildName,
        String name
    ) {
        Guild guild = Guilds.data().byName(guildName);

        if (guild == null) {
            return fail(
                ctx,
                "No guild is called " + guildName + "."
            );
        }

        return appoint(
            ctx,
            guild,
            name,
            guild.isPublic
        );
    }

    private static int appoint(
        CommandContext<CommandSourceStack> ctx,
        Guild guild,
        String name,
        boolean anyOnline
    ) {
        MinecraftServer server = ctx.getSource().getServer();
        UUID target = memberByName(
            guild,
            name
        );

        if (target == null && anyOnline) {
            ServerPlayer online = server.getPlayerList().getPlayerByName(name);
            target = online == null ? null : online.getUUID();
        }

        if (target == null) {
            return fail(
                ctx,
                name + " is not in " + guild.name + "."
            );
        }

        if (target.equals(guild.master)) {
            return fail(
                ctx,
                name + " is already the guildmaster of " + guild.name + "."
            );
        }

        if (!guild.has(target) && Guilds.data().guildOf(target) != null) {
            return fail(
                ctx,
                name + " already belongs to a guild."
            );
        }

        if (guild.banished.contains(target)) {
            return fail(
                ctx,
                name + " is banished from " + guild.name + "."
            );
        }

        handOver(
            ctx,
            guild,
            target
        );

        return ok(
            ctx,
            name + " is now the guildmaster of " + guild.name + "."
        );
    }

    private static int succeed(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = Guilds.data().guildOf(player.getUUID());

        if (guild == null) {
            return fail(
                ctx,
                "You are not in a guild."
            );
        }

        if (guild.isPublic) {
            return fail(
                ctx,
                "Only an admin can replace the guildmaster of a public guild."
            );
        }

        if (guild.rank(player.getUUID()) != GuildRank.OFFICER) {
            return fail(
                ctx,
                "Only an officer can succeed the guildmaster."
            );
        }

        if (guild.master == null) {
            return fail(
                ctx,
                guild.name + " has no guildmaster to succeed."
            );
        }

        String master = Guilds.nameOf(guild.master);

        if (ctx.getSource().getServer().getPlayerList().getPlayer(guild.master) != null) {
            return fail(
                ctx,
                master + " is online."
            );
        }

        long left = Guilds.absenceLeft(guild);

        if (left > 0) {
            long day = TimeUnit.DAYS.toMillis(1);
            long daysLeft = (left + day - 1) / day;

            return fail(
                ctx,
                master + " was seen less than " + GuildsConfig.get().absentMasterDays + " days ago. Days left: " + daysLeft + "."
            );
        }

        handOver(
            ctx,
            guild,
            player.getUUID()
        );

        return ok(
            ctx,
            "You are now the guildmaster of " + guild.name + "."
        );
    }

    private static void handOver(
        CommandContext<CommandSourceStack> ctx,
        Guild guild,
        UUID next
    ) {
        guild.setMaster(next);
        Guilds.data().setDirty();

        GuildNames.refresh(
            ctx.getSource().getServer(),
            List.of(next)
        );

        announce(
            ctx.getSource().getServer(),
            guild,
            ctx.getSource().getPlayer(),
            Guilds.nameOf(next) + " is now the guildmaster of " + guild.name + "."
        );
    }

    private static int deposit(
        CommandContext<CommandSourceStack> ctx,
        String amount
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild own = Guilds.data().guildOf(player.getUUID());
        Guild guild = own != null ? own : managed(
            player,
            GuildRank.MEMBER
        );

        if (guild == null) {
            return fail(
                ctx,
                "You are not in a guild."
            );
        }

        long pice = Currency.parse(amount);

        if (pice <= 0) {
            return fail(
                ctx,
                "Name an amount above zero."
            );
        }

        if (!Wallet.withdraw(
            player,
            pice
        )) {
            return fail(
                ctx,
                "Your wallet does not hold " + Currency.format(pice) + "."
            );
        }

        MinecraftServer server = ctx.getSource().getServer();

        GuildAccounts.move(
            server,
            guild,
            pice,
            "Deposit by " + player.getName().getString()
        );

        logTreasury(
            player,
            guild,
            pice,
            -pice
        );

        return ok(
            ctx,
            "Deposited " + Currency.format(pice) + ". The treasury holds " + Currency.format(GuildAccounts.balance(
                server,
                guild
            )) + "."
        );
    }

    private static int withdraw(
        CommandContext<CommandSourceStack> ctx,
        String amount
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = managed(
            player,
            GuildRank.GUILDMASTER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.GUILDMASTER
            );
        }

        MinecraftServer server = ctx.getSource().getServer();
        long balance = GuildAccounts.balance(
            server,
            guild
        );
        long asked = Currency.parse(amount);

        if (asked <= 0 || asked > balance) {
            return fail(
                ctx,
                "The treasury holds " + Currency.format(balance) + "."
            );
        }

        long room = Payout.headroom(player);

        if (room <= 0) {
            return fail(
                ctx,
                "Your wallet is full."
            );
        }

        long pice = Math.min(
            asked,
            room
        );

        GuildAccounts.move(
            server,
            guild,
            -pice,
            "Withdrawal by " + player.getName().getString()
        );

        Wallet.deposit(
            player,
            pice
        );

        logTreasury(
            player,
            guild,
            pice,
            pice
        );

        return ok(
            ctx,
            "Withdrew " + Currency.format(pice) + ". The treasury holds " + Currency.format(balance - pice) + "."
        );
    }

    private static void logTreasury(
        ServerPlayer player,
        Guild guild,
        long gross,
        long change
    ) {
        History.log(
            player,
            new HistoryEntry(
                Billing.today(player.level().getServer()),
                HistoryCategory.PAYMENT,
                "",
                0,
                gross,
                0L,
                change,
                guild.name + " treasury"
            )
        );
    }

    private static int depot(
        CommandContext<CommandSourceStack> ctx,
        String guildName
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = guildName == null ? managed(
            player,
            GuildRank.OFFICER
        ) : Guilds.data().byName(guildName);

        if (guild == null) {
            return guildName == null ? refuse(
                ctx,
                GuildRank.OFFICER
            ) : fail(
                ctx,
                "No guild is called " + guildName + "."
            );
        }

        DepotBlockEntity depot = GuildAccounts.depotNearby(
            player,
            player.getUUID()
        );

        if (depot == null) {
            return fail(
                ctx,
                "Stand at a depot you own, or look at it."
            );
        }

        GuildAccounts.transfer(
            player,
            depot,
            guild.id,
            guild.name
        );

        return ok(
            ctx,
            "This depot, its stock and its shop now belong to " + guild.name + "."
        );
    }

    private static int releaseDepot(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = managed(
            player,
            GuildRank.GUILDMASTER
        );

        if (guild == null) {
            return refuse(
                ctx,
                GuildRank.GUILDMASTER
            );
        }

        DepotBlockEntity depot = GuildAccounts.depotNearby(
            player,
            guild.id
        );

        if (depot == null) {
            return fail(
                ctx,
                "Stand at a depot " + guild.name + " owns, or look at it."
            );
        }

        GuildAccounts.transfer(
            player,
            depot,
            player.getUUID(),
            player.getName().getString()
        );

        return ok(
            ctx,
            "This depot, its stock and its shop now belong to you."
        );
    }

    private static int bind(
        CommandContext<CommandSourceStack> ctx,
        String guildName
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = guildName == null ? managed(
            player,
            GuildRank.OFFICER
        ) : Guilds.data().byName(guildName);

        if (guild == null) {
            return guildName == null ? refuse(
                ctx,
                GuildRank.OFFICER
            ) : fail(
                ctx,
                "No guild is called " + guildName + "."
            );
        }

        BlockPos looked = lookedAt(player);
        BlockState lookedState = looked == null ? null : player.level().getBlockState(looked);
        BlockPos main = lookedState != null && lookedState.getBlock() instanceof QuestBoardBlock ? QuestBoardBlock.mainPos(
            looked,
            lookedState
        ) : looked;

        if (main == null || !(player.level().getBlockEntity(main) instanceof QuestBoardBlockEntity board)) {
            return fail(
                ctx,
                "Look at a quest board."
            );
        }

        board.bind(guild.id);

        return ok(
            ctx,
            "This quest board now lists the quests and contracts of " + guild.name + "."
        );
    }

    private static BlockPos lookedAt(ServerPlayer player) {
        HitResult hit = player.pick(
            LOOK_REACH,
            1.0f,
            false
        );

        return hit.getType() == HitResult.Type.BLOCK ? ((BlockHitResult) hit).getBlockPos() : null;
    }

    private static int info(
        CommandContext<CommandSourceStack> ctx,
        String name
    ) {
        GuildData data = Guilds.data();
        ServerPlayer player = ctx.getSource().getPlayer();
        Guild own = player == null ? null : data.guildOf(player.getUUID());
        Guild guild = name != null ? data.byName(name) : own;

        if (guild == null) {
            return fail(
                ctx,
                name != null ? "No guild is called " + name + "." : "You are not in a guild."
            );
        }

        boolean member = player != null && guild.has(player.getUUID());
        StringBuilder text = new StringBuilder(guild.name + (guild.isPublic ? " (public)" : " (private)"));

        if (!guild.isPublic) {
            text.append("\nGrade: ")
                .append(Grades.of(guild))
                .append(" (renown ")
                .append(Grades.renown(guild))
                .append(")");

            if (!Grades.next(guild).isEmpty()) {
                text.append("\n").append(Grades.next(guild));
            }
        }

        text.append("\nTag: ").append(guild.identity.tag());
        text.append("\nGuildmaster: ").append(guild.master == null ? "the admins" : Guilds.nameOf(guild.master));
        text.append("\nMembers: ").append(guild.members.size());
        text.append("\nJoin fee: ").append(Currency.format(guild.joinFee));
        text.append("\nContract commission: ").append(guild.commissionPercent).append("%");

        if (!guild.isPublic) {
            text.append(payrollTerms(guild));
        }

        text.append("\nPortal: ").append(guild.portal == null ? "not assigned" : "assigned");
        text.append("\nOpen postings: ").append(data.bountiesOf(guild.id).stream().filter(Bounty::open).count());

        if (member) {
            text.append("\nYour rank: ").append(guild.rank(player.getUUID()).label());
            text.append("\nTreasury: ").append(Currency.format(GuildAccounts.balance(
                ctx.getSource().getServer(),
                guild
            )));
        }

        text.append("\nCharter: ").append(guild.charter.isEmpty() ? "(none)" : guild.charter);

        return ok(
            ctx,
            text.toString()
        );
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        GuildData data = Guilds.data();

        if (data.guilds.isEmpty()) {
            return ok(
                ctx,
                "There are no guilds yet."
            );
        }

        StringBuilder text = new StringBuilder("Guilds:");

        for (Guild guild : data.guilds) {
            text.append("\n")
                .append(guild.name)
                .append(guild.isPublic ? " (public)" : ", grade " + Grades.of(guild))
                .append(" - ")
                .append(guild.members.size())
                .append(" members, fee ")
                .append(Currency.format(guild.joinFee));
        }

        return ok(
            ctx,
            text.toString()
        );
    }

    private static int adminCreate(
        CommandContext<CommandSourceStack> ctx,
        String name
    ) {
        GuildData data = Guilds.data();
        String problem = checkName(
            data,
            name
        );

        if (problem != null) {
            return fail(
                ctx,
                problem
            );
        }

        if (data.guilds.stream().anyMatch(guild -> guild.isPublic)) {
            return fail(
                ctx,
                "The public guild already exists."
            );
        }

        Guild guild = new Guild(
            UUID.randomUUID(),
            name,
            true,
            null,
            GuildsConfig.get().contractCommissionPercent
        );
        data.add(guild);

        GuildAccounts.open(
            ctx.getSource().getServer(),
            guild
        );

        ServerPlayer player = ctx.getSource().getPlayer();
        DepotBlockEntity depot = player == null ? null : GuildAccounts.depotNearby(
            player,
            player.getUUID()
        );

        if (depot != null) {
            GuildAccounts.transfer(
                player,
                depot,
                guild.id,
                guild.name
            );
        }

        return ok(
            ctx,
            "Created the public guild " + name + "."
        );
    }

    private static int portalSet(
        CommandContext<CommandSourceStack> ctx,
        String name
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = Guilds.data().byName(name);

        if (guild == null) {
            return fail(
                ctx,
                "No guild is called " + name + "."
            );
        }

        ServerLevel level = (ServerLevel) player.level();

        if (DungeonDimension.isDungeon(level)) {
            return fail(
                ctx,
                "Assign the portal on the surface, not in the dungeon."
            );
        }

        BlockPos block = portalBlock(
            player,
            level
        );

        if (block == null) {
            return fail(
                ctx,
                "Stand in a dungeon portal or look at one."
            );
        }

        GlobalPos portal = GlobalPos.of(
            level.dimension(),
            DungeonPortals.anchorOf(
                level,
                block
            )
        );
        Guild owner = GuildPortals.ownerOf(portal);

        if (owner != null && owner != guild) {
            return fail(
                ctx,
                "That portal already belongs to " + owner.name + "."
            );
        }

        guild.portal = portal;
        Guilds.data().setDirty();

        return ok(
            ctx,
            guild.name + " now owns the portal at " + portal.pos().toShortString() + "."
        );
    }

    private static int portalClear(
        CommandContext<CommandSourceStack> ctx,
        String name
    ) {
        Guild guild = Guilds.data().byName(name);

        if (guild == null) {
            return fail(
                ctx,
                "No guild is called " + name + "."
            );
        }

        guild.portal = null;
        Guilds.data().setDirty();

        return ok(
            ctx,
            guild.name + " has no portal now."
        );
    }

    private static BlockPos portalBlock(
        ServerPlayer player,
        ServerLevel level
    ) {
        BlockPos looked = lookedAt(player);

        if (looked != null && level.getBlockState(looked).is(DungeonBlocks.DUNGEON_PORTAL)) {
            return looked;
        }

        BlockPos feet = player.blockPosition();

        return level.getBlockState(feet).is(DungeonBlocks.DUNGEON_PORTAL) ? feet : null;
    }

    private static Guild managed(
        ServerPlayer player,
        GuildRank needed
    ) {
        GuildData data = Guilds.data();
        Guild own = data.guildOf(player.getUUID());

        if (own != null && Guilds.allowed(
            player,
            own,
            needed
        )) {
            return own;
        }

        if (Guilds.isAdmin(player) && (own == null || own.isPublic)) {
            return data.guilds.stream().filter(guild -> guild.isPublic).findFirst().orElse(null);
        }

        return null;
    }

    private static UUID memberByName(
        Guild guild,
        String name
    ) {
        for (UUID member : guild.members) {
            if (Guilds.nameOf(member).equalsIgnoreCase(name)) {
                return member;
            }
        }

        return null;
    }

    private static String checkName(
        GuildData data,
        String name
    ) {
        int max = GuildsConfig.get().maxNameLength;

        if (name.length() > max || !name.matches("[A-Za-z0-9 '_-]+") || Guild.displayName(name).length() < 3) {
            return "A guild name is 3 to " + max + " letters, digits, spaces, apostrophes, dashes or underscores.";
        }

        if (data.byName(name) != null) {
            return "A guild with that name exists.";
        }

        return null;
    }

    private static int ok(
        CommandContext<CommandSourceStack> ctx,
        String message
    ) {
        ctx.getSource().sendSuccess(
            () -> Component.literal(message),
            false
        );

        return 1;
    }

    private static int refuse(
        CommandContext<CommandSourceStack> ctx,
        GuildRank needed
    ) {
        return fail(
            ctx,
            needed == GuildRank.GUILDMASTER ? "Only the guildmaster can do that." : "Only an officer can do that."
        );
    }

    private static int fail(
        CommandContext<CommandSourceStack> ctx,
        String message
    ) {
        ctx.getSource().sendFailure(Component.literal(message));

        return 0;
    }
}
