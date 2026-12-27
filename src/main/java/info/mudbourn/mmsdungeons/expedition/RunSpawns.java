package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.MimicChests;
import java.util.List;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.dungeon.DungeonPlacementHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RunSpawns {

    private static final Logger LOG = LoggerFactory.getLogger(MmsDungeons.MOD_ID);
    private static final double HEALTH_TOLERANCE = 0.1;

    private static ExpeditionData.Run building;
    private static boolean bossAdded;

    private RunSpawns() {
    }

    static boolean during(
        ExpeditionData.Run run,
        Runnable spawning
    ) {
        building = run;
        bossAdded = false;

        try {
            spawning.run();
        } finally {
            building = null;
        }

        return bossAdded;
    }

    static void placeMimics(
        ServerLevel level,
        List<BlockPos> chests,
        Dungeon dungeon,
        String difficulty
    ) {
        double share = mimicShare(difficulty);

        for (BlockPos pos : chests) {
            BlockState state = level.getBlockState(pos);
            boolean chest = state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST);

            if (!chest || level.getRandom().nextDouble() >= share) {
                continue;
            }

            Mob mimic = MimicChests.replace(
                level,
                pos
            );

            if (mimic != null) {
                DungeonPlacementHandler.strengthenMob(
                    mimic,
                    dungeon,
                    difficulty,
                    false
                );
            }
        }
    }

    private static double mimicShare(String difficulty) {
        FeaturesConfig config = FeaturesConfig.get();

        return switch (difficulty) {
            case Difficulties.EASY -> config.mimicShareEasy;
            case Difficulties.HARD -> config.mimicShareHard;
            case Difficulties.EXTREME -> config.mimicShareExtreme;
            default -> config.mimicShareNormal;
        };
    }

    public static void bossAdded() {
        bossAdded = true;
    }

    public static EntityType<?> bossType(EntityType<?> filed) {
        return building == null ? filed : BuiltInRegistries.ENTITY_TYPE.getValue(building.boss);
    }

    public static boolean strengthenBoss(
        Mob mob,
        String difficulty
    ) {
        ExpeditionData.Run run = runFor(mob);
        ExpeditionDraw.Stats stats = run == null ? null : ExpeditionDraw.stats(
            run.dungeon,
            difficulty,
            run.boss
        );

        if (stats == null) {
            return false;
        }

        scale(
            mob,
            Attributes.MAX_HEALTH,
            stats.health()
        );

        scale(
            mob,
            Attributes.ATTACK_DAMAGE,
            stats.damage()
        );

        scale(
            mob,
            Attributes.ARMOR,
            stats.protection()
        );

        scale(
            mob,
            Attributes.MOVEMENT_SPEED,
            stats.speed()
        );

        mob.setHealth(mob.getMaxHealth());

        return true;
    }

    public static void scaleForGroup(Mob mob) {
        ExpeditionData.Run run = runFor(mob);

        if (run == null || run.entered.size() < 2) {
            return;
        }

        scale(
            mob,
            Attributes.MAX_HEALTH,
            1.0 + FeaturesConfig.get().healthPerExtraPlayer * (run.entered.size() - 1)
        );

        mob.setHealth(mob.getMaxHealth());
    }

    private static ExpeditionData.Run runFor(Mob mob) {
        if (building != null) {
            return building;
        }

        boolean inDungeon = Expeditions.data() != null
            && mob.level() instanceof ServerLevel level
            && ExpeditionPlots.level(level.getServer()) == level;

        return inDungeon ? Expeditions.data().runAt(ExpeditionPlots.indexCovering(mob.blockPosition())) : null;
    }

    private static void scale(
        Mob mob,
        Holder<Attribute> attribute,
        double factor
    ) {
        AttributeInstance instance = mob.getAttribute(attribute);

        if (instance == null) {
            return;
        }

        double asked = Math.round(mob.getAttributeValue(attribute) * factor * 100.0) / 100.0;

        instance.setBaseValue(asked);

        if (attribute == Attributes.MAX_HEALTH && mob.getMaxHealth() < asked - HEALTH_TOLERANCE) {
            LOG.warn(
                "Max health of {} is {}, below the {} asked",
                BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()),
                mob.getMaxHealth(),
                asked
            );
        }
    }
}
