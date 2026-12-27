package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmseconomy.economy.Billing;
import info.mudbourn.mmseconomy.economy.Currency;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

final class Paydays {

    private static final String DUES_REF = "guild_dues";

    private Paydays() {
    }

    static void onJoin(ServerPlayer player) {
        GuildData data = Guilds.data();
        Guild guild = data == null ? null : data.guildOf(player.getUUID());

        if (guild == null || guild.isPublic) {
            return;
        }

        markSeen(
            data,
            guild,
            player.getUUID()
        );

        if (guild.payroll.dues > 0L && !player.getUUID().equals(guild.master)) {
            long left = daysLeft(
                player.level().getServer(),
                guild
            );

            player.sendSystemMessage(Component.literal(
                guild.name + " dues are " + Currency.format(guild.payroll.dues) + ". In-game days until payday: " + left + "."
            ));
        }
    }

    static void onLeave(ServerPlayer player) {
        GuildData data = Guilds.data();
        Guild guild = data == null ? null : data.guildOf(player.getUUID());

        if (guild != null && !guild.isPublic) {
            markSeen(
                data,
                guild,
                player.getUUID()
            );
        }
    }

    static void dayChange(
        MinecraftServer server,
        GuildData data
    ) {
        long today = Billing.today(server);

        for (Guild guild : data.guilds) {
            if (guild.isPublic) {
                continue;
            }

            for (UUID member : guild.members) {
                if (server.getPlayerList().getPlayer(member) != null) {
                    markSeen(
                        data,
                        guild,
                        member
                    );
                }
            }

            GuildPayroll payroll = guild.payroll;

            if (payroll.next > today + payroll.days) {
                payroll.next = today + payroll.days;
                data.setDirty();
            } else if (payroll.next <= today) {
                List<UUID> due = due(guild);

                run(
                    server,
                    guild,
                    due
                );
                Milestones.payday(
                    server,
                    guild,
                    due
                );
                Quota.payday(
                    guild,
                    due
                );
                payroll.restart(today);
                payroll.newcomers.clear();
                data.setDirty();
            }
        }
    }

    static long daysLeft(
        MinecraftServer server,
        Guild guild
    ) {
        return Math.max(
            0L,
            guild.payroll.next - Billing.today(server)
        );
    }

    private static void markSeen(
        GuildData data,
        Guild guild,
        UUID member
    ) {
        if (guild.payroll.seen.add(member)) {
            data.setDirty();
        }
    }

    private static List<UUID> due(Guild guild) {
        GuildPayroll payroll = guild.payroll;

        return guild.members.stream()
            .filter(member -> !member.equals(guild.master)
                && payroll.seen.contains(member)
                && !payroll.newcomers.contains(member))
            .toList();
    }

    private static void run(
        MinecraftServer server,
        Guild guild,
        List<UUID> due
    ) {
        GuildPayroll payroll = guild.payroll;

        if (!payroll.active()) {
            return;
        }

        if (payroll.dues > 0L) {
            for (UUID member : due) {
                Billing.chargeOnce(
                    server,
                    member,
                    Guilds.nameOf(member),
                    guild.id,
                    guild.name,
                    DUES_REF,
                    payroll.dues,
                    "guild dues"
                );
            }
        }

        List<String> unpaid = new ArrayList<>();

        for (UUID member : due) {
            GuildRank rank = guild.rank(member);
            long amount = payroll.pay(rank);

            if (amount > 0L && !Billing.payFrom(
                server,
                guild.id,
                guild.name,
                member,
                Guilds.nameOf(member),
                amount,
                rank.getSerializedName() + " pay"
            )) {
                unpaid.add(Guilds.nameOf(member));
            }
        }

        String message = "Payday at " + guild.name + ".";

        if (!unpaid.isEmpty()) {
            message += " The treasury could not cover the pay of " + String.join(
                ", ",
                unpaid
            ) + ".";
        }

        GuildCommands.announce(
            server,
            guild,
            null,
            message
        );
    }
}
