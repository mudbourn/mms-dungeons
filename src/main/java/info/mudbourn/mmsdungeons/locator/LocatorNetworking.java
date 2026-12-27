package info.mudbourn.mmsdungeons.locator;

import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import info.mudbourn.mmsdungeons.net.CycleLocatorPayload;
import info.mudbourn.mmsdungeons.net.LocatorPick;
import info.mudbourn.mmsdungeons.net.LocatorPoi;
import info.mudbourn.mmsdungeons.net.OpenTuningPayload;
import info.mudbourn.mmsdungeons.net.TuneLocatorPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;

final class LocatorNetworking {

    private LocatorNetworking() {
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(OpenTuningPayload.TYPE, OpenTuningPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(TuneLocatorPayload.TYPE, TuneLocatorPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CycleLocatorPayload.TYPE, CycleLocatorPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TuneLocatorPayload.TYPE, (payload, context) ->
            context.server().execute(() -> {
                if (!Ghosts.isGhost(context.player())) {
                    tune(
                        context.player(),
                        payload
                    );
                }
            }));
        ServerPlayNetworking.registerGlobalReceiver(CycleLocatorPayload.TYPE, (payload, context) ->
            context.server().execute(() -> {
                if (!Ghosts.isGhost(context.player())) {
                    LocatorItem.cycle(context.player());
                }
            }));
    }

    static void open(ServerPlayer player) {
        ItemStack stack = held(player);
        List<LocatorPick> picks = new ArrayList<>();

        if (stack != null) {
            for (LocatorTarget target : LocatorItem.selection(stack)) {
                picks.add(new LocatorPick(
                    target.kind(),
                    target.id()
                ));
            }
        }

        boolean redstone = stack != null && LocatorItem.isRedstone(stack);

        ServerPlayNetworking.send(
            player,
            redstone ? worldList(player, picks) : dungeonList(player, picks)
        );
    }

    private static OpenTuningPayload worldList(
        ServerPlayer player,
        List<LocatorPick> picks
    ) {
        ServerLevel level = LocatorSignal.underground(player.level().dimension())
            ? player.level().getServer().overworld()
            : player.level();
        List<LocatorPoi> world = new ArrayList<>();

        for (LocatorTarget target : Locators.presets(level)) {
            world.add(poi(
                target,
                LocatorRegions.ALL
            ));
        }

        return new OpenTuningPayload(
            world,
            List.of(),
            List.of(),
            picks,
            0,
            false
        );
    }

    private static OpenTuningPayload dungeonList(
        ServerPlayer player,
        List<LocatorPick> picks
    ) {
        ResourceKey<Level> dimension = player.level().dimension();
        List<LocatorPoi> presets = new ArrayList<>();

        if (LocatorSignal.isExpedition(dimension)) {
            addSignals(
                player,
                presets
            );

            return new OpenTuningPayload(
                presets,
                List.of(),
                List.of(),
                picks,
                0,
                false
            );
        }

        boolean aerial = LocatorSignal.isAerialHell(dimension);
        ServerLevel cavern = player.level().getServer().getLevel(DungeonDimension.LEVEL);
        ServerLevel level = aerial || cavern == null ? player.level() : cavern;
        List<Holder<Biome>> biomes = new ArrayList<>(level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes());
        Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);

        for (LocatorTarget target : Locators.presets(level)) {
            presets.add(poi(
                target,
                aerial ? LocatorRegions.ALL : LocatorRegions.mask(level, target)
            ));
        }

        if (LocatorSignal.underground(dimension)) {
            addSignals(
                player,
                presets
            );
        }

        List<LocatorPoi> structures = new ArrayList<>();

        for (Holder.Reference<Structure> holder : registry.listElements().toList()) {
            if (biomes.stream().anyMatch(biome -> holder.value().biomes().contains(biome))) {
                structures.add(new LocatorPoi(
                    LocatorTarget.Kind.STRUCTURE,
                    holder.key().identifier(),
                    aerial ? LocatorRegions.ALL : LocatorRegions.structure(level, holder),
                    ""
                ));
            }
        }

        List<LocatorPoi> biomeEntries = new ArrayList<>();

        for (Holder<Biome> biome : biomes) {
            biome.unwrapKey().ifPresent(key -> biomeEntries.add(new LocatorPoi(
                LocatorTarget.Kind.BIOME,
                key.identifier(),
                aerial ? LocatorRegions.ALL : LocatorRegions.biome(level, biome),
                ""
            )));
        }

        structures.sort(Comparator.comparing(LocatorPoi::id));
        biomeEntries.sort(Comparator.comparing(LocatorPoi::id));

        return new OpenTuningPayload(
            presets,
            structures,
            biomeEntries,
            picks,
            LocatorRegions.current(player),
            !aerial
        );
    }

    private static void addSignals(
        ServerPlayer player,
        List<LocatorPoi> presets
    ) {
        for (LocatorTarget target : LocatorLive.signals(player)) {
            presets.add(poi(
                target,
                LocatorRegions.ALL
            ));
        }
    }

    private static LocatorPoi poi(
        LocatorTarget target,
        int regions
    ) {
        return new LocatorPoi(
            target.kind(),
            target.id(),
            regions,
            target.name()
        );
    }

    private static void tune(ServerPlayer player, TuneLocatorPayload payload) {
        ItemStack stack = held(player);
        if (stack == null) {
            return;
        }
        Set<LocatorPick> accepted = new LinkedHashSet<>();
        for (LocatorPick pick : payload.picks()) {
            if (accepted.size() < LocatorPick.MAX && exists(player, pick)) {
                accepted.add(pick);
            }
        }
        List<LocatorTarget> targets = new ArrayList<>();
        Set<LocatorPick> current = new HashSet<>();
        for (LocatorTarget target : LocatorItem.selection(stack)) {
            current.add(new LocatorPick(target.kind(), target.id()));
        }
        if (accepted.equals(current)) {
            return;
        }
        for (LocatorPick pick : accepted) {
            targets.add(LocatorTarget.single(pick.kind(), pick.id()));
        }
        LocatorItem.select(player, stack, targets);
        Component message = switch (targets.size()) {
            case 0 -> Component.translatable("locator.mms_dungeons.no_target");
            case 1 -> Component.translatable("locator.mms_dungeons.selected", targets.get(0).label());
            default -> Component.translatable("locator.mms_dungeons.selected_many", targets.size());
        };
        player.sendSystemMessage(message, true);
    }

    private static boolean exists(ServerPlayer player, LocatorPick pick) {
        return switch (pick.kind()) {
            case PRESET -> Locators.preset(pick.id()) != null;
            case STRUCTURE -> player.level().registryAccess().lookupOrThrow(Registries.STRUCTURE).containsKey(pick.id());
            case BIOME -> player.level().registryAccess().lookupOrThrow(Registries.BIOME).containsKey(pick.id());
            case BOSS -> pick.id().equals(LocatorTarget.boss().id());
            case EXIT -> pick.id().equals(LocatorTarget.wayOut().id());
            case BODY -> LocatorTarget.ownerOf(pick.id()) != null
                && LocatorLive.owners(player).contains(LocatorTarget.ownerOf(pick.id()));
        };
    }

    private static ItemStack held(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (Locators.isLocator(stack)) {
                return stack;
            }
        }
        return null;
    }
}
