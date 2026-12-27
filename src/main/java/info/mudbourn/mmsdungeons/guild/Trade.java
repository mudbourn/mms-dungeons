package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmseconomy.economy.Billing;
import info.mudbourn.mmseconomy.economy.Currency;
import info.mudbourn.mmseconomy.economy.ServerLibrary;
import info.mudbourn.mmseconomy.economy.Tax;
import info.mudbourn.mmseconomy.economy.TaxKind;
import info.mudbourn.mmseconomy.economy.Treasury;
import info.mudbourn.mmseconomy.economy.Wallet;
import info.mudbourn.mmseconomy.history.History;
import info.mudbourn.mmseconomy.history.HistoryCategory;
import info.mudbourn.mmseconomy.history.HistoryEntry;
import info.mudbourn.mmseconomy.market.Depot;
import info.mudbourn.mmseconomy.market.ServerBuyList;
import info.mudbourn.mmseconomy.market.ServerShopCategory;
import info.mudbourn.mmsdungeons.config.GuildsConfig;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class Trade {

    static final int GUILDLESS_PERCENT = 50;
    static final int SPECIAL_MARKUP = 3;

    enum Action {
        HAND_IN,
        SELL_WANTED,
        SELL_STOCK,
        BUY_STOCK,
        BUY_SPECIAL
    }

    record Deal(
        Action action,
        UUID guild,
        String item,
        int count,
        int kept,
        long gross,
        long player,
        long guildShare,
        long council
    ) {
    }

    record Quote(Deal deal, String error) {

        private static Quote refuse(String error) {
            return new Quote(
                null,
                error
            );
        }
    }

    record Offer(
        int id,
        Deal deal
    ) {
    }

    private static final Map<UUID, Offer> PENDING = new HashMap<>();

    private Trade() {
    }

    static void forgetAll() {
        PENDING.clear();
    }

    static Offer pending(UUID player) {
        return PENDING.get(player);
    }

    static Quote offer(
        ServerPlayer player,
        Guild guild,
        Action action,
        String item,
        int count
    ) {
        Quote quote = quote(
            player,
            guild,
            action,
            item,
            count
        );

        if (quote.deal() == null) {
            PENDING.remove(player.getUUID());
        } else {
            PENDING.put(
                player.getUUID(),
                new Offer(
                    ThreadLocalRandom.current().nextInt(
                        1,
                        Integer.MAX_VALUE
                    ),
                    quote.deal()
                )
            );
        }

        return quote;
    }

    static Quote confirm(
        ServerPlayer player,
        int id
    ) {
        Offer offer = PENDING.get(player.getUUID());

        if (offer == null || Guilds.data().byId(offer.deal().guild()) == null) {
            return Quote.refuse("There is nothing to confirm.");
        }

        if (offer.id() != id) {
            return outdated(player);
        }

        Deal shown = offer.deal();
        Guild guild = Guilds.data().byId(shown.guild());
        Quote now = offer(
            player,
            guild,
            shown.action(),
            shown.item(),
            shown.count()
        );

        if (now.deal() == null) {
            return now;
        }

        if (!now.deal().equals(shown)) {
            return new Quote(
                now.deal(),
                "The figures changed. Check them and confirm again."
            );
        }

        PENDING.remove(player.getUUID());

        String error = execute(
            player,
            guild,
            now.deal()
        );

        return error == null ? now : Quote.refuse(error);
    }

    static Quote outdated(ServerPlayer player) {
        Offer offer = PENDING.get(player.getUUID());
        Guild guild = offer == null ? null : Guilds.data().byId(offer.deal().guild());

        if (guild == null) {
            return Quote.refuse("There is nothing to confirm.");
        }

        Quote now = offer(
            player,
            guild,
            offer.deal().action(),
            offer.deal().item(),
            offer.deal().count()
        );

        return now.deal() == null ? now : new Quote(
            now.deal(),
            "That deal is out of date. Check the figures and confirm again."
        );
    }

    static long half(String item) {
        return 4L * ServerBuyList.limitOf(
            item,
            GuildMarket.DEFAULT_LIMIT
        );
    }

    static List<String> describe(Deal deal) {
        String what = deal.count() + " x " + name(deal.item());

        return switch (deal.action()) {
            case HAND_IN -> List.of(
                "Hand in " + what + ", worth " + Currency.format(deal.gross())
                    + (deal.kept() > 0 ? " (" + deal.kept() + " kept in the depot)." : "."),
                "You get " + Currency.format(deal.player())
                    + (deal.guildShare() < 0L ? ", the guild pays " : ", the guild gets ")
                    + Currency.format(Math.abs(deal.guildShare()))
                    + ", the council gets " + Currency.format(deal.council()) + "."
            );
            case SELL_WANTED -> List.of(
                "Sell " + what + " to the guild for " + Currency.format(deal.gross()) + ".",
                "You get " + Currency.format(deal.player()) + " after tax."
            );
            case SELL_STOCK -> List.of(
                "Sell " + what + " from the depot to the council, worth " + Currency.format(deal.gross()) + ".",
                "The guild gets " + Currency.format(deal.guildShare())
                    + ", the council gets " + Currency.format(deal.council()) + "."
            );
            case BUY_STOCK -> List.of(
                "Buy " + what + " from the council stock for " + Currency.format(deal.gross()) + ".",
                "The treasury pays. It arrives at the depot the next in-game day."
            );
            case BUY_SPECIAL -> List.of(
                "Buy " + what + " from the council for " + Currency.format(deal.gross()) + ".",
                "You pay from your wallet and get it now."
            );
        };
    }

    static String name(String item) {
        Item found = item(item);

        return found == null ? item : new ItemStack(found).getHoverName().getString();
    }

    static Item item(String item) {
        Identifier id = Identifier.tryParse(item);

        return id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
    }

    private static Quote quote(
        ServerPlayer player,
        Guild guild,
        Action action,
        String item,
        int count
    ) {
        Item found = item(item);
        int most = GuildsConfig.get().maxProofCount;

        if (found == null) {
            return Quote.refuse("There is no such item.");
        }

        if (count < 1 || count > most) {
            return Quote.refuse("The count runs from 1 to " + most + ".");
        }

        String key = BuiltInRegistries.ITEM.getKey(found).toString();

        try {
            return switch (action) {
                case HAND_IN -> handIn(
                    player,
                    guild,
                    key,
                    new ItemStack(found),
                    count
                );
                case SELL_WANTED -> sellWanted(
                    player,
                    guild,
                    key,
                    new ItemStack(found),
                    count
                );
                case SELL_STOCK -> sellStock(
                    player,
                    guild,
                    key,
                    new ItemStack(found),
                    count
                );
                case BUY_STOCK -> buyStock(
                    player,
                    guild,
                    key,
                    count
                );
                case BUY_SPECIAL -> buySpecial(
                    player,
                    guild,
                    key,
                    new ItemStack(found),
                    count
                );
            };
        } catch (ArithmeticException overflow) {
            return Quote.refuse("That is more money than the server can count.");
        }
    }

    private static boolean atBoard(
        ServerPlayer player,
        Guild guild
    ) {
        return GuildNetworking.boardGuild(player) == guild;
    }

    private static boolean officer(
        ServerPlayer player,
        Guild guild
    ) {
        return !guild.isPublic && (Guilds.isAdmin(player) || Guilds.allowed(
            player,
            guild,
            GuildRank.OFFICER
        ));
    }

    static boolean trader(
        ServerPlayer player,
        Guild guild
    ) {
        Guild own = Guilds.data().guildOf(player.getUUID());

        return own == guild || own == null && guild.isPublic;
    }

    private static Quote handIn(
        ServerPlayer player,
        Guild guild,
        String item,
        ItemStack template,
        int count
    ) {
        if (!atBoard(
            player,
            guild
        ) || !trader(
            player,
            guild
        )) {
            return Quote.refuse("Hand in at your guild's board.");
        }

        if (ServerBuyList.priceOf(item) <= 0L) {
            return Quote.refuse("The council does not buy that.");
        }

        if (BountyService.count(
            player,
            template
        ) < count) {
            return Quote.refuse("You do not carry that many.");
        }

        MinecraftServer server = player.level().getServer();
        long stock = ServerLibrary.get(server).count(item);
        long half = half(item);
        long[] worth = new long[count + 1];

        for (int i = 0; i < count; i++) {
            worth[i + 1] = Math.addExact(
                worth[i],
                ServerBuyList.sellPriceAt(
                    item,
                    stock + i,
                    half
                )
            );
        }

        int kept = 0;

        if (!guild.isPublic && guild.market.rule(item).kept()) {
            List<Container> barrels = GuildAccounts.barrels(
                server,
                guild
            );
            int own = guild.market.rule(item).limit();
            int limit = own > 0 ? own : ServerBuyList.limitOf(
                item,
                GuildMarket.DEFAULT_LIMIT
            );

            kept = Math.max(
                0,
                Math.min(
                    count,
                    Math.min(
                        limit - Depot.count(
                            barrels,
                            template
                        ),
                        BountyDepots.room(
                            barrels,
                            template
                        )
                    )
                )
            );
        }

        int percent = guild.isPublic ? GUILDLESS_PERCENT : guild.market.share;
        long balance = GuildAccounts.balance(
            server,
            guild
        );

        while (true) {
            long sent = worth[count - kept];
            long total = Math.addExact(
                worth[kept],
                sent
            );
            long share = Payout.percentOf(
                total,
                percent
            );
            long council = guild.isPublic ? sent - share : Payout.percentOf(
                sent,
                GuildMarket.COUNCIL_PERCENT
            );
            long guildShare = sent - share - council;

            if (kept > 0 && Math.addExact(
                balance,
                guildShare
            ) < guild.market.reserve) {
                kept--;

                continue;
            }

            if (share > Payout.headroom(player)) {
                return Quote.refuse("Your wallet has no room for " + Currency.format(share) + ".");
            }

            return new Quote(
                new Deal(
                    Action.HAND_IN,
                    guild.id,
                    item,
                    count,
                    kept,
                    total,
                    share,
                    guildShare,
                    council
                ),
                null
            );
        }
    }

    private static Quote sellWanted(
        ServerPlayer player,
        Guild guild,
        String item,
        ItemStack template,
        int count
    ) {
        if (guild.isPublic || !atBoard(
            player,
            guild
        ) || !guild.has(player.getUUID())) {
            return Quote.refuse("Sell at your guild's board.");
        }

        GuildMarket.Order order = guild.market.orders.get(item);

        if (order == null || ServerBuyList.priceOf(item) > 0L) {
            return Quote.refuse("The guild does not want that.");
        }

        if (count > order.wanted()) {
            return Quote.refuse("The guild wants only " + order.wanted() + ".");
        }

        if (BountyService.count(
            player,
            template
        ) < count) {
            return Quote.refuse("You do not carry that many.");
        }

        MinecraftServer server = player.level().getServer();
        long gross = Math.multiplyExact(
            order.price(),
            count
        );
        long net = gross - Tax.on(
            gross,
            TaxKind.PAY
        );

        if (BountyDepots.room(
            GuildAccounts.barrels(
                server,
                guild
            ),
            template
        ) < count) {
            return Quote.refuse("The guild depot has no room.");
        }

        if (GuildAccounts.balance(
            server,
            guild
        ) < gross) {
            return Quote.refuse("The treasury cannot pay " + Currency.format(gross) + ".");
        }

        if (net > Payout.headroom(player)) {
            return Quote.refuse("Your wallet has no room for " + Currency.format(net) + ".");
        }

        return new Quote(
            new Deal(
                Action.SELL_WANTED,
                guild.id,
                item,
                count,
                count,
                gross,
                net,
                -gross,
                0L
            ),
            null
        );
    }

    private static Quote sellStock(
        ServerPlayer player,
        Guild guild,
        String item,
        ItemStack template,
        int count
    ) {
        if (!officer(
            player,
            guild
        )) {
            return Quote.refuse("Only officers sell from the depot.");
        }

        if (ServerBuyList.priceOf(item) <= 0L) {
            return Quote.refuse("The council does not buy that.");
        }

        MinecraftServer server = player.level().getServer();

        if (Depot.count(
            GuildAccounts.barrels(
                server,
                guild
            ),
            template
        ) < count) {
            return Quote.refuse("The guild depot does not hold that many.");
        }

        long worth = ServerBuyList.sellTotal(
            item,
            ServerLibrary.get(server).count(item),
            count,
            half(item)
        );
        long council = Payout.percentOf(
            worth,
            GuildMarket.COUNCIL_PERCENT
        );

        Math.addExact(
            GuildAccounts.balance(
                server,
                guild
            ),
            worth - council
        );

        return new Quote(
            new Deal(
                Action.SELL_STOCK,
                guild.id,
                item,
                count,
                0,
                worth,
                0L,
                worth - council,
                council
            ),
            null
        );
    }

    private static Quote buyStock(
        ServerPlayer player,
        Guild guild,
        String item,
        int count
    ) {
        if (!officer(
            player,
            guild
        )) {
            return Quote.refuse("Only officers buy from the council stock.");
        }

        long price = ServerBuyList.priceOf(item);
        MinecraftServer server = player.level().getServer();

        if (price <= 0L || ServerLibrary.get(server).count(item) < count) {
            return Quote.refuse("The council does not have that many.");
        }

        if (!GuildAccounts.hasDepot(
            server,
            guild
        )) {
            return Quote.refuse("The guild has no depot for the delivery.");
        }

        long cost = Math.addExact(
            Math.multiplyExact(
                price,
                3L * count
            ),
            1L
        ) / 2L;

        if (GuildAccounts.balance(
            server,
            guild
        ) < cost) {
            return Quote.refuse("The treasury cannot pay " + Currency.format(cost) + ".");
        }

        return new Quote(
            new Deal(
                Action.BUY_STOCK,
                guild.id,
                item,
                count,
                0,
                cost,
                0L,
                -cost,
                cost
            ),
            null
        );
    }

    private static Quote buySpecial(
        ServerPlayer player,
        Guild guild,
        String item,
        ItemStack template,
        int count
    ) {
        if (!guild.isPublic || !atBoard(
            player,
            guild
        )) {
            return Quote.refuse("Buy that at the council's board.");
        }

        long always = CouncilStock.alwaysPrice(template.getItem());
        long price = ServerBuyList.priceOf(item);

        if (always == 0L && (price <= 0L || ServerBuyList.categoryOf(item) != ServerShopCategory.UNOBTAINABLE)) {
            return Quote.refuse("The council does not make that.");
        }

        long cost = always > 0L
            ? Math.multiplyExact(
                always,
                (long) count
            )
            : Math.multiplyExact(
                price,
                (long) SPECIAL_MARKUP * count
            );

        if (!Wallet.canAfford(
            player,
            cost
        )) {
            return Quote.refuse("You need " + Currency.format(cost) + " in your wallet.");
        }

        if (inventoryRoom(
            player,
            template
        ) < count) {
            return Quote.refuse("You have no room for that many.");
        }

        return new Quote(
            new Deal(
                Action.BUY_SPECIAL,
                guild.id,
                item,
                count,
                0,
                cost,
                -cost,
                0L,
                cost
            ),
            null
        );
    }

    private static int inventoryRoom(
        ServerPlayer player,
        ItemStack template
    ) {
        int room = 0;

        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.isEmpty()) {
                room += template.getMaxStackSize();
            } else if (ItemStack.isSameItemSameComponents(
                stack,
                template
            )) {
                room += stack.getMaxStackSize() - stack.getCount();
            }
        }

        return room;
    }

    private static String execute(
        ServerPlayer player,
        Guild guild,
        Deal deal
    ) {
        MinecraftServer server = player.level().getServer();
        ItemStack template = new ItemStack(item(deal.item()));
        String goods = deal.count() + " x " + template.getHoverName().getString();
        ServerLibrary library = ServerLibrary.get(server);

        GuildAccounts.open(
            server,
            guild
        );

        if (deal.guildShare() != 0L && !GuildAccounts.move(
            server,
            guild,
            deal.guildShare(),
            goods + " (" + player.getName().getString() + ")"
        )) {
            return "The treasury cannot cover that.";
        }

        switch (deal.action()) {
            case HAND_IN -> {
                BountyService.remove(
                    player,
                    template,
                    deal.count()
                );

                if (deal.kept() > 0) {
                    Depot.insert(
                        GuildAccounts.barrels(
                            server,
                            guild
                        ),
                        template,
                        deal.kept()
                    );
                }

                if (deal.count() > deal.kept()) {
                    library.store(
                        deal.item(),
                        deal.count() - deal.kept()
                    );
                }

                Treasury.get(server).credit(deal.council());
                Wallet.deposit(
                    player,
                    deal.player()
                );
                Quota.handedIn(
                    guild,
                    player.getUUID(),
                    Math.multiplyExact(
                        ServerBuyList.priceOf(deal.item()),
                        deal.count()
                    )
                );
                log(
                    player,
                    HistoryCategory.PAYMENT,
                    deal,
                    0L,
                    guild.name
                );
                Milestones.handedIn(player);
            }
            case SELL_WANTED -> {
                BountyService.remove(
                    player,
                    template,
                    deal.count()
                );
                Depot.insert(
                    GuildAccounts.barrels(
                        server,
                        guild
                    ),
                    template,
                    deal.count()
                );
                Treasury.get(server).credit(deal.gross() - deal.player());
                Wallet.deposit(
                    player,
                    deal.player()
                );

                GuildMarket.Order order = guild.market.orders.get(deal.item());

                if (order.wanted() == deal.count()) {
                    guild.market.orders.remove(deal.item());
                } else {
                    guild.market.orders.put(
                        deal.item(),
                        new GuildMarket.Order(
                            order.price(),
                            order.wanted() - deal.count()
                        )
                    );
                }

                log(
                    player,
                    HistoryCategory.PAYMENT,
                    deal,
                    deal.gross() - deal.player(),
                    guild.name
                );
            }
            case SELL_STOCK -> {
                Depot.take(
                    GuildAccounts.barrels(
                        server,
                        guild
                    ),
                    template,
                    deal.count()
                );
                library.store(
                    deal.item(),
                    deal.count()
                );
                Treasury.get(server).credit(deal.council());
            }
            case BUY_STOCK -> {
                library.take(
                    deal.item(),
                    deal.count()
                );
                Treasury.get(server).credit(deal.gross());
                Shipping.queueStock(
                    server,
                    Guilds.data(),
                    guild,
                    template,
                    deal.count()
                );
            }
            case BUY_SPECIAL -> {
                if (!Wallet.withdraw(
                    player,
                    deal.gross()
                )) {
                    return "You cannot afford that.";
                }

                Treasury.get(server).credit(deal.gross());
                give(
                    player,
                    template,
                    deal.count()
                );
                log(
                    player,
                    HistoryCategory.PURCHASE,
                    deal,
                    0L,
                    guild.name
                );
            }
        }

        Guilds.data().setDirty();

        return null;
    }

    private static void give(
        ServerPlayer player,
        ItemStack template,
        int count
    ) {
        Inventory inventory = player.getInventory();
        int left = count;

        while (left > 0) {
            int size = Math.min(
                left,
                template.getMaxStackSize()
            );

            inventory.add(template.copyWithCount(size));
            left -= size;
        }
    }

    private static void log(
        ServerPlayer player,
        HistoryCategory category,
        Deal deal,
        long tax,
        String counterparty
    ) {
        long paid = deal.player();

        History.log(
            player,
            new HistoryEntry(
                Billing.today(player.level().getServer()),
                category,
                name(deal.item()),
                deal.count(),
                Math.abs(paid) + tax,
                tax,
                paid,
                counterparty
            )
        );
    }
}
