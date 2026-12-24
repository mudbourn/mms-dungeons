package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmsdungeons.config.GuildsConfig;
import info.mudbourn.mmseconomy.MmsEconomy;
import info.mudbourn.mmseconomy.economy.Billing;
import info.mudbourn.mmseconomy.economy.Currency;
import info.mudbourn.mmseconomy.economy.PendingPayouts;
import info.mudbourn.mmseconomy.economy.Tax;
import info.mudbourn.mmseconomy.economy.TaxKind;
import info.mudbourn.mmseconomy.economy.Treasury;
import info.mudbourn.mmseconomy.economy.Wallet;
import info.mudbourn.mmseconomy.history.HistoryEntry;
import info.mudbourn.mmseconomy.history.History;
import info.mudbourn.mmseconomy.history.HistoryCategory;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

// Splits an escrowed reward between the guild and the party, with the guild taxes and the server tax.
final class Payout {

    // One member's cut: the even share, the guild taxes, the server tax and what reaches the wallet.
    record Share(
        UUID member,
        Guild ownGuild,
        long base,
        long toPosting,
        long toOwnGuild,
        long serverTax,
        long paid
    ) {
    }

    // The guild commission, the leftover Pice and every member's cut.
    record Plan(long commission, long remainder, List<Share> shares) {
    }

    private Payout() {
    }

    // Computes the split for a reward without moving any money.
    static Plan plan(GuildData data, Bounty bounty, Guild posting, List<UUID> members) {
        GuildsConfig config = GuildsConfig.get();
        long commission = bounty.kind == BountyKind.CONTRACT ? percentOf(bounty.reward, posting.commissionPercent) : 0L;
        long pool = bounty.reward - commission;
        long each = members.isEmpty() ? 0L : pool / members.size();
        long remainder = pool - each * members.size();
        List<Share> shares = new ArrayList<>();
        for (UUID member : members) {
            Guild own = data.guildOf(member);
            long toPosting = 0L;
            long toOwn = 0L;
            if (own == null) {
                toPosting = percentOf(each, config.noGuildPostingPercent);
            } else if (!own.id.equals(posting.id)) {
                toPosting = percentOf(each, config.otherGuildPostingPercent);
                toOwn = percentOf(each - toPosting, config.otherGuildOwnPercent);
            }
            long net = each - toPosting - toOwn;
            long serverTax = Tax.on(net, TaxKind.PAY);
            shares.add(new Share(member, own, each, toPosting, toOwn, serverTax, net - serverTax));
        }
        return new Plan(commission, remainder, shares);
    }

    static void settle(MinecraftServer server, GuildData data, Bounty bounty, Guild posting, List<UUID> members) {
        Plan plan = plan(data, bounty, posting, members);
        Map<Guild, Long> guildCuts = new LinkedHashMap<>();

        guildCuts.put(
            posting,
            plan.commission() + plan.remainder()
        );

        long day = Billing.today(server);
        String label = posting.name + ": " + bounty.title;
        for (Share share : plan.shares()) {
            guildCuts.merge(
                posting,
                share.toPosting(),
                Long::sum
            );

            if (share.ownGuild() != null) {
                guildCuts.merge(
                    share.ownGuild(),
                    share.toOwnGuild(),
                    Long::sum
                );
            }
            Treasury.get(server).credit(share.serverTax());
            long deducted = share.base() - share.paid();
            HistoryEntry entry = new HistoryEntry(
                day,
                HistoryCategory.PAYMENT,
                "",
                0,
                share.base(),
                deducted,
                share.paid(),
                label
            );
            String paid = Currency.format(share.paid());
            String message = bounty.title + " paid " + paid + " (share " + Currency.format(share.base()) + ").";
            credit(server, share.member(), share.paid(), entry, message);
        }

        guildCuts.forEach((guild, cut) -> GuildAccounts.move(
            server,
            guild,
            cut,
            "Cut of " + bounty.title
        ));
        data.setDirty();
    }

    // Pays a player up to the wallet cap and holds the excess, or everything when offline, for the next join.
    static void credit(MinecraftServer server, UUID owner, long pice, HistoryEntry entry, String message) {
        ServerPlayer online = server.getPlayerList().getPlayer(owner);
        if (online == null) {
            PendingPayouts.get(server).record(owner, pice, entry);
            return;
        }
        long paid = Math.min(pice, headroom(online));
        long held = pice - paid;
        Wallet.deposit(online, paid);
        if (held > 0) {
            PendingPayouts.get(server).record(owner, held, entry);
            online.sendSystemMessage(Component.literal(
                message + " " + Currency.format(held) + " is held until you rejoin with room in your wallet."));
            return;
        }
        History.log(online, entry);
        online.sendSystemMessage(Component.literal(message));
    }

    // How much more the player's wallet can hold before it reaches the cap.
    static long headroom(ServerPlayer player) {
        long max = MmsEconomy.config().maxBalance;
        return max > 0 ? Math.max(0L, max - Wallet.balance(player)) : Long.MAX_VALUE;
    }

    // A floored percentage of an amount.
    static long percentOf(long amount, int percent) {
        if (amount <= 0 || percent <= 0) {
            return 0L;
        }
        return amount / 100 * percent + amount % 100 * percent / 100;
    }
}
