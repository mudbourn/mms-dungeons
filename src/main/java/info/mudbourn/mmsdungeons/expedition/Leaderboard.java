package info.mudbourn.mmsdungeons.expedition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.guild.Guild;
import info.mudbourn.mmsdungeons.guild.Guilds;
import info.mudbourn.mmsdungeons.net.LeaderboardPayload;
import info.mudbourn.mmsdungeons.net.LeaderboardRequestPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class Leaderboard extends SavedData {

    private static final Codec<Leaderboard> CODEC = Entry.CODEC.listOf()
        .fieldOf("entries")
        .xmap(
            Leaderboard::new,
            leaderboard -> leaderboard.entries
        )
        .codec();

    private static final SavedDataType<Leaderboard> TYPE = new SavedDataType<>(
        MmsDungeons.id("expedition_leaderboard"),
        Leaderboard::new,
        CODEC,
        DataFixTypes.LEVEL
    );

    private final List<Entry> entries = new ArrayList<>();

    private Leaderboard() {
    }

    private Leaderboard(List<Entry> entries) {
        this.entries.addAll(entries);
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(
            LeaderboardPayload.TYPE,
            LeaderboardPayload.CODEC
        );

        PayloadTypeRegistry.serverboundPlay().register(
            LeaderboardRequestPayload.TYPE,
            LeaderboardRequestPayload.CODEC
        );

        ServerPlayNetworking.registerGlobalReceiver(
            LeaderboardRequestPayload.TYPE,
            (payload, context) -> show(context.player())
        );
    }

    private static Leaderboard get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    static void record(
        MinecraftServer server,
        Guild guild,
        String dungeon,
        String difficulty,
        RunResult result
    ) {
        Leaderboard leaderboard = get(server);
        Entry leaderBefore = leaderboard.leader(
            dungeon,
            difficulty
        );

        if (!leaderboard.improve(new Entry(
            guild.id,
            dungeon,
            difficulty,
            result
        ))) {
            return;
        }

        boolean alreadyLed = leaderBefore != null && leaderBefore.guild().equals(guild.id);

        if (!alreadyLed && leaderboard.leader(
            dungeon,
            difficulty
        ).guild().equals(guild.id)) {
            server.getPlayerList().broadcastSystemMessage(
                Expeditions.text(
                    "leads",
                    guild.name,
                    Expeditions.dungeonName(dungeon),
                    Expeditions.difficultyName(difficulty),
                    result.tier().label(),
                    result.points()
                ),
                false
            );
        }
    }

    private boolean improve(Entry entry) {
        entries.removeIf(each -> Guilds.data().byId(each.guild()) == null);

        Entry before = entries.stream()
            .filter(each -> each.guild().equals(entry.guild()) && each.isFor(
                entry.dungeon(),
                entry.difficulty()
            ))
            .findFirst()
            .orElse(null);

        if (before != null && RunResult.BEST_FIRST.compare(
            before.result(),
            entry.result()
        ) <= 0) {
            return false;
        }

        entries.remove(before);
        entries.add(entry);
        setDirty();

        return true;
    }

    private Entry leader(
        String dungeon,
        String difficulty
    ) {
        return ranked(
            dungeon,
            difficulty
        ).stream()
            .findFirst()
            .orElse(null);
    }

    private List<Entry> ranked(
        String dungeon,
        String difficulty
    ) {
        return entries.stream()
            .filter(entry -> entry.isFor(
                dungeon,
                difficulty
            ) && Guilds.data().byId(entry.guild()) != null)
            .sorted(Comparator.comparing(
                Entry::result,
                RunResult.BEST_FIRST
            ))
            .toList();
    }

    public static void show(ServerPlayer player) {
        Leaderboard leaderboard = get(player.level().getServer());
        List<LeaderboardPayload.Board> boards = new ArrayList<>();

        for (ExpeditionDraw.Kind kind : ExpeditionDraw.kinds()) {
            boards.add(new LeaderboardPayload.Board(
                kind.dungeon(),
                kind.difficulty(),
                leaderboard.ranked(
                    kind.dungeon(),
                    kind.difficulty()
                )
                    .stream()
                    .map(entry -> entry.row(player))
                    .toList()
            ));
        }

        ServerPlayNetworking.send(
            player,
            new LeaderboardPayload(boards)
        );
    }

    private record Entry(
        UUID guild,
        String dungeon,
        String difficulty,
        RunResult result
    ) {

        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("guild").forGetter(Entry::guild),
            Codec.STRING.fieldOf("dungeon").forGetter(Entry::dungeon),
            Codec.STRING.fieldOf("difficulty").forGetter(Entry::difficulty),
            RunResult.CODEC.fieldOf("result").forGetter(Entry::result)
        ).apply(
            instance,
            Entry::new
        ));

        private boolean isFor(
            String otherDungeon,
            String otherDifficulty
        ) {
            return dungeon.equals(otherDungeon) && difficulty.equals(otherDifficulty);
        }

        private LeaderboardPayload.Row row(ServerPlayer viewer) {
            Guild holder = Guilds.data().byId(guild);

            return new LeaderboardPayload.Row(
                holder.name,
                holder.identity(),
                holder.has(viewer.getUUID()),
                result
            );
        }
    }
}
