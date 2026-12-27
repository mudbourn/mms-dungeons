package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmseconomy.economy.Currency;
import info.mudbourn.mmseconomy.economy.Wallet;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

final class Quota {

    private Quota() {
    }

    static long shortfall(
        Guild guild,
        UUID member
    ) {
        if (guild.isPublic || member.equals(guild.master)) {
            return 0L;
        }

        return guild.market.state(member).shortfall();
    }

    static long penalty(
        Guild guild,
        UUID member
    ) {
        long owed = shortfall(
            guild,
            member
        );

        return owed == 0L ? 0L : Math.max(
            1L,
            Payout.percentOf(
                owed,
                guild.market.penaltyPercent
            )
        );
    }

    static void handedIn(
        Guild guild,
        UUID member,
        long worth
    ) {
        if (guild.isPublic) {
            return;
        }

        GuildMarket.QuotaState state = guild.market.state(member);
        long handed = state.handed() > Long.MAX_VALUE - worth ? Long.MAX_VALUE : state.handed() + worth;

        guild.market.members.put(
            member,
            new GuildMarket.QuotaState(
                handed,
                Math.max(
                    0L,
                    state.shortfall() - worth
                )
            )
        );
    }

    static void payday(
        Guild guild,
        Collection<UUID> due
    ) {
        for (UUID member : guild.members) {
            GuildMarket.QuotaState state = guild.market.state(member);
            long shortfall = due.contains(member)
                ? Math.max(
                    0L,
                    guild.market.quota - state.handed()
                )
                : state.shortfall();

            guild.market.members.put(
                member,
                new GuildMarket.QuotaState(
                    0L,
                    shortfall
                )
            );
        }
    }

    static Component refusal(
        ServerPlayer member,
        Guild guild,
        ServerPlayer viewer
    ) {
        long owed = shortfall(
            guild,
            member.getUUID()
        );

        if (owed == 0L) {
            return null;
        }

        String penalty = Currency.format(penalty(
            guild,
            member.getUUID()
        ));

        if (viewer != member) {
            return Component.literal(
                "They missed the quota of " + guild.name + " and owe " + Currency.format(owed)
                    + " worth of materials, or a penalty of " + penalty + "."
            );
        }

        MutableComponent text = Component.literal(
            "You missed the quota of " + guild.name + ". Hand in " + Currency.format(owed)
                + " worth of materials, or pay a penalty of " + penalty + ". "
        );

        return text.append(Component.literal("[Pay " + penalty + "]")
            .withStyle(style -> style
                .withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand("/guild quota pay " + penalty.substring(1)))));
    }

    static String pay(
        ServerPlayer player,
        Guild guild,
        long amount
    ) {
        long penalty = penalty(
            guild,
            player.getUUID()
        );

        if (penalty == 0L) {
            return "You owe no quota penalty.";
        }

        if (amount != penalty) {
            return "The penalty is now " + Currency.format(penalty) + ". Run /guild quota pay "
                + Currency.format(penalty).substring(1) + " to pay it.";
        }

        if (!Wallet.canAfford(
            player,
            penalty
        )) {
            return "You need " + Currency.format(penalty) + " in your wallet.";
        }

        GuildAccounts.open(
            player.level().getServer(),
            guild
        );

        GuildCommands.pay(
            player,
            guild,
            penalty,
            "Quota penalty"
        );

        guild.market.members.put(
            player.getUUID(),
            new GuildMarket.QuotaState(
                guild.market.state(player.getUUID()).handed(),
                0L
            )
        );

        Guilds.data().setDirty();

        return null;
    }
}
