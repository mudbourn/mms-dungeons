package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.downed.Downed;
import info.mudbourn.mmsdungeons.guild.Guild;
import info.mudbourn.mmsdungeons.guild.Guilds;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.dungeonz.block.entity.DungeonPortalEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

final class RunScoring {

    private static final int TICK_INTERVAL = 5;

    private RunScoring() {
    }

    static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> kill(entity));

        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy()) {
                kill(entity);
            }
        });

        ServerLivingEntityEvents.MOB_CONVERSION.register((before, after, params) -> {
            ExpeditionData.Run run = runAt(before);

            if (run != null && run.tally.convert(
                before.getUUID(),
                after.getUUID()
            )) {
                Expeditions.data().setDirty();
            }
        });

        LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
            Entity dropper = context.getOptional(LootContextParams.THIS_ENTITY);
            ExpeditionData.Run run = dropper instanceof Mob ? runAt(dropper) : null;

            if (run != null) {
                run.tally.offer(Haul.value(Haul.count(drops)));

                Expeditions.data().setDirty();
            }
        });

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player instanceof ServerPlayer member && !Expeditions.isGhost(member)) {
                ExpeditionData.Run run = runAt(member);

                if (run != null) {
                    loot(
                        run,
                        member.level(),
                        hit.getBlockPos()
                    );
                }
            }

            return InteractionResult.PASS;
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ExpeditionData.Run run = Expeditions.data() == null ? null : Expeditions.data().runOf(handler.player.getUUID());

            if (run != null && run.ready && run.inside.contains(handler.player.getUUID())) {
                carry(
                    run,
                    handler.player
                );
            }
        });
    }

    static ExpeditionData.Run runAt(Entity entity) {
        if (Expeditions.data() == null
            || !(entity.level() instanceof ServerLevel level)
            || level != ExpeditionPlots.level(level.getServer())) {
            return null;
        }

        ExpeditionData.Run run = Expeditions.data().runAt(ExpeditionPlots.indexCovering(entity.blockPosition()));

        return run != null && run.ready ? run : null;
    }

    // Dungeon //

        static void countRooms(
            ExpeditionData.Run run,
            Collection<BoundingBox> boxes
        ) {
            run.tally.addRooms(boxes);

            Expeditions.data().setDirty();
        }

        static void countMob(
            ExpeditionData.Run run,
            Mob mob
        ) {
            run.tally.addMob(mob.getUUID());

            Expeditions.data().setDirty();
        }

        static void countLoot(
            ExpeditionData.Run run,
            ServerLevel level,
            BlockPos pos
        ) {
            run.tally.offer(Haul.inside(
                level,
                pos
            ));

            Expeditions.data().setDirty();
        }

        static void countChest(
            ExpeditionData.Run run,
            ServerLevel level,
            BlockPos pos
        ) {
            if (level.getBlockEntity(pos) instanceof Container) {
                run.tally.addChest(pos);

                Expeditions.data().setDirty();
            }
        }

    // END //

    // Progress //

        private static void kill(Entity entity) {
            ExpeditionData.Run run = entity instanceof Mob ? runAt(entity) : null;

            if (run != null && run.tally.kill(entity.getUUID())) {
                Expeditions.data().setDirty();
            }
        }

        static void tick(
            MinecraftServer server,
            ServerLevel level
        ) {
            if (server.getTickCount() % TICK_INTERVAL != 0) {
                return;
            }

            for (ExpeditionData.Run run : Expeditions.data().runs()) {
                if (run.ready) {
                    watchMembers(
                        server,
                        level,
                        run
                    );

                    watchChests(
                        level,
                        run
                    );
                }
            }
        }

        private static void watchMembers(
            MinecraftServer server,
            ServerLevel level,
            ExpeditionData.Run run
        ) {
            for (UUID id : run.inside) {
                ServerPlayer player = server.getPlayerList().getPlayer(id);

                if (player == null
                    || player.level() != level
                    || !player.isAlive()
                    || player.isSpectator()
                    || run.haunting.isGhost(id)) {
                    continue;
                }

                boolean explored = run.tally.visit(player.blockPosition());
                boolean fell = run.tally.setDown(
                    id,
                    Downed.isDowned(player)
                );

                if (explored || fell) {
                    Expeditions.data().setDirty();
                }
            }
        }

        private static void watchChests(
            ServerLevel level,
            ExpeditionData.Run run
        ) {
            for (BlockPos pos : run.tally.chestsLeft()) {
                boolean gone = level.isLoaded(pos) && !(level.getBlockEntity(pos) instanceof Container);

                if (gone && run.tally.loot(pos)) {
                    Expeditions.data().setDirty();
                }
            }
        }

        private static void loot(
            ExpeditionData.Run run,
            ServerLevel level,
            BlockPos pos
        ) {
            if (!run.tally.loot(pos)) {
                return;
            }

            BlockState state = level.getBlockState(pos);

            if (state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                run.tally.loot(ChestBlock.getConnectedBlockPos(
                    pos,
                    state
                ));
            }

            Expeditions.data().setDirty();
        }

    // END //

    // Members //

        static void arrive(
            ExpeditionData.Run run,
            ServerPlayer player
        ) {
            run.tally.arrive(
                player.getUUID(),
                player.getGameProfile().name(),
                Haul.count(player.getInventory())
            );

            Expeditions.data().setDirty();
        }

        static void carry(
            ExpeditionData.Run run,
            ServerPlayer player
        ) {
            run.tally.carry(
                player.getUUID(),
                Haul.count(player.getInventory())
            );

            Expeditions.data().setDirty();
        }

    // END //

    // Result //

        static void bossDefeated(
            ExpeditionData.Run run,
            ServerLevel level,
            DungeonPortalEntity entity,
            Guild guild,
            Set<UUID> members
        ) {
            BlockPos chest = entity.getBossLootBlockPos();

            countLoot(
                run,
                level,
                chest
            );

            countChest(
                run,
                level,
                chest
            );

            run.tally.ranked = guild != null && !guild.isPublic && members.stream().anyMatch(guild::has);
            run.tally.credit(members);
        }

        static void settle(
            MinecraftServer server,
            ExpeditionData.Run run
        ) {
            for (UUID id : run.inside) {
                ServerPlayer player = server.getPlayerList().getPlayer(id);

                if (player != null) {
                    carry(
                        run,
                        player
                    );
                }
            }

            RunResult result = run.tally.result(
                run.lastOnline,
                run.rooms.size(),
                run.entered.size(),
                run.died.size()
            );

            report(
                server,
                run,
                result
            );

            GuildsmanRanks.award(
                server,
                run,
                result
            );

            Guild guild = Guilds.data().byId(run.guild);

            if (run.tally.ranked && guild != null) {
                Leaderboard.record(
                    server,
                    guild,
                    run.dungeon,
                    run.difficulty,
                    result
                );
            }
        }

        private static void report(
            MinecraftServer server,
            ExpeditionData.Run run,
            RunResult result
        ) {
            List<Component> lines = new ArrayList<>();

            lines.add(Expeditions.text(
                "score",
                Expeditions.dungeonName(run.dungeon),
                Expeditions.difficultyName(run.difficulty),
                result.tier().label(),
                result.points()
            ));

            lines.addAll(result.details());

            for (UUID id : run.entered) {
                ServerPlayer player = server.getPlayerList().getPlayer(id);

                if (player != null) {
                    lines.forEach(player::sendSystemMessage);
                }
            }
        }

    // END //
}
