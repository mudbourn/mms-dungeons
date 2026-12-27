package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmseconomy.economy.ServerLibrary;
import info.mudbourn.mmseconomy.economy.Tax;
import info.mudbourn.mmseconomy.economy.TaxKind;
import info.mudbourn.mmseconomy.market.Depot;
import info.mudbourn.mmseconomy.market.ServerBuyList;
import info.mudbourn.mmseconomy.market.ServerShopCategory;
import info.mudbourn.mmsdungeons.net.MarketPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class MarketView {

    private MarketView() {
    }

    static void send(
        ServerPlayer player,
        Guild guild,
        String notice,
        boolean failed
    ) {
        MinecraftServer server = player.level().getServer();
        boolean trader = Trade.trader(
            player,
            guild
        );
        boolean officer = !guild.isPublic && guild.has(player.getUUID()) && Guilds.allowed(
            player,
            guild,
            GuildRank.OFFICER
        );
        Trade.Offer pending = Trade.pending(player.getUUID());
        boolean offered = pending != null && pending.deal().guild().equals(guild.id);
        List<String> deal = offered ? Trade.describe(pending.deal()) : List.of();
        UUID id = player.getUUID();

        ServerPlayNetworking.send(
            player,
            new MarketPayload(
                guild.id,
                trader,
                officer,
                new MarketPayload.Terms(
                    guild.isPublic,
                    guild.market.share,
                    guild.market.penaltyPercent,
                    guild.market.reserve,
                    GuildAccounts.balance(
                        server,
                        guild
                    ),
                    guild.market.quota,
                    guild.market.state(id).handed(),
                    Quota.shortfall(
                        guild,
                        id
                    ),
                    guild.has(id) ? Quota.penalty(
                        guild,
                        id
                    ) : 0L,
                    Paydays.daysLeft(
                        server,
                        guild
                    )
                ),
                rows(
                    player,
                    guild,
                    trader,
                    officer
                ),
                deal,
                offered ? pending.id() : 0,
                notice,
                failed
            )
        );
    }

    private static List<MarketPayload.Row> rows(
        ServerPlayer player,
        Guild guild,
        boolean trader,
        boolean officer
    ) {
        MinecraftServer server = player.level().getServer();
        ServerLibrary library = ServerLibrary.get(server);
        List<Container> barrels = guild.isPublic ? List.of() : GuildAccounts.barrels(
            server,
            guild
        );
        Set<String> items = new TreeSet<>(ServerBuyList.all().keySet());
        List<MarketPayload.Row> rows = new ArrayList<>();

        items.addAll(guild.market.orders.keySet());

        if (guild.isPublic) {
            for (Item item : CouncilStock.alwaysSold()) {
                items.add(BuiltInRegistries.ITEM.getKey(item).toString());
            }
        }

        for (String item : items) {
            Item found = Trade.item(item);

            if (found == null) {
                continue;
            }

            long always = guild.isPublic ? CouncilStock.alwaysPrice(found) : 0L;

            if (always > 0L) {
                rows.add(new MarketPayload.Row(
                    item,
                    0L,
                    0L,
                    BountyService.count(
                        player,
                        new ItemStack(found)
                    ),
                    0,
                    0L,
                    false,
                    0,
                    0L,
                    0,
                    always,
                    true
                ));

                continue;
            }

            long price = ServerBuyList.priceOf(item);
            GuildMarket.Order order = guild.market.orders.get(item);
            boolean special = guild.isPublic && ServerBuyList.categoryOf(item) == ServerShopCategory.UNOBTAINABLE;

            if (price <= 0L && order == null || !trader && !officer && !special) {
                continue;
            }

            ItemStack template = new ItemStack(found);
            GuildMarket.ItemRule rule = guild.market.rule(item);
            long stock = library.count(item);
            long worth;
            long share;

            if (price > 0L) {
                worth = ServerBuyList.sellPriceAt(
                    item,
                    stock,
                    Trade.half(item)
                );
                share = Payout.percentOf(
                    worth,
                    guild.isPublic ? Trade.GUILDLESS_PERCENT : guild.market.share
                );
                order = null;
            } else {
                worth = order.price();
                share = worth - Tax.on(
                    worth,
                    TaxKind.PAY
                );
            }

            rows.add(new MarketPayload.Row(
                item,
                worth,
                share,
                BountyService.count(
                    player,
                    template
                ),
                Depot.count(
                    barrels,
                    template
                ),
                stock,
                rule.kept(),
                rule.limit(),
                order == null ? 0L : order.price(),
                order == null ? 0 : order.wanted(),
                special ? Math.multiplyExact(
                    price,
                    (long) Trade.SPECIAL_MARKUP
                ) : 0L,
                false
            ));
        }

        rows.sort(Comparator.comparing((MarketPayload.Row row) -> row.carried() == 0 && row.inDepot() == 0)
            .thenComparing(row -> Trade.name(row.item())));

        return rows;
    }
}
