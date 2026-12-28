package info.mudbourn.mmsdungeons.corpse;

import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.expedition.ChunkLoads;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import info.mudbourn.mmsdungeons.guild.Guilds;
import info.mudbourn.mmsdungeons.guild.Milestones;
import info.mudbourn.mmsdungeons.party.Parties;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.dungeonz.init.DimensionInit;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.PushReaction;
import org.jspecify.annotations.Nullable;

public final class Caskets {

    private static final String NAME = "casket";
    private static final int EMPTY_STACK = 16;
    private static final float HARDNESS = 2.0F;
    private static final float BLAST_RESISTANCE = 3_600_000.0F;
    private static final int SET_DOWN_RADIUS = 8;
    private static final int TICK_INTERVAL = 20;
    private static final int ITEM_LIFETIME = 6_000;
    private static final int VOID_DEPTH = 64;
    private static final long SEEN_REFRESH = 60_000L;
    private static final long DAY = 24 * 60 * 60_000L;
    private static final List<BlockPos> NEARBY = nearby();

    public static DataComponentType<Seal> SEAL;
    static Block BLOCK;
    static Item ITEM;
    static BlockEntityType<CasketBlockEntity> BLOCK_ENTITY;

    private static SoundEvent sealSound;
    private static SoundEvent openSound;
    private static SoundEvent liftSound;

    private Caskets() {
    }

    static void register() {
        Identifier id = MmsDungeons.id(NAME);

        SEAL = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE,
            id,
            DataComponentType.<Seal>builder()
                .persistent(Seal.CODEC)
                .networkSynchronized(Seal.STREAM_CODEC)
                .build()
        );

        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(
                BuiltInRegistries.BLOCK.key(),
                id
            ))
            .strength(
                HARDNESS,
                BLAST_RESISTANCE
            )
            .sound(SoundType.WOOD)
            .noOcclusion()
            .noLootTable()
            .pushReaction(PushReaction.IMMOVEABLE);

        BLOCK = Registry.register(
            BuiltInRegistries.BLOCK,
            id,
            new CasketBlock(properties)
        );

        Item.Properties itemProperties = new Item.Properties()
            .setId(ResourceKey.create(
                BuiltInRegistries.ITEM.key(),
                id
            ))
            .useBlockDescriptionPrefix()
            .stacksTo(EMPTY_STACK);

        ITEM = Registry.register(
            BuiltInRegistries.ITEM,
            id,
            new CasketItem(
                BLOCK,
                itemProperties
            )
        );

        BLOCK_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id,
            new BlockEntityType<>(
                CasketBlockEntity::new,
                Set.of(BLOCK)
            )
        );

        sealSound = sound("casket_seal");
        openSound = sound("casket_open");
        liftSound = sound("casket_lift");

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
            .register(output -> output.accept(ITEM));

        ServerEntityEvents.ENTITY_UNLOAD.register(Caskets::unloaded);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> mayBreak(
            level,
            player,
            pos,
            state
        ));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            BlockState state = level.getBlockState(hit.getBlockPos());

            if (hand != InteractionHand.MAIN_HAND
                || player.isSpectator()
                || !player.isSecondaryUseActive()
                || !state.is(BLOCK)
                || !state.getValue(CasketBlock.SEALED)) {
                return InteractionResult.PASS;
            }

            if (player instanceof ServerPlayer picker) {
                pickUp(
                    picker,
                    CasketBlock.foot(
                        state,
                        hit.getBlockPos()
                    )
                );
            }

            return InteractionResult.SUCCESS;
        });
    }

    private static SoundEvent sound(String name) {
        Identifier id = MmsDungeons.id(name);

        return Registry.register(
            BuiltInRegistries.SOUND_EVENT,
            id,
            SoundEvent.createVariableRangeEvent(id)
        );
    }

    static boolean sealed(ItemStack stack) {
        return stack.has(SEAL);
    }

    static @Nullable InteractionHand emptyHand(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);

            if (stack.is(ITEM) && !sealed(stack)) {
                return hand;
            }
        }

        return null;
    }

    static void fill(
        ServerPlayer user,
        Entity marker,
        InteractionHand hand
    ) {
        MinecraftServer server = user.level().getServer();
        CorpseData data = CorpseData.get(server);
        CorpseData.Corpse corpse = data.byMarker(marker.getUUID());

        if (corpse == null) {
            return;
        }

        if (!mayCarry(
            user,
            corpse.owner
        )) {
            tell(
                user,
                "stranger"
            );

            return;
        }

        CorpseMarkers.remove(
            server,
            corpse
        );

        Place.Casket casket = at(
            null,
            UUID.randomUUID(),
            (ServerLevel) user.level(),
            marker.blockPosition(),
            false,
            Optional.of(user.getUUID())
        );

        corpse.place = casket;
        data.setDirty();

        ItemStack filled = sealedStack(new Seal(
            corpse.id,
            casket.token(),
            corpse.profile.partialProfile().name(),
            deadline(casket)
        ));
        ItemStack held = user.getItemInHand(hand);
        boolean last = held.getCount() == 1 && !user.hasInfiniteMaterials();

        if (last) {
            user.setItemInHand(
                hand,
                filled
            );
        } else {
            held.consume(
                1,
                user
            );
            give(
                user,
                filled
            );
        }

        play(
            user.level(),
            marker.blockPosition(),
            sealSound
        );
        tell(
            user,
            "sealed"
        );
    }

    static void placed(
        ServerPlayer player,
        BlockPos pos,
        Seal seal
    ) {
        ServerLevel level = (ServerLevel) player.level();
        CorpseData data = CorpseData.get(level.getServer());
        CorpseData.Corpse corpse = record(
            level.getServer(),
            seal
        );

        if (corpse == null || !(level.getBlockEntity(pos) instanceof CasketBlockEntity entity)) {
            return;
        }

        Place.Casket casket = at(
            (Place.Casket) corpse.place,
            UUID.randomUUID(),
            level,
            pos,
            true,
            carrier(
                corpse,
                player
            )
        );

        corpse.place = casket;
        data.setDirty();
        entity.seal(seal.with(
            casket.token(),
            deadline(casket)
        ));
    }

    static void use(
        ServerPlayer user,
        BlockPos pos
    ) {
        ServerLevel level = (ServerLevel) user.level();
        MinecraftServer server = level.getServer();

        if (!(level.getBlockEntity(pos) instanceof CasketBlockEntity entity) || entity.seal() == null) {
            return;
        }

        CorpseData.Corpse corpse = record(
            server,
            entity.seal()
        );

        if (corpse == null) {
            empty(
                level,
                pos,
                entity
            );

            return;
        }

        if (!user.getUUID().equals(corpse.owner)) {
            user.sendSystemMessage(
                Component.translatable(
                    "gui.mms_dungeons.casket.holds",
                    entity.seal().owner()
                ),
                true
            );

            return;
        }

        Place.Casket casket = (Place.Casket) corpse.place;

        entity.seal(null);
        level.removeBlock(
            pos,
            false
        );
        play(
            level,
            pos,
            openSound
        );
        Corpses.recover(
            user,
            corpse
        );

        if (!dungeon(level.dimension())) {
            casket.carrier().ifPresent(carrier -> Milestones.casketHome(
                server,
                carrier
            ));
        }
    }

    private static void pickUp(
        ServerPlayer picker,
        BlockPos pos
    ) {
        ServerLevel level = (ServerLevel) picker.level();

        if (!(level.getBlockEntity(pos) instanceof CasketBlockEntity entity) || entity.seal() == null) {
            return;
        }

        CorpseData.Corpse corpse = record(
            level.getServer(),
            entity.seal()
        );

        if (corpse == null) {
            empty(
                level,
                pos,
                entity
            );

            return;
        }

        if (!mayCarry(
            picker,
            corpse.owner
        )) {
            tell(
                picker,
                "not_yours"
            );

            return;
        }

        ItemStack lifted = lift(
            picker,
            pos,
            corpse,
            entity
        );

        level.removeBlock(
            pos,
            false
        );
        give(
            picker,
            lifted
        );
        play(
            level,
            pos,
            liftSound
        );
    }

    static void broken(
        ServerPlayer breaker,
        BlockPos pos
    ) {
        ServerLevel level = (ServerLevel) breaker.level();

        if (!(level.getBlockEntity(pos) instanceof CasketBlockEntity entity)) {
            return;
        }

        CorpseData.Corpse corpse = entity.seal() == null ? null : record(
            level.getServer(),
            entity.seal()
        );

        if (corpse != null) {
            level.addFreshEntity(new ItemEntity(
                level,
                pos.getX() + 0.5,
                pos.getY() + 0.5,
                pos.getZ() + 0.5,
                lift(
                    breaker,
                    pos,
                    corpse,
                    entity
                )
            ));
        } else if (!breaker.hasInfiniteMaterials()) {
            entity.seal(null);
            Block.popResource(
                level,
                pos,
                new ItemStack(ITEM)
            );
        }
    }

    private static boolean mayBreak(
        Level level,
        Player player,
        BlockPos pos,
        BlockState state
    ) {
        if (!state.is(BLOCK)
            || !(level instanceof ServerLevel server)
            || !(level.getBlockEntity(CasketBlock.foot(
                state,
                pos
            )) instanceof CasketBlockEntity entity)
            || entity.seal() == null) {
            return true;
        }

        CorpseData.Corpse corpse = record(
            server.getServer(),
            entity.seal()
        );

        if (corpse == null || mayCarry(
            player,
            corpse.owner
        )) {
            return true;
        }

        tell(
            (ServerPlayer) player,
            "not_yours"
        );

        return false;
    }

    private static ItemStack lift(
        ServerPlayer player,
        BlockPos pos,
        CorpseData.Corpse corpse,
        CasketBlockEntity entity
    ) {
        ServerLevel level = (ServerLevel) player.level();
        Place.Casket casket = at(
            (Place.Casket) corpse.place,
            UUID.randomUUID(),
            level,
            pos,
            false,
            carrier(
                corpse,
                player
            )
        );
        Seal seal = entity.seal().with(
            casket.token(),
            deadline(casket)
        );

        corpse.place = casket;
        CorpseData.get(level.getServer()).setDirty();
        entity.seal(null);

        return sealedStack(seal);
    }

    static void setDown(
        ServerPlayer player,
        ServerLevel level,
        BlockPos pos
    ) {
        MinecraftServer server = level.getServer();
        List<Seal> seals = new ArrayList<>();

        rewriteCarried(
            player,
            stack -> {
                Seal seal = stack.get(SEAL);

                if (seal == null || record(
                    server,
                    seal
                ) == null) {
                    return stack;
                }

                seals.add(seal);

                return ItemStack.EMPTY;
            }
        );

        if (seals.isEmpty()) {
            return;
        }

        Direction facing = player.getDirection();
        CorpseData data = CorpseData.get(server);

        for (Seal seal : seals) {
            CorpseData.Corpse corpse = record(
                server,
                seal
            );

            if (corpse != null) {
                corpse.place = at(
                    (Place.Casket) corpse.place,
                    seal.token(),
                    level,
                    pos,
                    false,
                    carrier(
                        corpse,
                        player
                    )
                );
                data.setDirty();
            }
        }

        List<ChunkPos> chunks = ChunkPos.rangeClosed(
            ChunkPos.containing(pos.offset(
                -SET_DOWN_RADIUS - 1,
                0,
                -SET_DOWN_RADIUS - 1
            )),
            ChunkPos.containing(pos.offset(
                SET_DOWN_RADIUS + 1,
                0,
                SET_DOWN_RADIUS + 1
            ))
        ).toList();

        if (chunks.stream().allMatch(chunk -> level.getChunkSource().getChunkNow(
            chunk.x(),
            chunk.z()
        ) != null)) {
            seals.forEach(seal -> setDown(
                level,
                pos,
                facing,
                seal
            ));
        } else {
            ChunkLoads.load(
                level,
                chunks,
                ready -> seals.forEach(seal -> {
                    if (ready) {
                        setDown(
                            level,
                            pos,
                            facing,
                            seal
                        );
                    } else {
                        drift(
                            server,
                            seal
                        );
                    }
                })
            );
        }
    }

    private static void setDown(
        ServerLevel level,
        BlockPos death,
        Direction facing,
        Seal seal
    ) {
        MinecraftServer server = level.getServer();
        CorpseData.Corpse corpse = record(
            server,
            seal
        );

        if (corpse == null) {
            return;
        }

        for (BlockPos offset : NEARBY) {
            BlockPos foot = death.offset(offset);

            for (int turn = 0; turn < 4; turn++) {
                if (!open(
                    level,
                    foot
                ) || !open(
                    level,
                    foot.relative(facing)
                )) {
                    facing = facing.getClockWise();

                    continue;
                }

                BlockState state = BLOCK.defaultBlockState()
                    .setValue(
                        CasketBlock.FACING,
                        facing
                    )
                    .setValue(
                        CasketBlock.SEALED,
                        true
                    );
                int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

                level.setBlock(
                    foot,
                    state,
                    flags
                );
                level.setBlock(
                    foot.relative(facing),
                    state.setValue(
                        CasketBlock.PART,
                        BedPart.HEAD
                    ),
                    flags
                );

                Place.Casket casket = at(
                    (Place.Casket) corpse.place,
                    UUID.randomUUID(),
                    level,
                    foot,
                    true,
                    ((Place.Casket) corpse.place).carrier()
                );

                corpse.place = casket;
                CorpseData.get(server).setDirty();

                if (level.getBlockEntity(foot) instanceof CasketBlockEntity entity) {
                    entity.seal(seal.with(
                        casket.token(),
                        deadline(casket)
                    ));
                }

                play(
                    level,
                    foot,
                    sealSound
                );

                return;
            }
        }

        Drifting.drift(
            server,
            corpse
        );
    }

    private static boolean open(
        ServerLevel level,
        BlockPos pos
    ) {
        if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
            return false;
        }

        BlockState state = level.getBlockState(pos);
        BlockPos below = pos.below();

        return state.canBeReplaced()
            && state.getFluidState().isEmpty()
            && level.getBlockState(below).isFaceSturdy(
                level,
                below,
                Direction.UP
            );
    }

    static void tickBlock(
        Level level,
        BlockPos pos,
        CasketBlockEntity entity
    ) {
        if (level.getGameTime() % TICK_INTERVAL == 0
            && level instanceof ServerLevel server
            && entity.seal() != null
            && record(
                server.getServer(),
                entity.seal()
            ) == null) {
            empty(
                server,
                pos,
                entity
            );
        }
    }

    private static void empty(
        ServerLevel level,
        BlockPos pos,
        CasketBlockEntity entity
    ) {
        BlockState state = level.getBlockState(pos);

        entity.seal(null);

        if (!state.is(BLOCK)) {
            return;
        }

        Direction facing = state.getValue(CasketBlock.FACING);

        level.setBlock(
            pos,
            state.setValue(
                CasketBlock.SEALED,
                false
            ),
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
        );

        BlockPos head = pos.relative(facing);
        BlockState other = level.getBlockState(head);

        if (other.is(BLOCK)) {
            level.setBlock(
                head,
                other.setValue(
                    CasketBlock.SEALED,
                    false
                ),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
            );
        }
    }

    static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        Set<UUID> held = scan(server);

        for (CorpseData.Corpse corpse : CorpseData.get(server).all()) {
            if (corpse.place instanceof Place.Casket casket && lost(
                server,
                casket,
                held.contains(casket.token()),
                now
            )) {
                Drifting.drift(
                    server,
                    corpse
                );
            }
        }
    }

    private static boolean lost(
        MinecraftServer server,
        Place.Casket casket,
        boolean held,
        long now
    ) {
        if (casket.placed() && removed(
            server,
            casket
        )) {
            return true;
        }

        boolean carried = !casket.placed();

        if (casket.at().dimension().equals(DimensionInit.DUNGEON_WORLD)
            && !casket.run().map(Expeditions::isRunning).orElse(false)
            && !(carried && held)) {
            return true;
        }

        if (casket.outside() != 0L) {
            return now - casket.outside() >= DAY;
        }

        return carried && !held && now - casket.seen() >= DAY;
    }

    private static boolean removed(
        MinecraftServer server,
        Place.Casket casket
    ) {
        ServerLevel level = server.getLevel(casket.at().dimension());
        BlockPos pos = casket.at().pos();

        if (level == null) {
            return false;
        }

        LevelChunk chunk = level.getChunkSource().getChunkNow(
            SectionPos.blockToSectionCoord(pos.getX()),
            SectionPos.blockToSectionCoord(pos.getZ())
        );

        return chunk != null && !(chunk.getBlockEntity(pos) instanceof CasketBlockEntity entity
            && entity.seal() != null
            && entity.seal().token().equals(casket.token()));
    }

    private static Set<UUID> scan(MinecraftServer server) {
        Set<UUID> held = new HashSet<>();

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            rewriteCarried(
                player,
                stack -> seen(
                    player,
                    stack,
                    held
                )
            );
        }

        return held;
    }

    private static ItemStack seen(
        ServerPlayer player,
        ItemStack stack,
        Set<UUID> held
    ) {
        Seal seal = stack.get(SEAL);

        if (seal == null) {
            return stack;
        }

        ServerLevel level = (ServerLevel) player.level();
        CorpseData.Corpse corpse = record(
            level.getServer(),
            seal
        );

        if (corpse == null) {
            return emptied(stack);
        }

        Place.Casket before = (Place.Casket) corpse.place;

        if (before.placed()) {
            return stack;
        }

        held.add(seal.token());

        Place.Casket after = at(
            before,
            before.token(),
            level,
            player.blockPosition(),
            false,
            carrier(
                corpse,
                player
            )
        );

        if (!after.at().dimension().equals(before.at().dimension())
            || !after.run().equals(before.run())
            || !after.carrier().equals(before.carrier())
            || after.seen() - before.seen() >= SEEN_REFRESH) {
            corpse.place = after;
            CorpseData.get(level.getServer()).setDirty();
        }

        long deadline = deadline((Place.Casket) corpse.place);

        if (deadline == seal.drifts()) {
            return stack;
        }

        ItemStack updated = stack.copy();

        updated.set(
            SEAL,
            seal.with(
                seal.token(),
                deadline
            )
        );

        return updated;
    }

    private static void rewriteCarried(
        ServerPlayer player,
        UnaryOperator<ItemStack> casket
    ) {
        for (var container : Carried.containers(player)) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                ItemStack stack = container.getItem(slot);
                ItemStack left = Carried.rewrite(
                    stack,
                    casket
                );

                if (left != stack) {
                    container.setItem(
                        slot,
                        left
                    );
                    container.setChanged();
                }
            }
        }

        ItemStack cursor = player.containerMenu.getCarried();
        ItemStack left = Carried.rewrite(
            cursor,
            casket
        );

        if (left != cursor) {
            player.containerMenu.setCarried(left);
        }
    }

    private static void unloaded(
        Entity entity,
        ServerLevel level
    ) {
        if (!(entity instanceof ItemEntity item)
            || item.getItem().isEmpty()
            || !gone(
                item,
                level
            )) {
            return;
        }

        MinecraftServer server = level.getServer();
        List<Seal> seals = new ArrayList<>();

        Carried.rewrite(
            item.getItem(),
            stack -> {
                Seal seal = stack.get(SEAL);

                if (seal != null) {
                    seals.add(seal);
                }

                return stack;
            }
        );

        if (seals.isEmpty()) {
            return;
        }

        Set<UUID> held = scan(server);

        for (Seal seal : seals) {
            if (!held.contains(seal.token())) {
                drift(
                    server,
                    seal
                );
            }
        }
    }

    private static boolean gone(
        ItemEntity item,
        ServerLevel level
    ) {
        Entity.RemovalReason reason = item.getRemovalReason();

        return reason == Entity.RemovalReason.KILLED
            || reason == Entity.RemovalReason.DISCARDED
            && (item.getAge() >= ITEM_LIFETIME || item.getY() < level.getMinY() - VOID_DEPTH);
    }

    static void drift(
        MinecraftServer server,
        Seal seal
    ) {
        CorpseData.Corpse corpse = record(
            server,
            seal
        );

        if (corpse != null) {
            Drifting.drift(
                server,
                corpse
            );
        }
    }

    static void driftAll(
        MinecraftServer server,
        ResourceKey<Level> dimension
    ) {
        Set<UUID> held = scan(server);

        for (CorpseData.Corpse corpse : CorpseData.get(server).all()) {
            if (corpse.place instanceof Place.Casket casket
                && casket.at().dimension().equals(dimension)
                && (casket.placed() || !held.contains(casket.token()))) {
                Drifting.drift(
                    server,
                    corpse
                );
            }
        }
    }

    static void driftRun(
        MinecraftServer server,
        UUID run
    ) {
        Set<UUID> held = scan(server);

        for (CorpseData.Corpse corpse : CorpseData.get(server).all()) {
            if (corpse.place instanceof Place.Casket casket
                && casket.at().dimension().equals(DimensionInit.DUNGEON_WORLD)
                && casket.run().filter(run::equals).isPresent()
                && (casket.placed() || !held.contains(casket.token()))) {
                Drifting.drift(
                    server,
                    corpse
                );
            }
        }
    }

    static void clearStale(
        MinecraftServer server,
        ItemStack stack
    ) {
        Seal seal = stack.get(SEAL);

        if (seal != null && record(
            server,
            seal
        ) == null) {
            stack.remove(SEAL);
            stack.set(
                DataComponents.MAX_STACK_SIZE,
                EMPTY_STACK
            );
        }
    }

    private static ItemStack emptied(ItemStack stack) {
        ItemStack empty = stack.copy();

        empty.remove(SEAL);
        empty.set(
            DataComponents.MAX_STACK_SIZE,
            EMPTY_STACK
        );

        return empty;
    }

    private static ItemStack sealedStack(Seal seal) {
        ItemStack stack = new ItemStack(ITEM);

        stack.set(
            SEAL,
            seal
        );
        stack.set(
            DataComponents.MAX_STACK_SIZE,
            1
        );

        return stack;
    }

    private static CorpseData.@Nullable Corpse record(
        MinecraftServer server,
        Seal seal
    ) {
        CorpseData.Corpse corpse = CorpseData.get(server).byId(seal.corpse());

        return corpse != null && corpse.place instanceof Place.Casket casket && casket.token().equals(seal.token())
            ? corpse
            : null;
    }

    private static Place.Casket at(
        Place.@Nullable Casket before,
        UUID token,
        ServerLevel level,
        BlockPos pos,
        boolean placed,
        Optional<UUID> carrier
    ) {
        long now = System.currentTimeMillis();
        Expeditions.Site site = level.dimension().equals(DimensionInit.DUNGEON_WORLD) ? Expeditions.siteAt(
            level,
            pos
        ) : null;
        long outside = before != null && before.outside() != 0L
            ? before.outside()
            : dungeon(level.dimension()) ? 0L : now;

        return new Place.Casket(
            token,
            GlobalPos.of(
                level.dimension(),
                pos
            ),
            placed,
            Optional.ofNullable(site).map(Expeditions.Site::run),
            carrier,
            outside,
            now
        );
    }

    private static Optional<UUID> carrier(
        CorpseData.Corpse corpse,
        ServerPlayer player
    ) {
        return player.getUUID().equals(corpse.owner)
            ? ((Place.Casket) corpse.place).carrier()
            : Optional.of(player.getUUID());
    }

    private static boolean dungeon(ResourceKey<Level> dimension) {
        return dimension.equals(DungeonDimension.LEVEL)
            || dimension.equals(AerialHellDimensions.AERIAL_HELL_DIMENSION)
            || dimension.equals(DimensionInit.DUNGEON_WORLD);
    }

    private static long deadline(Place.Casket casket) {
        return casket.outside() == 0L ? 0L : casket.outside() + DAY;
    }

    private static boolean mayCarry(
        Player player,
        UUID owner
    ) {
        return player.getUUID().equals(owner)
            || Parties.data().sameParty(
                player.getUUID(),
                owner
            )
            || Guilds.sameGuild(
                player.getUUID(),
                owner
            );
    }

    private static void give(
        ServerPlayer player,
        ItemStack stack
    ) {
        player.getInventory().placeItemBackInInventory(
            stack,
            Prediction.SERVER_ONLY
        );
    }

    private static void play(
        Level level,
        BlockPos pos,
        SoundEvent sound
    ) {
        level.playSound(
            null,
            pos,
            sound,
            SoundSource.BLOCKS
        );
    }

    private static void tell(
        ServerPlayer player,
        String key
    ) {
        player.sendSystemMessage(
            Component.translatable("gui.mms_dungeons.casket." + key),
            true
        );
    }

    private static List<BlockPos> nearby() {
        List<BlockPos> offsets = new ArrayList<>();

        for (int x = -SET_DOWN_RADIUS; x <= SET_DOWN_RADIUS; x++) {
            for (int y = -SET_DOWN_RADIUS; y <= SET_DOWN_RADIUS; y++) {
                for (int z = -SET_DOWN_RADIUS; z <= SET_DOWN_RADIUS; z++) {
                    if (x * x + y * y + z * z <= SET_DOWN_RADIUS * SET_DOWN_RADIUS) {
                        offsets.add(new BlockPos(
                            x,
                            y,
                            z
                        ));
                    }
                }
            }
        }

        offsets.sort(Comparator.comparingDouble(offset -> offset.distSqr(BlockPos.ZERO)));

        return List.copyOf(offsets);
    }
}
