package info.mudbourn.mmsdungeons.corpse;

import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import info.mudbourn.mmsdungeons.guild.Milestones;
import info.mudbourn.mmsdungeons.party.Parties;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.dungeonz.init.DimensionInit;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

public final class Corpses {

    private static final int SETTLE_INTERVAL = 20;
    private static final double SUMMON_DISTANCE = 2.0;

    public static Item RECOVERY_CROSS;

    private Corpses() {
    }

    public record Lying(
        UUID owner,
        String name,
        BlockPos pos
    ) {
    }

    public static List<Lying> lyingIn(
        MinecraftServer server,
        ResourceKey<Level> dimension,
        Collection<UUID> owners
    ) {
        List<Lying> lying = new ArrayList<>();

        for (UUID owner : owners) {
            for (CorpseData.Corpse corpse : CorpseData.get(server).of(owner)) {
                BlockPos pos = corpse.place.in(dimension);

                if (pos != null) {
                    lying.add(new Lying(
                        owner,
                        Parties.data().nameOf(owner),
                        pos
                    ));
                }
            }
        }

        return lying;
    }

    public static void register() {
        CorpseMarkers.register();
        MobCorpses.register();
        Caskets.register();

        registerCross();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> server.getGameRules().set(
            GameRules.KEEP_INVENTORY,
            true,
            server
        ));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Drifting.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> RecoveryCrossItem.registerCommand(dispatcher));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Trips.tick(server);

            if (server.getTickCount() % SETTLE_INTERVAL == 0) {
                server.getAllLevels().forEach(CorpseMarkers::settle);

                Caskets.tick(server);
                Drifting.tick(server);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Drifting.tell(handler.player));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                die(player);
            }
        });

        registerInteractions();
    }

    private static void registerCross() {
        Identifier id = MmsDungeons.id("recovery_cross");
        ResourceKey<Item> key = ResourceKey.create(
            BuiltInRegistries.ITEM.key(),
            id
        );

        RECOVERY_CROSS = Registry.register(
            BuiltInRegistries.ITEM,
            id,
            new RecoveryCrossItem(new Item.Properties().stacksTo(1).setId(key))
        );
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
            .register(output -> output.accept(RECOVERY_CROSS));
    }

    private static void registerInteractions() {
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player.isSpectator() || !(entity instanceof Mannequin) || !entity.entityTags().contains(CorpseMarkers.TAG)) {
                return InteractionResult.PASS;
            }

            if (player instanceof ServerPlayer user && hand == InteractionHand.MAIN_HAND) {
                InteractionHand casket = Caskets.emptyHand(user);

                if (casket != null && !user.getUUID().equals(CorpseMarkers.ownerOf(entity))) {
                    Caskets.fill(
                        user,
                        entity,
                        casket
                    );
                } else {
                    loot(
                        user,
                        entity
                    );
                }
            }

            return InteractionResult.SUCCESS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            boolean placing = player.isSecondaryUseActive()
                && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty());

            if (level.isClientSide()
                || placing
                || !level.dimension().equals(DimensionInit.DUNGEON_WORLD)
                || !level.getBlockState(hit.getBlockPos()).is(Blocks.ENDER_CHEST)) {
                return InteractionResult.PASS;
            }

            if (player instanceof ServerPlayer opener) {
                opener.sendSystemMessage(
                    Component.translatable("gui.mms_dungeons.death.ender_chest"),
                    true
                );
            }

            return InteractionResult.FAIL;
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof Mannequin && entity.entityTags().contains(CorpseMarkers.TAG)) {
                UUID owner = CorpseMarkers.ownerOf(entity);
                CorpseData.Corpse record = CorpseData.get(level.getServer()).byMarker(entity.getUUID());

                if (record == null || owner == null || !owner.equals(record.owner)) {
                    entity.discard();
                }
            }
        });
    }

    private static void loot(
        ServerPlayer player,
        Entity marker
    ) {
        UUID owner = CorpseMarkers.ownerOf(marker);

        if (!player.getUUID().equals(owner)) {
            player.sendSystemMessage(
                Component.translatable("gui.mms_dungeons.death.not_yours"),
                true
            );

            return;
        }

        CorpseData data = CorpseData.get(player.level().getServer());
        CorpseData.Corpse corpse = data.byMarker(marker.getUUID());

        if (corpse == null || !owner.equals(corpse.owner)) {
            return;
        }

        marker.discard();
        recover(
            player,
            corpse
        );
    }

    static void recover(
        ServerPlayer player,
        CorpseData.Corpse corpse
    ) {
        CorpseData.get(player.level().getServer()).remove(corpse);

        Trips.restore(
            player,
            corpse.brought
        );

        for (ItemStack stored : corpse.items) {
            ItemStack stack = stored.copy();

            if (!player.getInventory().add(stack) && !stack.isEmpty()) {
                player.spawnAtLocation(
                    (ServerLevel) player.level(),
                    stack
                );
            }
        }

        player.sendSystemMessage(
            Component.translatable("gui.mms_dungeons.death.recovered"),
            true
        );

        if (corpse.drifted) {
            Milestones.driftedBody(player);
        }

        CorpseEvents.LOOTED.invoker().looted(
            corpse,
            player
        );
    }

    public static boolean mayHandle(
        Player player,
        Entity entity
    ) {
        if (MobCorpses.isCorpse(entity)) {
            return false;
        }

        if (!(entity instanceof Mannequin) || !entity.entityTags().contains(CorpseMarkers.TAG)) {
            return true;
        }

        return player.getUUID().equals(CorpseMarkers.ownerOf(entity));
    }

    private static void die(ServerPlayer player) {
        if (Ghosts.isGhost(player)) {
            return;
        }

        ServerLevel level = (ServerLevel) player.level();
        Trips.Trip trip = Trips.of(player);

        Carried.stow(player);

        boolean fell = trip != null && trip.ground != null && (Trips.falling(player) || overVoid(player));
        ResourceKey<Level> dimension = fell ? AerialHellDimensions.AERIAL_HELL_DIMENSION : level.dimension();
        BlockPos pos = fell ? trip.ground : player.blockPosition();
        ServerLevel there = level.getServer().getLevel(dimension);

        if (there != null) {
            Caskets.setDown(
                player,
                there,
                pos.atY(Math.max(
                    pos.getY(),
                    there.getMinY() + 1
                ))
            );
        }

        DeathLevel depth = fell ? DeathLevel.HARD : DeathLevel.at(
            level,
            pos
        );

        if (depth != null && depth != DeathLevel.SAFE) {
            bury(
                player,
                trip,
                depth,
                dimension,
                pos
            );
        }

        Trips.died(player);
    }

    private static boolean overVoid(ServerPlayer player) {
        return player.level().dimension().equals(AerialHellDimensions.AERIAL_HELL_DIMENSION)
            && CorpseMarkers.floorUnder(
                player.level(),
                player.position(),
                CollisionContext.empty()
            ) == player.getY();
    }

    private static void bury(
        ServerPlayer player,
        Trips.@Nullable Trip trip,
        DeathLevel depth,
        ResourceKey<Level> dimension,
        BlockPos pos
    ) {
        ServerLevel level = (ServerLevel) player.level();

        List<ItemStack> worn = CorpseMarkers.wornBy(player::getItemBySlot);
        Map<Identifier, Integer> brought = trip == null || trip.brought == null ? Carried.count(player) : trip.brought;
        Carried.Loss loss = Carried.take(
            player,
            brought,
            depth
        );

        if (loss.items().isEmpty()) {
            return;
        }

        boolean here = level.dimension().equals(dimension);
        BlockPos spot = here ? pos.atY(Math.max(
            pos.getY(),
            level.getMinY() + 1
        )) : pos;
        Expeditions.Site site = dimension.equals(DimensionInit.DUNGEON_WORLD) ? Expeditions.siteAt(
            level,
            spot
        ) : null;
        CorpseData.Corpse corpse = new CorpseData.Corpse(
            UUID.randomUUID(),
            player.getUUID(),
            CorpseMarkers.profileOf(player),
            loss.items(),
            loss.brought(),
            depth,
            worn,
            player.getScale(),
            System.currentTimeMillis(),
            portalOf(
                trip,
                site,
                dimension,
                spot
            ),
            new Place.Lying(
                dimension,
                spot,
                Optional.empty(),
                player.yBodyRot,
                Optional.ofNullable(site).map(Expeditions.Site::run)
            ),
            false,
            false
        );

        CorpseData.get(level.getServer()).add(corpse);

        if (here) {
            CorpseMarkers.stand(
                level,
                corpse,
                new Vec3(
                    player.getX(),
                    Math.max(
                        player.getY(),
                        level.getMinY() + 1
                    ),
                    player.getZ()
                ),
                player.yBodyRot,
                CollisionContext.of(player)
            );
        }
    }

    private static BlockPos portalOf(
        Trips.@Nullable Trip trip,
        Expeditions.@Nullable Site site,
        ResourceKey<Level> dimension,
        BlockPos spot
    ) {
        if (site != null) {
            return site.portal();
        }

        if (trip != null && trip.aerial != null && dimension.equals(AerialHellDimensions.AERIAL_HELL_DIMENSION)) {
            return trip.aerial;
        }

        return trip != null && trip.portal != null ? trip.portal : spot;
    }

    static List<CorpseData.Corpse> corpsesOf(ServerPlayer player) {
        return CorpseData.get(player.level().getServer()).of(player.getUUID());
    }

    static CorpseData.@Nullable Corpse corpse(
        ServerPlayer player,
        UUID id
    ) {
        return CorpseData.get(player.level().getServer()).byId(id);
    }

    static void summon(
        ServerPlayer player,
        CorpseData.Corpse corpse
    ) {
        ServerLevel level = (ServerLevel) player.level();

        CorpseMarkers.remove(
            level.getServer(),
            corpse
        );

        Vec3 look = Vec3.directionFromRotation(
            0.0F,
            player.getYRot()
        );
        Vec3 at = player.position().add(
            look.x * SUMMON_DISTANCE,
            0.0,
            look.z * SUMMON_DISTANCE
        );

        corpse.drifted = false;
        corpse.noticePending = false;

        CorpseMarkers.stand(
            level,
            corpse,
            at,
            player.getYRot(),
            CollisionContext.of(player)
        );
    }
}
