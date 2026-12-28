package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.mixin.features.DungeonPlacementHandlerInvoker;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.MimicChests;
import info.mudbourn.mmsdungeons.relations.MobRelations;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.dungeonz.access.BossEntityAccess;
import net.dungeonz.block.entity.DungeonPortalEntity;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.dungeon.DungeonPlacementHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RunSpawns {

    private static final Logger LOG = LoggerFactory.getLogger(MmsDungeons.MOD_ID);
    private static final double HEALTH_TOLERANCE = 0.1;
    private static final double NARROW = 0.95;
    private static final int DEEPEST = 2;
    private static final List<Vec3> NUDGES = nudges();

    private RunSpawns() {
    }

    static void spawnMob(
        ServerLevel level,
        ExpeditionData.Run run,
        Dungeon dungeon,
        EntityType<?> filed,
        BlockPos pos
    ) {
        Mob mob = create(
            level,
            MobSets.pick(
                run,
                filed,
                level.getRandom()
            ),
            null,
            pos
        );

        if (mob == null) {
            return;
        }

        DungeonPlacementHandler.strengthenMob(
            mob,
            dungeon,
            run.difficulty,
            false
        );

        mob.refreshDimensions();

        if (settled(
            level,
            mob
        ) && level.addFreshEntity(mob)) {
            RunScoring.countMob(
                run,
                mob
            );
        }
    }

    static boolean spawnBoss(
        ServerLevel level,
        ExpeditionData.Run run,
        Dungeon dungeon,
        DungeonPortalEntity entity
    ) {
        EntityType<?> drawn = BuiltInRegistries.ENTITY_TYPE.getValue(run.boss);
        Mob boss = create(
            level,
            drawn,
            drawn == dungeon.getBossEntityType() ? dungeon.getBossNbtCompound() : new CompoundTag(),
            entity.getBossBlockPos()
        );

        if (boss == null) {
            return false;
        }

        ((BossEntityAccess) boss).setBoss(
            entity.getBlockPos(),
            level.dimension().identifier().toString()
        );

        DungeonPlacementHandler.strengthenMob(
            boss,
            dungeon,
            run.difficulty,
            true
        );

        boss.addTag(Bestiary.BOSS_TAG);

        return level.addFreshEntity(boss);
    }

    private static Mob create(
        ServerLevel level,
        EntityType<?> type,
        CompoundTag tag,
        BlockPos pos
    ) {
        Mob mob = DungeonPlacementHandlerInvoker.mmsDungeons$createMob(
            level,
            type,
            tag
        );

        if (mob == null) {
            return null;
        }

        mob.snapTo(
            pos,
            360.0F * level.getRandom().nextFloat(),
            0.0F
        );

        mob.finalizeSpawn(
            level,
            level.getCurrentDifficultyAt(pos),
            EntitySpawnReason.STRUCTURE,
            null
        );

        mob.setPersistenceRequired();

        return mob;
    }

    static void placeMimic(
        ServerLevel level,
        BlockPos pos,
        Dungeon dungeon,
        ExpeditionData.Run run
    ) {
        if (!isChest(level.getBlockState(pos)) || level.getRandom().nextDouble() >= mimicShare(run.difficulty)) {
            return;
        }

        Mob mimic = MimicChests.replace(
            level,
            pos
        );

        if (mimic != null) {
            DungeonPlacementHandler.strengthenMob(
                mimic,
                dungeon,
                run.difficulty,
                false
            );

            RunScoring.countMob(
                run,
                mimic
            );
        }
    }

    static boolean isChest(BlockState state) {
        return state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST);
    }

    static void barrelToChest(
        ServerLevel level,
        BlockPos pos
    ) {
        if (ChestBlock.isChestBlockedAt(
            level,
            pos
        ) || !(level.getBlockEntity(pos) instanceof BarrelBlockEntity barrel)) {
            return;
        }

        List<ItemStack> loot = new ArrayList<>();

        for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
            loot.add(barrel.removeItemNoUpdate(slot));
        }

        level.setBlockAndUpdate(
            pos,
            Blocks.CHEST.defaultBlockState().setValue(
                ChestBlock.FACING,
                openSide(
                    level,
                    pos
                )
            )
        );

        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            for (int slot = 0; slot < loot.size(); slot++) {
                chest.setItem(
                    slot,
                    loot.get(slot)
                );
            }
        }
    }

    private static Direction openSide(
        ServerLevel level,
        BlockPos pos
    ) {
        return Direction.Plane.HORIZONTAL.stream()
            .filter(side -> level.getBlockState(pos.relative(side)).isAir())
            .findFirst()
            .orElse(Direction.NORTH);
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

    public static boolean sameSide(
        Entity one,
        Entity other
    ) {
        return one != other
            && one instanceof Mob mob
            && other instanceof Mob
            && inDungeon(mob)
            && hostile(one)
            && hostile(other);
    }

    private static boolean hostile(Entity entity) {
        return entity.getType().getCategory() == MobCategory.MONSTER
            && !entity.entityTags().contains(MobRelations.SUMMONED_TAG)
            && !(entity instanceof OwnableEntity pet && pet.getOwnerReference() != null);
    }

    public static boolean inDungeon(Mob mob) {
        return mob.level() instanceof ServerLevel level && ExpeditionPlots.level(level.getServer()) == level;
    }

    private static boolean settled(
        ServerLevel level,
        Mob mob
    ) {
        if (fits(
            level,
            mob
        )) {
            return true;
        }

        if (mob.getBbWidth() <= NARROW) {
            return false;
        }

        setBase(
            mob,
            Attributes.SCALE,
            mob.getAttributeBaseValue(Attributes.SCALE) * NARROW / mob.getBbWidth()
        );

        mob.refreshDimensions();

        return fits(
            level,
            mob
        );
    }

    private static boolean fits(
        ServerLevel level,
        Mob mob
    ) {
        Vec3 marker = mob.position();

        for (Vec3 nudge : NUDGES) {
            mob.setPos(marker.add(nudge));

            if (level.noCollision(mob)) {
                return true;
            }
        }

        mob.setPos(marker);

        return false;
    }

    private static List<Vec3> nudges() {
        List<Vec3> nudges = new ArrayList<>();

        for (int down = 0; down <= DEEPEST; down++) {
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    nudges.add(new Vec3(
                        x * 0.25,
                        -down,
                        z * 0.25
                    ));
                }
            }
        }

        nudges.sort(Comparator.comparingDouble(Vec3::lengthSqr));

        return List.copyOf(nudges);
    }

    public static void fitBody(Mob mob) {
        MobSets.Body body = runFor(mob) == null ? null : MobSets.body(mob.getType());

        if (body == null) {
            return;
        }

        setBase(
            mob,
            Attributes.MAX_HEALTH,
            body.health()
        );

        setBase(
            mob,
            Attributes.ATTACK_DAMAGE,
            body.damage()
        );

        setBase(
            mob,
            Attributes.ARMOR,
            body.armor()
        );

        setBase(
            mob,
            Attributes.SCALE,
            body.scale()
        );
    }

    private static void setBase(
        Mob mob,
        Holder<Attribute> attribute,
        double value
    ) {
        AttributeInstance instance = mob.getAttribute(attribute);

        if (instance != null) {
            instance.setBaseValue(value);
        }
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
        return Expeditions.data() != null && inDungeon(mob) ? Expeditions.data().runAt(ExpeditionPlots.indexCovering(mob.blockPosition())) : null;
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
