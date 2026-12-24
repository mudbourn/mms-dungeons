package info.mudbourn.mmsdungeons.guild;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;

public final class GuildNames {

    private GuildNames() {
    }

    public static Component chat(
        ServerPlayer player,
        Component name
    ) {
        Guild guild = guildOf(player);

        return guild == null ? name : guild.identity.label(
            guild.name,
            name
        );
    }

    public static Component playerList(
        ServerPlayer player,
        Component name
    ) {
        Guild guild = guildOf(player);

        if (guild == null) {
            return name;
        }

        Component shown = name != null ? name : PlayerTeam.formatNameForTeam(
            player.getTeam(),
            player.getName()
        );

        return guild.identity.label(
            guild.name,
            shown
        );
    }

    static void refresh(
        MinecraftServer server,
        Collection<UUID> players
    ) {
        List<ServerPlayer> online = players.stream()
            .map(server.getPlayerList()::getPlayer)
            .filter(Objects::nonNull)
            .toList();

        if (!online.isEmpty()) {
            server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME),
                online
            ));
        }
    }

    private static Guild guildOf(ServerPlayer player) {
        GuildData data = Guilds.data();

        return data == null ? null : data.guildOf(player.getUUID());
    }
}
