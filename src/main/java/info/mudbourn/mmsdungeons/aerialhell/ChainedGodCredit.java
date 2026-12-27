package info.mudbourn.mmsdungeons.aerialhell;

import fr.factionbedrock.aerialhell.Entity.Bosses.ChainedGodEntity;
import info.mudbourn.mmsdungeons.expedition.ExpeditionProgress;
import info.mudbourn.mmsdungeons.guild.Guilds;
import info.mudbourn.mmsdungeons.guild.Milestones;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;

public final class ChainedGodCredit {

    private static final String HIT_TAG = "mms_dungeons.hit.";
    private static final double PARTY_REACH = 64.0;

    private ChainedGodCredit() {
    }

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ChainedGodEntity && entity.level() instanceof ServerLevel level) {
                hit(
                    entity,
                    source
                );

                credit(
                    level,
                    entity
                );
            }
        });
    }

    public static void hit(
        LivingEntity boss,
        DamageSource source
    ) {
        if (!(boss instanceof ChainedGodEntity)) {
            return;
        }

        ServerPlayer player = playerBehind(source.getEntity());

        if (player == null) {
            player = playerBehind(source.getDirectEntity());
        }

        if (player != null) {
            boss.addTag(HIT_TAG + player.getUUID());
        }
    }

    private static ServerPlayer playerBehind(Entity attacker) {
        if (attacker instanceof ServerPlayer player) {
            return player;
        }

        if (attacker instanceof OwnableEntity pet) {
            return playerBehind(pet.getOwner());
        }

        if (attacker instanceof TraceableEntity traced) {
            return playerBehind(traced.getOwner());
        }

        return null;
    }

    private static void credit(
        ServerLevel level,
        LivingEntity boss
    ) {
        Set<UUID> credited = new LinkedHashSet<>();

        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.level() != level || !boss.entityTags().contains(HIT_TAG + player.getUUID())) {
                continue;
            }

            credited.add(player.getUUID());

            for (UUID member : Guilds.partyMembers(player.getUUID())) {
                ServerPlayer near = level.getServer().getPlayerList().getPlayer(member);

                if (near != null && near.level() == level && near.distanceToSqr(boss) <= PARTY_REACH * PARTY_REACH) {
                    credited.add(member);
                }
            }
        }

        ExpeditionProgress progress = ExpeditionProgress.get(level.getServer());

        credited.forEach(progress::beatChainedGod);

        Milestones.chainedGodBeaten(
            level.getServer(),
            credited
        );
    }
}
