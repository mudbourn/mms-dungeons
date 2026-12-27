package info.mudbourn.mmsdungeons.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.config.GuildsConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class GuildData extends SavedData {

    public static final Codec<GuildData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Guild.CODEC.listOf().fieldOf("guilds").forGetter(data -> data.guilds),
        Bounty.CODEC.listOf().fieldOf("bounties").forGetter(data -> data.bounties),
        Shipment.CODEC.listOf().fieldOf("shipments").forGetter(data -> data.shipments),
        Codec.LONG.fieldOf("lastDay").forGetter(data -> data.lastDay),
        Codec.LONG.fieldOf("stockDay").forGetter(data -> data.stockDay)
    ).apply(instance, GuildData::new));

    public static final SavedDataType<GuildData> TYPE = new SavedDataType<>(
        MmsDungeons.id("guilds"),
        GuildData::new,
        CODEC,
        DataFixTypes.LEVEL);

    public final List<Guild> guilds = new ArrayList<>();
    public final List<Bounty> bounties = new ArrayList<>();
    public final List<Shipment> shipments = new ArrayList<>();
    public long lastDay = -1L;
    long stockDay = -1L;

    public GuildData() {
    }

    private GuildData(List<Guild> guilds, List<Bounty> bounties, List<Shipment> shipments, long lastDay, long stockDay) {
        this.guilds.addAll(guilds);
        this.bounties.addAll(bounties);
        this.shipments.addAll(shipments);
        this.lastDay = lastDay;
        this.stockDay = stockDay;
    }

    public Guild byId(UUID id) {
        for (Guild guild : guilds) {
            if (guild.id.equals(id)) {
                return guild;
            }
        }
        return null;
    }

    public Guild byName(String name) {
        String key = Guild.lookupKey(name);
        for (Guild guild : guilds) {
            if (Guild.lookupKey(guild.name).equals(key)) {
                return guild;
            }
        }
        return null;
    }

    boolean tagTaken(
        String tag,
        Guild asker
    ) {
        return guilds.stream().anyMatch(guild -> guild != asker && guild.identity.tag().equalsIgnoreCase(tag));
    }

    void add(Guild guild) {
        String wanted = guild.identity.tag();
        String stem = wanted.substring(
            0,
            Math.min(
                wanted.length(),
                GuildIdentity.MAX_TAG_LENGTH - 2
            )
        );
        String tag = wanted;

        for (int number = 2; GuildsConfig.get().reserved(tag) || tagTaken(
            tag,
            guild
        ); number++) {
            tag = stem + number;
        }

        guild.identity = guild.identity.withTag(tag);
        guilds.add(guild);
        setDirty();
    }

    public Guild guildOf(UUID player) {
        for (Guild guild : guilds) {
            if (guild.has(player)) {
                return guild;
            }
        }
        return null;
    }

    public Bounty bounty(UUID id) {
        for (Bounty bounty : bounties) {
            if (bounty.id.equals(id)) {
                return bounty;
            }
        }
        return null;
    }

    public List<Bounty> bountiesOf(UUID guild) {
        return bounties.stream().filter(bounty -> bounty.guild.equals(guild)).toList();
    }
}
