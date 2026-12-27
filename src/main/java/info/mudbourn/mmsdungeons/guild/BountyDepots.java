package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmseconomy.deal.Spot;
import info.mudbourn.mmseconomy.deal.WholesaleManager;
import info.mudbourn.mmseconomy.market.Depot;
import info.mudbourn.mmseconomy.market.DepotRecord;
import info.mudbourn.mmseconomy.market.Depots;
import info.mudbourn.mmseconomy.market.Market;
import info.mudbourn.mmsdungeons.expedition.ChunkLoads;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;

final class BountyDepots {

    private static final double LOOK_REACH = 6.0;
    private static final int DEPOT_SPAN = 2;

    private BountyDepots() {
    }

    static Spot ownedNearby(ServerPlayer player) {
        ServerLevel world = player.level();
        BlockPos looked = Depot.lookedAtDepot(player, LOOK_REACH);
        if (looked != null && Market.get(world.getServer()).ownsAnyAt(looked, player.getUUID())) {
            return new Spot(looked, world.dimension().identifier().toString());
        }
        return WholesaleManager.ownDepot(player);
    }

    static void load(
        MinecraftServer server,
        List<Spot> spots,
        Runnable body,
        Runnable failed
    ) {
        for (Spot spot : spots) {
            ServerLevel level = level(
                server,
                spot
            );

            if (level == null) {
                continue;
            }

            List<ChunkPos> chunks = around(spot.pos());
            boolean missing = chunks.stream().anyMatch(chunk -> level.getChunkSource().getChunkNow(
                chunk.x(),
                chunk.z()
            ) == null);

            if (missing) {
                ChunkLoads.load(
                    level,
                    chunks,
                    ready -> {
                        if (ready) {
                            load(
                                server,
                                spots,
                                body,
                                failed
                            );
                        } else {
                            failed.run();
                        }
                    }
                );

                return;
            }
        }

        body.run();
    }

    static List<Spot> spots(
        MinecraftServer server,
        UUID owner
    ) {
        return Depots.get(server).ownedBy(owner).stream()
            .filter(record -> !record.parked())
            .map(record -> new Spot(
                record.pos,
                record.dimension
            ))
            .toList();
    }

    static Spot ownedAny(
        MinecraftServer server,
        UUID owner
    ) {
        for (Spot spot : spots(
            server,
            owner
        )) {
            if (!barrels(
                server,
                spot
            ).isEmpty()) {
                return spot;
            }
        }

        return null;
    }

    static boolean takenOver(
        MinecraftServer server,
        Spot spot,
        UUID owner
    ) {
        DepotRecord record = Depots.get(server).at(
            spot.dimension(),
            spot.pos()
        );

        return record != null && !record.owner.equals(owner);
    }

    static List<Container> barrels(MinecraftServer server, Spot spot) {
        ServerLevel world = spot == null ? null : level(
            server,
            spot
        );

        return world == null ? List.of() : Depot.barrels(
            world,
            spot.pos()
        );
    }

    static int room(List<Container> barrels, ItemStack template) {
        int room = 0;
        int limit = template.getMaxStackSize();
        for (Container barrel : barrels) {
            int cap = Math.min(limit, barrel.getMaxStackSize());
            for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
                ItemStack stack = barrel.getItem(slot);
                if (stack.isEmpty()) {
                    room += cap;
                } else if (ItemStack.isSameItemSameComponents(stack, template)) {
                    room += Math.max(0, cap - stack.getCount());
                }
            }
        }
        return room;
    }

    private static ServerLevel level(
        MinecraftServer server,
        Spot spot
    ) {
        Identifier id = Identifier.tryParse(spot.dimension());

        return id == null ? null : server.getLevel(ResourceKey.create(
            Registries.DIMENSION,
            id
        ));
    }

    private static List<ChunkPos> around(BlockPos pos) {
        List<ChunkPos> chunks = new ArrayList<>();

        for (int x = -DEPOT_SPAN; x <= DEPOT_SPAN; x += DEPOT_SPAN) {
            for (int z = -DEPOT_SPAN; z <= DEPOT_SPAN; z += DEPOT_SPAN) {
                ChunkPos chunk = ChunkPos.containing(pos.offset(
                    x,
                    0,
                    z
                ));

                if (!chunks.contains(chunk)) {
                    chunks.add(chunk);
                }
            }
        }

        return chunks;
    }
}
