package info.mudbourn.mmsdungeons.mobs.factions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.mobs.factions.entity.FactionMember;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

// A human crew fought as a single-round raid: it ends once its leader and every member are dead for good, with a server-wide message when players killed any of them.
public final class FactionWarbands extends SavedData {

    private static final int INTERVAL = 10;
    private static final double RANGE_SQUARED = 64.0 * 64.0;
    private static final String MAIT = "mob-ai-tweaks";
    private static final String MAIT_DEFEATED = "mob-ai-tweaks.boss_defeated";

    private record Band(String faction, Set<UUID> members, int total, boolean bloodied) {

        private static final Codec<Band> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("faction").forGetter(Band::faction),
            UUIDUtil.CODEC.listOf().xmap(list -> (Set<UUID>) new HashSet<>(list), List::copyOf).fieldOf("members").forGetter(Band::members),
            Codec.INT.fieldOf("total").forGetter(Band::total),
            Codec.BOOL.optionalFieldOf("bloodied", false).forGetter(Band::bloodied)
        ).apply(instance, (faction, members, total, bloodied) -> new Band(faction, new HashSet<>(members), total, bloodied)));
    }

    private static final Codec<FactionWarbands> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Band.CODEC)
        .xmap(FactionWarbands::new, data -> data.bands);

    private static final SavedDataType<FactionWarbands> TYPE = new SavedDataType<>(
        MmsDungeons.id("faction_warbands"),
        FactionWarbands::new,
        CODEC,
        DataFixTypes.LEVEL
    );

    // Loaded members of each warband, for its bar.
    private static final Map<UUID, Set<FactionMember>> LOADED = new HashMap<>();
    private static final Map<UUID, ServerBossEvent> BARS = new HashMap<>();
    private static final Map<UUID, Set<UUID>> FOUGHT = new HashMap<>();

    private final Map<UUID, Band> bands;

    public FactionWarbands() {
        this(new HashMap<>());
    }

    private FactionWarbands(Map<UUID, Band> bands) {
        this.bands = new HashMap<>(bands);
    }

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof FactionMember member && member.inWarband()) {
                LOADED.computeIfAbsent(member.crew(), crew -> new HashSet<>()).add(member);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register(FactionWarbands::onUnload);
        ServerTickEvents.END_SERVER_TICK.register(FactionWarbands::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LOADED.clear();
            BARS.clear();
            FOUGHT.clear();
        });
    }

    private static FactionWarbands get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    // Enlists a freshly spawned member in its crew's warband.
    public static void enlist(FactionMember member) {
        if (!(member.level() instanceof ServerLevel level)) {
            return;
        }
        FactionWarbands data = get(level.getServer());
        Band band = data.bands.computeIfAbsent(member.crew(), crew -> new Band(member.faction().id(), new HashSet<>(), 0, false));
        if (band.members().add(member.getUUID())) {
            data.bands.put(member.crew(), new Band(band.faction(), band.members(), band.total() + 1, band.bloodied()));
            data.setDirty();
        }
    }

    // A member died for good, by a player's hand or not; the last of the warband to fall ends it.
    public static void fallen(FactionMember member, boolean byPlayer) {
        if (member.level() instanceof ServerLevel level) {
            leave(level.getServer(), member.crew(), member.getUUID(), byPlayer);
        }
    }

    private static void onUnload(Entity entity, ServerLevel level) {
        if (!(entity instanceof FactionMember member) || !member.inWarband()) {
            return;
        }
        Set<FactionMember> loaded = LOADED.get(member.crew());
        if (loaded != null) {
            loaded.remove(member);
        }
        Entity.RemovalReason reason = entity.getRemovalReason();
        if (reason == Entity.RemovalReason.DISCARDED) {
            leave(level.getServer(), member.crew(), member.getUUID(), false);
        }
    }

    private static void leave(MinecraftServer server, UUID crew, UUID member, boolean byPlayer) {
        FactionWarbands data = get(server);
        Band band = data.bands.get(crew);
        if (band == null || !band.members().remove(member)) {
            return;
        }
        Band now = new Band(band.faction(), band.members(), band.total(), band.bloodied() || byPlayer);
        data.bands.put(crew, now);
        data.setDirty();
        if (!now.members().isEmpty()) {
            return;
        }
        data.bands.remove(crew);
        LOADED.remove(crew);
        FOUGHT.remove(crew);
        ServerBossEvent bar = BARS.remove(crew);
        if (bar != null) {
            bar.removeAllPlayers();
        }
        if (now.bloodied()) {
            announce(server, now.faction());
        }
    }

    // Sends mob AI tweaks' own boss defeat message, honouring its setting, or the same words without it.
    private static void announce(MinecraftServer server, String faction) {
        if (FabricLoader.getInstance().isModLoaded(MAIT) && !maitAnnounces()) {
            return;
        }
        Component name = Component.translatable("mms_dungeons.warband." + faction);
        Component message = Component.translatableWithFallback(MAIT_DEFEATED, "%s has been defeated!", name)
            .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
        server.getPlayerList().broadcastSystemMessage(message, false);
    }

    private static boolean maitAnnounces() {
        try {
            Method value = Class.forName("com.notunanancyowen.mait.MobAITweaks").getMethod("getModConfigValue", String.class);
            return (boolean) value.invoke(null, "bosses_announce_spawn_and_death");
        } catch (ReflectiveOperationException | ClassCastException e) {
            return true;
        }
    }

    // Shows each warband's remaining strength to the players it has turned on, and keeps a warband that has fought from despawning.
    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % INTERVAL != 0 || LOADED.isEmpty()) {
            return;
        }
        FactionWarbands data = get(server);
        for (Map.Entry<UUID, Set<FactionMember>> entry : LOADED.entrySet()) {
            UUID crew = entry.getKey();
            Band band = data.bands.get(crew);
            List<FactionMember> alive = entry.getValue().stream().filter(member -> member.isAlive() && !member.isRemoved()).toList();
            Set<UUID> fought = FOUGHT.computeIfAbsent(crew, key -> new HashSet<>());
            for (FactionMember member : alive) {
                if (member.getTarget() instanceof ServerPlayer player) {
                    fought.add(player.getUUID());
                }
            }
            if (alive.stream().noneMatch(member -> member.getTarget() != null)) {
                fought.clear();
            }
            ServerBossEvent bar = BARS.get(crew);
            if (band == null || fought.isEmpty()) {
                if (bar != null) {
                    bar.removeAllPlayers();
                }
                continue;
            }
            if (bar == null) {
                bar = new ServerBossEvent(UUID.randomUUID(), Component.translatable("mms_dungeons.warband." + band.faction()), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
                BARS.put(crew, bar);
            }
            for (FactionMember member : alive) {
                if (!member.isPersistenceRequired()) {
                    member.setPersistenceRequired();
                }
            }
            bar.setProgress(Math.clamp(band.members().size() / (float) Math.max(1, band.total()), 0.0f, 1.0f));
            sync(bar, alive, fought);
        }
    }

    private static void sync(ServerBossEvent bar, List<FactionMember> alive, Set<UUID> fought) {
        for (ServerPlayer player : new ArrayList<>(bar.getPlayers())) {
            if (!near(player, alive, fought)) {
                bar.removePlayer(player);
            }
        }
        if (alive.isEmpty()) {
            return;
        }
        for (ServerPlayer player : ((ServerLevel) alive.getFirst().level()).players()) {
            if (near(player, alive, fought)) {
                bar.addPlayer(player);
            }
        }
    }

    private static boolean near(ServerPlayer player, List<FactionMember> alive, Set<UUID> fought) {
        if (!fought.contains(player.getUUID()) || !player.isAlive()) {
            return false;
        }
        for (FactionMember member : alive) {
            if (member.level() == player.level() && member.distanceToSqr(player) <= RANGE_SQUARED) {
                return true;
            }
        }
        return false;
    }

    // The leader's title, such as Bandit Chief.
    public static Component leaderTitle(Faction faction) {
        return Component.translatable("mms_dungeons.warband_leader." + faction.id());
    }
}
