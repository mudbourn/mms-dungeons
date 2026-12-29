package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public final class GuildsmanRanks {

    private static final int STEPS_ABOVE = 1;

    private GuildsmanRanks() {
    }

    public static RunResult.Tier of(
        MinecraftServer server,
        UUID player
    ) {
        return RunResult.Tier.ofRank(ExpeditionProgress.get(server).rank(player));
    }

    public static boolean reached(
        ServerPlayer player,
        RunResult.Tier tier
    ) {
        return of(
            player.level().getServer(),
            player.getUUID()
        ).rank() >= tier.rank();
    }

    static RunResult.Tier needed(String difficulty) {
        return RunResult.Tier.ofRank(Difficulties.tier(difficulty).rank() - STEPS_ABOVE);
    }

    static Component problem(
        ServerPlayer player,
        String difficulty
    ) {
        RunResult.Tier needed = needed(difficulty);

        return reached(
            player,
            needed
        )
            ? null
            : Expeditions.text(
                "problem.rank",
                player.getDisplayName(),
                needed.label(),
                Difficulties.name(difficulty)
            );
    }

    static Component progress(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        RunResult.Tier rank = of(
            server,
            player.getUUID()
        );

        return rank == RunResult.Tier.S
            ? rank.label()
            : Expeditions.text(
                "rank.progress",
                rank.label(),
                ExpeditionProgress.get(server).rankMarks(player.getUUID()),
                marksNeeded(),
                nextTier(
                    server,
                    player.getUUID()
                ).label()
            );
    }

    private static int marksNeeded() {
        return FeaturesConfig.get().rankMarks;
    }

    static void award(
        MinecraftServer server,
        ExpeditionData.Run run,
        RunResult result
    ) {
        ExpeditionProgress progress = ExpeditionProgress.get(server);
        int earned = switch (result.tier()) {
            case S -> 4;
            case A -> 3;
            case B -> 2;
            case C, D -> 1;
        };

        for (UUID id : run.tally.credited()) {
            int rank = progress.rank(id);

            if (Difficulties.tier(run.difficulty).rank() <= rank) {
                continue;
            }

            int marks = progress.rankMarks(id) + earned;

            if (marks < marksNeeded()) {
                progress.setRank(
                    id,
                    rank,
                    marks
                );
                tellMarks(
                    server,
                    id,
                    earned,
                    marks
                );
            } else {
                progress.setRank(
                    id,
                    rank + 1,
                    0
                );
                tellPromotion(
                    server,
                    id
                );
            }
        }
    }

    static void set(
        MinecraftServer server,
        UUID player,
        RunResult.Tier tier
    ) {
        ExpeditionProgress.get(server).setRank(
            player,
            tier.rank(),
            0
        );
    }

    private static void tellMarks(
        MinecraftServer server,
        UUID id,
        int earned,
        int marks
    ) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);

        if (player != null) {
            player.sendSystemMessage(Expeditions.text(
                "rank.marks",
                earned,
                nextTier(
                    server,
                    id
                ).label(),
                marks,
                marksNeeded()
            ));
        }
    }

    private static void tellPromotion(
        MinecraftServer server,
        UUID id
    ) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);

        if (player == null) {
            return;
        }

        server.getPlayerList().broadcastSystemMessage(
            Expeditions.text(
                "rank.promoted",
                player.getDisplayName(),
                of(
                    server,
                    id
                ).label()
            ),
            false
        );
        player.level().playSound(
            null,
            player.blockPosition(),
            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
            SoundSource.PLAYERS,
            1.0F,
            1.0F
        );
    }

    private static RunResult.Tier nextTier(
        MinecraftServer server,
        UUID id
    ) {
        return RunResult.Tier.ofRank(ExpeditionProgress.get(server).rank(id) + 1);
    }
}
