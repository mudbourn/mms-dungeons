package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmseconomy.MmsEconomy;
import info.mudbourn.mmseconomy.account.AccountAccess;
import info.mudbourn.mmseconomy.account.Accounts;
import info.mudbourn.mmseconomy.block.DepotBlockEntity;
import info.mudbourn.mmseconomy.deal.Spot;
import info.mudbourn.mmseconomy.market.Depot;
import info.mudbourn.mmseconomy.market.DepotRecord;
import info.mudbourn.mmseconomy.market.DepotShops;
import info.mudbourn.mmseconomy.market.Depots;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.phys.Vec3;

final class GuildAccounts {

    static final String DEPOT_FAILED = "The depot could not be loaded. Try again.";

    private static final double LOOK_REACH = 6.0;

    private GuildAccounts() {
    }

    static void register() {
        Accounts.setGuard((player, account, access) -> {
            GuildData data = Guilds.data();
            Guild guild = data == null ? null : data.byId(account);

            return guild != null && Guilds.allowed(
                player,
                guild,
                access == AccountAccess.MANAGE ? GuildRank.OFFICER : GuildRank.MEMBER
            );
        });
    }

    // Treasury //
        static void open(
            MinecraftServer server,
            Guild guild
        ) {
            Accounts.get(server).open(
                guild.id,
                guild.name
            );
        }

        static long balance(
            MinecraftServer server,
            Guild guild
        ) {
            return Accounts.get(server).balance(guild.id);
        }

        static boolean move(
            MinecraftServer server,
            Guild guild,
            long pice,
            String note
        ) {
            return Accounts.move(
                server,
                guild.id,
                pice,
                note
            );
        }
    // END Treasury //

    // Depot //
        static void withDepot(
            MinecraftServer server,
            Guild guild,
            Runnable body,
            Runnable failed
        ) {
            BountyDepots.load(
                server,
                BountyDepots.spots(
                    server,
                    guild.id
                ),
                body,
                failed
            );
        }

        static List<Container> barrels(
            MinecraftServer server,
            Guild guild
        ) {
            List<Container> barrels = new ArrayList<>();

            for (DepotRecord record : placed(
                server,
                guild
            )) {
                barrels.addAll(BountyDepots.barrels(
                    server,
                    new Spot(
                        record.pos,
                        record.dimension
                    )
                ));
            }

            return barrels;
        }

        static boolean hasDepot(
            MinecraftServer server,
            Guild guild
        ) {
            return !placed(
                server,
                guild
            ).isEmpty();
        }

        private static List<DepotRecord> placed(
            MinecraftServer server,
            Guild guild
        ) {
            return Depots.get(server).ownedBy(guild.id).stream()
                .filter(record -> !record.parked())
                .toList();
        }

        static DepotBlockEntity depotNearby(
            ServerPlayer player,
            UUID owner
        ) {
            ServerLevel level = player.level();
            BlockPos looked = Depot.lookedAtDepot(
                player,
                LOOK_REACH
            );

            if (looked != null
                && level.getBlockEntity(looked) instanceof DepotBlockEntity depot
                && Depots.get(level.getServer()).find(depot.depotId()) instanceof DepotRecord record
                && !record.parked()
                && owner.equals(record.owner)) {
                return depot;
            }

            String dimension = level.dimension().identifier().toString();
            DepotRecord nearest = Depots.get(level.getServer()).ownedBy(owner).stream()
                .filter(record -> !record.parked()
                    && record.dimension.equals(dimension)
                    && Depot.withinReach(
                        player,
                        record.pos,
                        MmsEconomy.config().shopMarketRange,
                        MmsEconomy.config().shopVerticalRange
                    )
                    && level.isLoaded(record.pos))
                .min(Comparator.comparingDouble(record -> player.distanceToSqr(Vec3.atCenterOf(record.pos))))
                .orElse(null);

            return nearest != null && level.getBlockEntity(nearest.pos) instanceof DepotBlockEntity depot ? depot : null;
        }

        static void transfer(
            ServerPlayer player,
            DepotBlockEntity depot,
            UUID owner,
            String ownerName
        ) {
            DepotShops.transfer(
                player.level(),
                depot,
                owner,
                ownerName
            );
        }
    // END Depot //
}
