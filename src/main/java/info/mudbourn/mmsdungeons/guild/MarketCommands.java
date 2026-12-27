package info.mudbourn.mmsdungeons.guild;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import info.mudbourn.mmseconomy.economy.Currency;
import info.mudbourn.mmseconomy.market.ServerBuyList;
import info.mudbourn.mmsdungeons.config.GuildsConfig;
import java.util.function.BiConsumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

final class MarketCommands {

    private interface Target {
        Guild of(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException;
    }

    private interface Change {
        String apply(
            CommandContext<CommandSourceStack> ctx,
            Guild guild
        ) throws CommandSyntaxException;
    }

    private MarketCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> guild = Commands.literal("guild");

        guild.then(Commands.literal("market")
            .executes(MarketCommands::list)
            .then(trade(
                "handin",
                Trade.Action.HAND_IN,
                MarketCommands::boardGuild
            ))
            .then(trade(
                "order",
                Trade.Action.SELL_WANTED,
                MarketCommands::boardGuild
            ))
            .then(trade(
                "buy",
                Trade.Action.BUY_SPECIAL,
                MarketCommands::boardGuild
            ))
            .then(Commands.literal("confirm")
                .then(Commands.argument(
                        "deal",
                        IntegerArgumentType.integer(1)
                    )
                    .executes(MarketCommands::confirm))));
        guild.then(Commands.literal("quota")
            .executes(MarketCommands::quota)
            .then(Commands.literal("pay")
                .then(Commands.argument(
                        "amount",
                        StringArgumentType.word()
                    )
                    .executes(MarketCommands::pay))));
        settings(
            guild,
            MarketCommands::ownGuild,
            false
        );

        LiteralArgumentBuilder<CommandSourceStack> admin = Commands.literal("admin")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        LiteralArgumentBuilder<CommandSourceStack> market = Commands.literal("market");
        var named = GuildCommands.guildArgument("guild");

        settings(
            named,
            MarketCommands::namedGuild,
            true
        );
        market.then(named);
        admin.then(market);
        guild.then(admin);
        dispatcher.register(guild);
    }

    private static void settings(
        ArgumentBuilder<CommandSourceStack, ?> parent,
        Target target,
        boolean admin
    ) {
        parent.then(Commands.literal("share")
            .then(Commands.argument(
                    "percent",
                    IntegerArgumentType.integer(
                        GuildMarket.MIN_SHARE,
                        GuildMarket.MAX_SHARE
                    )
                )
                .executes(ctx -> change(
                    ctx,
                    target,
                    admin ? null : GuildRank.OFFICER,
                    (context, guild) -> {
                        guild.market.share = IntegerArgumentType.getInteger(
                            context,
                            "percent"
                        );

                        return "Members now get " + guild.market.share + "% of what they hand in.";
                    }
                ))));
        parent.then(Commands.literal("reserve")
            .then(Commands.argument(
                    "amount",
                    StringArgumentType.word()
                )
                .executes(ctx -> change(
                    ctx,
                    target,
                    admin ? null : GuildRank.GUILDMASTER,
                    (context, guild) -> {
                        long amount = money(
                            context,
                            "amount"
                        );

                        if (amount < 0L) {
                            return null;
                        }

                        guild.market.reserve = amount;

                        return "The treasury reserve is now " + Currency.format(amount) + ".";
                    }
                ))));
        parent.then(Commands.literal("penalty")
            .then(Commands.argument(
                    "percent",
                    IntegerArgumentType.integer(
                        GuildMarket.MIN_PENALTY,
                        GuildMarket.MAX_PENALTY
                    )
                )
                .executes(ctx -> change(
                    ctx,
                    target,
                    admin ? null : GuildRank.GUILDMASTER,
                    (context, guild) -> {
                        guild.market.penaltyPercent = IntegerArgumentType.getInteger(
                            context,
                            "percent"
                        );

                        return "The quota penalty is now " + guild.market.penaltyPercent + "% of the shortfall.";
                    }
                ))));
        parent.then(Commands.literal("setquota")
            .then(Commands.argument(
                    "amount",
                    StringArgumentType.word()
                )
                .executes(ctx -> change(
                    ctx,
                    target,
                    admin ? null : GuildRank.GUILDMASTER,
                    (context, guild) -> {
                        long amount = money(
                            context,
                            "amount"
                        );
                        long most = GuildsConfig.get().quotaMax;

                        if (amount < 0L || amount > most) {
                            return null;
                        }

                        guild.market.quota = amount;

                        return "The quota is " + Currency.format(amount) + " from the next payday.";
                    }
                ))));
        parent.then(Commands.literal("route")
            .then(item()
                .then(Commands.literal("sent")
                    .executes(ctx -> route(
                        ctx,
                        target,
                        admin,
                        false
                    )))
                .then(Commands.literal("kept")
                    .executes(ctx -> route(
                        ctx,
                        target,
                        admin,
                        true
                    )))));
        parent.then(Commands.literal("limit")
            .then(item()
                .then(Commands.argument(
                        "count",
                        IntegerArgumentType.integer(0)
                    )
                    .executes(ctx -> change(
                        ctx,
                        target,
                        admin ? null : GuildRank.OFFICER,
                        (context, guild) -> {
                            String item = itemName(context);
                            int count = IntegerArgumentType.getInteger(
                                context,
                                "count"
                            );

                            guild.market.setRule(
                                item,
                                new GuildMarket.ItemRule(
                                    guild.market.rule(item).kept(),
                                    count
                                )
                            );

                            return count == 0
                                ? Trade.name(item) + " uses the price list's limit."
                                : "The guild keeps up to " + count + " x " + Trade.name(item) + ".";
                        }
                    )))));
        parent.then(Commands.literal("wanted")
            .then(Commands.literal("add")
                .then(item()
                    .then(Commands.argument(
                            "price",
                            StringArgumentType.word()
                        )
                        .then(Commands.argument(
                                "count",
                                IntegerArgumentType.integer(1)
                            )
                            .executes(ctx -> change(
                                ctx,
                                target,
                                admin ? null : GuildRank.OFFICER,
                                MarketCommands::want
                            ))))))
            .then(Commands.literal("remove")
                .then(item()
                    .executes(ctx -> change(
                        ctx,
                        target,
                        admin ? null : GuildRank.OFFICER,
                        (context, guild) -> guild.market.orders.remove(itemName(context)) == null
                            ? null
                            : "Removed."
                    )))));
        parent.then(Commands.literal("stock")
            .then(trade(
                "sell",
                Trade.Action.SELL_STOCK,
                target
            ))
            .then(trade(
                "buy",
                Trade.Action.BUY_STOCK,
                target
            )));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> item() {
        return Commands.argument(
            "item",
            IdentifierArgument.id()
        );
    }

    private static String itemName(CommandContext<CommandSourceStack> ctx) {
        return IdentifierArgument.getId(
            ctx,
            "item"
        ).toString();
    }

    private static long money(
        CommandContext<CommandSourceStack> ctx,
        String argument
    ) {
        return Currency.parse(StringArgumentType.getString(
            ctx,
            argument
        ));
    }

    private static String want(
        CommandContext<CommandSourceStack> ctx,
        Guild guild
    ) {
        String item = itemName(ctx);
        long price = money(
            ctx,
            "price"
        );
        int count = IntegerArgumentType.getInteger(
            ctx,
            "count"
        );

        if (Trade.item(item) == null || price <= 0L || ServerBuyList.priceOf(item) > 0L) {
            return null;
        }

        guild.market.orders.put(
            item,
            new GuildMarket.Order(
                price,
                count
            )
        );

        return "The guild now buys up to " + count + " x " + Trade.name(item) + " at " + Currency.format(price) + ".";
    }

    private static int route(
        CommandContext<CommandSourceStack> ctx,
        Target target,
        boolean admin,
        boolean kept
    ) throws CommandSyntaxException {
        return change(
            ctx,
            target,
            admin ? null : GuildRank.OFFICER,
            (context, guild) -> {
                String item = itemName(context);

                guild.market.setRule(
                    item,
                    new GuildMarket.ItemRule(
                        kept,
                        guild.market.rule(item).limit()
                    )
                );

                return Trade.name(item) + (kept ? " is now kept in the depot." : " is now sent to the council.");
            }
        );
    }

    private static int change(
        CommandContext<CommandSourceStack> ctx,
        Target target,
        GuildRank needed,
        Change change
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = target.of(ctx);

        if (guild == null || guild.isPublic) {
            return say(
                ctx,
                "There is no such private guild.",
                true
            );
        }

        if (needed != null && !Guilds.isAdmin(player) && !Guilds.allowed(
            player,
            guild,
            needed
        )) {
            return say(
                ctx,
                needed == GuildRank.GUILDMASTER ? "Only the guildmaster can do that." : "Only an officer can do that.",
                true
            );
        }

        String done = change.apply(
            ctx,
            guild
        );

        if (done != null) {
            Guilds.data().setDirty();
        }

        return report(
            ctx,
            guild,
            done != null ? done : "That value is not allowed.",
            done == null
        );
    }

    private static LiteralArgumentBuilder<CommandSourceStack> trade(
        String name,
        Trade.Action action,
        Target target
    ) {
        return Commands.literal(name)
            .then(item()
                .then(Commands.argument(
                        "count",
                        IntegerArgumentType.integer(1)
                    )
                    .executes(ctx -> offer(
                        ctx,
                        action,
                        target
                    ))));
    }

    private static int offer(
        CommandContext<CommandSourceStack> ctx,
        Trade.Action action,
        Target target
    ) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = target.of(ctx);

        if (guild == null) {
            return say(
                ctx,
                "Stand at your guild's board.",
                true
            );
        }

        String item = itemName(ctx);
        int count = IntegerArgumentType.getInteger(
            ctx,
            "count"
        );

        withDepot(
            player,
            guild,
            () -> answer(
                ctx,
                guild,
                Trade.offer(
                    player,
                    guild,
                    action,
                    item,
                    count
                )
            )
        );

        return 1;
    }

    private static void withDepot(
        ServerPlayer player,
        Guild guild,
        Runnable body
    ) {
        withDepot(
            player,
            guild,
            body,
            () -> player.sendSystemMessage(Component.literal(GuildAccounts.DEPOT_FAILED))
        );
    }

    private static void withDepot(
        ServerPlayer player,
        Guild guild,
        Runnable body,
        Runnable failed
    ) {
        GuildAccounts.withDepot(
            player.level().getServer(),
            guild,
            () -> {
                if (!player.hasDisconnected() && !player.isRemoved()) {
                    body.run();
                }
            },
            () -> {
                if (!player.hasDisconnected() && !player.isRemoved()) {
                    failed.run();
                }
            }
        );
    }

    private static void answer(
        CommandContext<CommandSourceStack> ctx,
        Guild guild,
        Trade.Quote quote
    ) {
        if (quote.deal() == null) {
            report(
                ctx,
                guild,
                quote.error(),
                true
            );

            return;
        }

        if (GuildNetworking.boardGuild(ctx.getSource().getPlayer()) == guild) {
            MarketView.send(
                ctx.getSource().getPlayer(),
                guild,
                quote.error() == null ? "" : quote.error(),
                quote.error() != null
            );

            return;
        }

        if (quote.error() != null) {
            say(
                ctx,
                quote.error(),
                true
            );
        }

        Trade.describe(quote.deal()).forEach(line -> say(
            ctx,
            line,
            false
        ));

        int id = Trade.pending(ctx.getSource().getPlayer().getUUID()).id();

        ctx.getSource().sendSuccess(
            () -> Component.literal("[Confirm]")
                .withStyle(style -> style
                    .withUnderlined(true)
                    .withClickEvent(new ClickEvent.RunCommand("/guild market confirm " + id))),
            false
        );
    }

    private static int confirm(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        confirm(
            ctx,
            ctx.getSource().getPlayerOrException(),
            IntegerArgumentType.getInteger(
                ctx,
                "deal"
            )
        );

        return 1;
    }

    private static void confirm(
        CommandContext<CommandSourceStack> ctx,
        ServerPlayer player,
        int id
    ) {
        Trade.Offer offer = Trade.pending(player.getUUID());
        Guild guild = offer == null ? null : Guilds.data().byId(offer.deal().guild());

        if (guild == null) {
            say(
                ctx,
                "There is nothing to confirm.",
                true
            );

            return;
        }

        boolean stale = offer.id() != id;

        withDepot(
            player,
            guild,
            () -> {
                Trade.Offer latest = Trade.pending(player.getUUID());

                if (latest != null && !latest.deal().guild().equals(guild.id)) {
                    confirm(
                        ctx,
                        player,
                        id
                    );

                    return;
                }

                Trade.Quote quote = stale ? Trade.outdated(player) : Trade.confirm(
                    player,
                    id
                );

                if (quote.error() == null) {
                    report(
                        ctx,
                        guild,
                        "Done. " + Trade.describe(quote.deal()).get(0),
                        false
                    );
                } else {
                    answer(
                        ctx,
                        guild,
                        quote
                    );
                }
            }
        );
    }

    private static int list(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = boardGuild(ctx);

        if (guild == null) {
            return say(
                ctx,
                "Stand at a quest board.",
                true
            );
        }

        withDepot(
            player,
            guild,
            () -> MarketView.send(
                player,
                guild,
                "",
                false
            )
        );

        return 1;
    }

    private static int quota(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = ownGuild(ctx);

        if (guild == null || guild.isPublic) {
            return say(
                ctx,
                "You have no quota.",
                true
            );
        }

        long owed = Quota.shortfall(
            guild,
            player.getUUID()
        );
        String text = "Handed in " + Currency.format(guild.market.state(player.getUUID()).handed()) + " of "
            + Currency.format(guild.market.quota) + ". In-game days until payday: "
            + Paydays.daysLeft(
                player.level().getServer(),
                guild
            ) + ".";

        if (owed > 0L) {
            text += " You owe " + Currency.format(owed) + " in materials, or a penalty of "
                + Currency.format(Quota.penalty(
                    guild,
                    player.getUUID()
                )) + ".";
        }

        return say(
            ctx,
            text,
            false
        );
    }

    private static int pay(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Guild guild = ownGuild(ctx);

        if (guild == null || guild.isPublic) {
            return say(
                ctx,
                "You owe no quota penalty.",
                true
            );
        }

        String error = Quota.pay(
            player,
            guild,
            money(
                ctx,
                "amount"
            )
        );

        return report(
            ctx,
            guild,
            error != null ? error : "Penalty paid.",
            error != null
        );
    }

    private static Guild boardGuild(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return GuildNetworking.boardGuild(ctx.getSource().getPlayerOrException());
    }

    private static Guild ownGuild(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return Guilds.data().guildOf(ctx.getSource().getPlayerOrException().getUUID());
    }

    private static Guild namedGuild(CommandContext<CommandSourceStack> ctx) {
        return Guilds.data().byName(StringArgumentType.getString(
            ctx,
            "guild"
        ));
    }

    private static int report(
        CommandContext<CommandSourceStack> ctx,
        Guild guild,
        String message,
        boolean failed
    ) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player != null && GuildNetworking.boardGuild(player) == guild) {
            withDepot(
                player,
                guild,
                () -> MarketView.send(
                    player,
                    guild,
                    message,
                    failed
                ),
                () -> say(
                    ctx,
                    message,
                    failed
                )
            );

            return failed ? 0 : 1;
        }

        return say(
            ctx,
            message,
            failed
        );
    }

    private static int say(
        CommandContext<CommandSourceStack> ctx,
        String message,
        boolean failed
    ) {
        if (failed) {
            ctx.getSource().sendFailure(Component.literal(message));

            return 0;
        }

        ctx.getSource().sendSuccess(
            () -> Component.literal(message),
            false
        );

        return 1;
    }
}
