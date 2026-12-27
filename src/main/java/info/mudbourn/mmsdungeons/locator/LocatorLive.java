package info.mudbourn.mmsdungeons.locator;

import info.mudbourn.mmsdungeons.corpse.Corpses;
import info.mudbourn.mmsdungeons.expedition.ExpeditionSignals;
import info.mudbourn.mmsdungeons.party.Parties;
import info.mudbourn.mmsdungeons.party.PartyData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

final class LocatorLive {

    private static final double FOLLOW = 64.0;

    private LocatorLive() {
    }

    static Set<UUID> owners(ServerPlayer player) {
        Set<UUID> owners = new LinkedHashSet<>();
        PartyData.Party party = Parties.data().partyOf(player.getUUID());

        owners.add(player.getUUID());

        if (party != null) {
            owners.addAll(party.members);
        }

        return owners;
    }

    static List<LocatorTarget> signals(ServerPlayer player) {
        List<LocatorTarget> signals = new ArrayList<>();
        Map<UUID, LocatorTarget> fallen = new LinkedHashMap<>();

        if (ExpeditionSignals.bossPos(player) != null) {
            signals.add(LocatorTarget.boss());
        }

        if (!ExpeditionSignals.wayOut(player).isEmpty()) {
            signals.add(LocatorTarget.wayOut());
        }

        for (Corpses.Lying body : bodies(player)) {
            fallen.putIfAbsent(
                body.owner(),
                LocatorTarget.body(
                    body.owner(),
                    body.name()
                )
            );
        }

        fallen.values()
            .stream()
            .sorted(Comparator.comparing(LocatorTarget::name))
            .forEach(signals::add);

        return signals;
    }

    static LocatorSearch.@Nullable Hit nearest(
        ServerPlayer player,
        List<LocatorTarget> targets,
        BlockPos origin
    ) {
        LocatorSearch.Hit best = null;

        for (LocatorTarget target : targets) {
            for (BlockPos pos : places(
                player,
                target
            )) {
                best = LocatorSearch.nearer(
                    best,
                    new LocatorSearch.Hit(
                        pos,
                        target
                    ),
                    origin
                );
            }
        }

        return best;
    }

    // A drifting body settles near the place it was locked at. The lock moves with it.
    static BlockPos follow(
        ServerPlayer player,
        LocatorTarget target,
        BlockPos locked
    ) {
        if (target.kind() != LocatorTarget.Kind.BODY) {
            return locked;
        }

        LocatorSearch.Hit body = nearest(
            player,
            List.of(target),
            locked
        );

        if (body == null) {
            return locked;
        }

        double x = body.pos().getX() - locked.getX();
        double z = body.pos().getZ() - locked.getZ();

        return x * x + z * z <= FOLLOW * FOLLOW ? body.pos() : locked;
    }

    private static List<BlockPos> places(
        ServerPlayer player,
        LocatorTarget target
    ) {
        return switch (target.kind()) {
            case BOSS -> {
                BlockPos boss = ExpeditionSignals.bossPos(player);

                yield boss == null ? List.of() : List.of(boss);
            }
            case EXIT -> ExpeditionSignals.wayOut(player);
            case BODY -> bodies(player)
                .stream()
                .filter(body -> body.owner().equals(target.owner()))
                .map(Corpses.Lying::pos)
                .toList();
            case PRESET, STRUCTURE, BIOME -> List.of();
        };
    }

    private static List<Corpses.Lying> bodies(ServerPlayer player) {
        List<Corpses.Lying> bodies = Corpses.lyingIn(
            player.level().getServer(),
            player.level().dimension(),
            owners(player)
        );

        if (!LocatorSignal.isExpedition(player.level().dimension())) {
            return bodies;
        }

        return bodies.stream()
            .filter(body -> ExpeditionSignals.inPlot(
                player,
                body.pos()
            ))
            .toList();
    }
}
