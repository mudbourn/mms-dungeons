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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RunSpawns {

    private static final Logger LOG = LoggerFactory.getLogger(MmsDungeons.MOD_ID);
    private static final String RANDOM_SIZE_SKIP = "random_mob_sizes.checked";
    private static final double HEALTH_TOLERANCE = 0.1;
    private static final double FULL_BUFF_HEALTH = 30.0;
    private static final int DEEPEST = 2;
    private static final List<Vec3> NUDGES = nudges();

    private RunSpawns() {
    }

    static void spawnMob(
        ServerLevel level,
        ExpeditionData.Run run,
        Dungeon dungeon,
        RunPacks.Spawn spawn
    ) {
        for (EntityType<?> type : spawn.types()) {
            Mob mob = create(
                level,
                type,
                null,
                spawn.pos()
            );

            if (mob == null) {
                continue;
            }

            mob.refreshDimensions();

            if (!settled(
                level,
                mob,
                spawn.spare()
            )) {
                continue;
            }

            DungeonPlacementHandler.strengthenMob(
                mob,
                dungeon,
                run.difficulty,
                false
            );

            if (level.addFreshEntity(mob)) {
                RunScoring.countMob(
                    run,
                    mob
                );
            }

            return;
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

        Entity mount = mob.getVehicle();

        if (mount != null) {
            mob.stopRiding();
            mount.discard();
            mob.snapTo(Vec3.atBottomCenterOf(pos));
        }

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
            case Difficulties.NORMAL -> config.mimicShareC;
            case Difficulties.HARD -> config.mimicShareB;
            case Difficulties.EXTREME -> config.mimicShareA;
            case Difficulties.INSANE -> config.mimicShareS;
            default -> config.mimicShareD;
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

    public static boolean inDungeon(Entity entity) {
        return isDungeon(entity.level());
    }

    public static boolean isDungeon(Level level) {
        return level instanceof ServerLevel world && ExpeditionPlots.level(world.getServer()) == world;
    }

    private static boolean settled(
        ServerLevel level,
        Mob mob,
        List<BlockPos> spare
    ) {
        if (fits(
            level,
            mob
        )) {
            return true;
        }

        Vec3 marker = mob.position();

        spare.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(marker)));

        for (BlockPos pos : spare) {
            mob.setPos(Vec3.atBottomCenterOf(pos));

            if (fits(
                level,
                mob
            )) {
                spare.remove(pos);

                return true;
            }
        }

        mob.setPos(marker);

        return false;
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

    public static void strengthen(
        Mob mob,
        Dungeon dungeon,
        String difficulty,
        Runnable multiply
    ) {
        ExpeditionData.Run run = runFor(mob);

        if (run == null) {
            multiply.run();

            return;
        }

        double health = mob.getAttributeValue(Attributes.MAX_HEALTH);
        double damage = own(
            mob,
            Attributes.ATTACK_DAMAGE
        );
        double armor = own(
            mob,
            Attributes.ARMOR
        );
        double share = Math.min(
            1.0,
            FULL_BUFF_HEALTH / health
        );
        double damageShare = share * groupDamageShare(run);

        multiply.run();

        taper(
            mob,
            Attributes.MAX_HEALTH,
            health,
            share * smallGroupShare(
                run,
                FeaturesConfig.get().soloHealthShare
            )
        );

        taper(
            mob,
            Attributes.ARMOR,
            armor,
            MobSets.keepsArmor(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType())) ? 0.0 : share * smallGroupShare(
                run,
                FeaturesConfig.get().soloArmorShare
            )
        );

        if (damage > 0.0) {
            taper(
                mob,
                Attributes.ATTACK_DAMAGE,
                damage,
                damageShare
            );
        } else {
            setBase(
                mob,
                Attributes.ATTACK_DAMAGE,
                heldDamage(mob) * damageShare * (dungeon.getDifficultyMobDamageModificatorMap().getOrDefault(
                    difficulty,
                    1.0F
                ) - 1.0)
            );
        }

        mob.setHealth(mob.getMaxHealth());
    }

    private static double own(
        Mob mob,
        Holder<Attribute> attribute
    ) {
        return mob.getAttribute(attribute) == null ? 0.0 : mob.getAttributeValue(attribute);
    }

    private static double heldDamage(Mob mob) {
        double[] damage = {0.0};

        mob.getMainHandItem().forEachModifier(
            EquipmentSlot.MAINHAND,
            (attribute, modifier) -> {
                if (attribute.equals(Attributes.ATTACK_DAMAGE) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                    damage[0] += modifier.amount();
                }
            }
        );

        return damage[0];
    }

    private static void taper(
        Mob mob,
        Holder<Attribute> attribute,
        double own,
        double share
    ) {
        AttributeInstance instance = mob.getAttribute(attribute);

        if (instance != null) {
            instance.setBaseValue(own + (instance.getBaseValue() - own) * share);
        }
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

        mob.addTag(RANDOM_SIZE_SKIP);

        scale(
            mob,
            Attributes.MAX_HEALTH,
            stats.health()
        );

        scale(
            mob,
            Attributes.ATTACK_DAMAGE,
            stats.damage() > 1.0 ? 1.0 + (stats.damage() - 1.0) * groupDamageShare(run) : stats.damage()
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

    private static double smallGroupShare(
        ExpeditionData.Run run,
        double solo
    ) {
        return Math.min(
            1.0,
            solo + (1.0 - solo) / 2.0 * Math.max(0, run.entered.size() - 1)
        );
    }

    private static double groupDamageShare(ExpeditionData.Run run) {
        FeaturesConfig config = FeaturesConfig.get();

        return Math.min(
            1.0,
            config.soloDamageShare + config.damageSharePerExtraPlayer * Math.max(0, run.entered.size() - 1)
        );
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

    public static boolean mayTeleport(
        Mob mob,
        BlockPos asked
    ) {
        if (!(mob.level() instanceof ServerLevel level)) {
            return true;
        }

        ExpeditionData.Run run = runFor(mob);

        if (run == null) {
            return true;
        }

        BlockPos.MutableBlockPos landing = asked.mutable();

        while (landing.getY() > level.getMinY() && !level.getBlockState(landing.below()).is(BlockTags.BLOCKS_MOTION)) {
            landing.move(Direction.DOWN);
        }

        return inReach(
            run,
            mob,
            landing
        ) && (roofed(
            level,
            landing
        ) || !roofed(
            level,
            mob.blockPosition()
        ));
    }

    public static boolean mayAttach(
        Mob mob,
        BlockPos pos
    ) {
        ExpeditionData.Run run = mob.level() instanceof ServerLevel ? runFor(mob) : null;

        return run == null || inReach(
            run,
            mob,
            pos
        ) && (roofed(
            mob.level(),
            pos
        ) || !roofed(
            mob.level(),
            mob.blockPosition()
        ));
    }

    private static boolean inReach(
        ExpeditionData.Run run,
        Mob mob,
        BlockPos to
    ) {
        if (BossLeash.holds(
            run,
            mob
        )) {
            return BossLeash.inBossRoom(
                run,
                to
            );
        }

        BlockPos from = mob.blockPosition();

        return run.rooms.stream().anyMatch(room -> room.isInside(from) && room.isInside(to));
    }

    private static boolean roofed(
        Level level,
        BlockPos pos
    ) {
        return pos.getY() < level.getHeight(
            Heightmap.Types.MOTION_BLOCKING,
            pos.getX(),
            pos.getZ()
        );
    }

    static ExpeditionData.Run runFor(Entity entity) {
        return Expeditions.data() != null && inDungeon(entity) ? Expeditions.data().runAt(ExpeditionPlots.indexCovering(entity.blockPosition())) : null;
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
