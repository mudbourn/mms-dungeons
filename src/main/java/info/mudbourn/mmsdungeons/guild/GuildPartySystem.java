package info.mudbourn.mmsdungeons.guild;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import xaero.pac.common.server.parties.system.api.v2.IPlayerPartySystemAPI;

final class GuildPartySystem implements IPlayerPartySystemAPI<Guild> {

    static final String NAME = "mms_guilds";

    @Override
    public Guild getPartyByOwner(UUID id) {
        GuildData data = Guilds.data();

        if (data == null) {
            return null;
        }

        Guild guild = data.byId(id);

        return guild == null || guild.isPublic ? null : guild;
    }

    @Override
    public Guild getPartyByMember(UUID id) {
        GuildData data = Guilds.data();

        if (data == null) {
            return null;
        }

        for (Guild guild : data.guilds) {
            if (!guild.isPublic && (guild.id.equals(id) || guild.has(id))) {
                return guild;
            }
        }

        return null;
    }

    @Override
    public boolean isPlayerAllying(
        UUID player,
        UUID other
    ) {
        return false;
    }

    @Override
    public boolean isPermittedToPartyClaim(UUID player) {
        return ranks(
            player,
            GuildRank.BUILDER
        );
    }

    @Override
    public boolean canEditPartyConfig(UUID player) {
        return ranks(
            player,
            GuildRank.OFFICER
        );
    }

    @Override
    public boolean canCreatePartyConfigGroups(UUID player) {
        return ranks(
            player,
            GuildRank.OFFICER
        );
    }

    @Override
    public boolean canIncludeGroupsInPartyConfigGroups(UUID player) {
        return ranks(
            player,
            GuildRank.OFFICER
        );
    }

    @Override
    public boolean canIncludePlayersInPartyConfigGroups(UUID player) {
        return ranks(
            player,
            GuildRank.OFFICER
        );
    }

    @Override
    public UUID getOwner(Guild guild) {
        return guild.id;
    }

    @Override
    public Component getName(Guild guild) {
        return Component.literal(guild.name);
    }

    @Override
    public int getMemberCount(Guild guild) {
        return guild.members.size();
    }

    private boolean ranks(
        UUID player,
        GuildRank needed
    ) {
        Guild guild = getPartyByMember(player);
        GuildRank rank = guild == null ? null : guild.rank(player);

        return rank != null && rank.atLeast(needed);
    }
}
