package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmseconomy.deal.Spot;
import info.mudbourn.mmseconomy.economy.Billing;
import info.mudbourn.mmseconomy.market.Depot;
import info.mudbourn.mmseconomy.market.DepotRecord;
import info.mudbourn.mmseconomy.market.Depots;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

final class Shipping {

    private static final Set<Shipment> LOADING = new HashSet<>();

    private Shipping() {
    }

    static void queue(
        MinecraftServer server,
        GuildData data,
        Guild guild,
        Bounty bounty
    ) {
        if (bounty.posterDepot == null) {
            return;
        }

        List<Container> barrels = GuildAccounts.barrels(
            server,
            guild
        );
        int taken = Depot.take(
            barrels,
            bounty.proof.stack(),
            bounty.proof.count()
        );

        if (taken > 0) {
            data.shipments.add(new Shipment(
                bounty.poster,
                bounty.posterDepot,
                bounty.proof.stack(),
                taken,
                bounty.finishedDay + 1
            ));
        }
    }

    static void queueStock(
        MinecraftServer server,
        GuildData data,
        Guild guild,
        ItemStack stack,
        int count
    ) {
        DepotRecord record = Depots.get(server).ownedBy(guild.id).stream()
            .filter(found -> !found.parked())
            .findFirst()
            .orElseThrow();

        data.shipments.add(new Shipment(
            guild.id,
            new Spot(
                record.pos,
                record.dimension
            ),
            stack,
            count,
            Billing.today(server) + 1
        ));
    }

    static void forgetAll() {
        LOADING.clear();
    }

    static void deliver(
        MinecraftServer server,
        GuildData data,
        long today
    ) {
        for (Shipment shipment : new ArrayList<>(data.shipments)) {
            if (shipment.arrivalDay <= today && LOADING.add(shipment)) {
                load(
                    server,
                    data,
                    shipment
                );
            }
        }
    }

    private static void load(
        MinecraftServer server,
        GuildData data,
        Shipment shipment
    ) {
        Runnable failed = () -> LOADING.remove(shipment);

        BountyDepots.load(
            server,
            List.of(shipment.depot),
            () -> {
                List<Container> barrels = BountyDepots.takenOver(
                    server,
                    shipment.depot,
                    shipment.recipient
                ) ? List.of() : BountyDepots.barrels(
                    server,
                    shipment.depot
                );

                if (!barrels.isEmpty()) {
                    insert(
                        server,
                        data,
                        shipment,
                        barrels
                    );

                    return;
                }

                BountyDepots.load(
                    server,
                    BountyDepots.spots(
                        server,
                        shipment.recipient
                    ),
                    () -> redirect(
                        server,
                        data,
                        shipment
                    ),
                    failed
                );
            },
            failed
        );
    }

    private static void redirect(
        MinecraftServer server,
        GuildData data,
        Shipment shipment
    ) {
        Spot found = BountyDepots.ownedAny(
            server,
            shipment.recipient
        );

        if (found == null) {
            LOADING.remove(shipment);
            tell(
                server,
                shipment,
                shipment.count + " x " + shipment.stack.getHoverName().getString() + " waits for a depot you own."
            );

            return;
        }

        shipment.depot = found;
        data.setDirty();
        insert(
            server,
            data,
            shipment,
            BountyDepots.barrels(
                server,
                found
            )
        );
    }

    private static void insert(
        MinecraftServer server,
        GuildData data,
        Shipment shipment,
        List<Container> barrels
    ) {
        LOADING.remove(shipment);

        int inserted = Depot.insert(
            barrels,
            shipment.stack,
            shipment.count
        );

        if (inserted == 0) {
            return;
        }

        shipment.count -= inserted;

        if (shipment.count <= 0) {
            data.shipments.remove(shipment);
        }

        data.setDirty();
        tell(
            server,
            shipment,
            inserted + " x " + shipment.stack.getHoverName().getString() + " arrived at your depot."
        );
    }

    private static void tell(
        MinecraftServer server,
        Shipment shipment,
        String message
    ) {
        ServerPlayer owner = server.getPlayerList().getPlayer(shipment.recipient);

        if (owner != null) {
            owner.sendSystemMessage(Component.literal(message));
        }
    }
}
