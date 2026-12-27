package info.mudbourn.mmsdungeons.locator;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;

public final class Locators {

    public static final List<LocatorTarget> TARGETS = List.of(
        LocatorTarget.presetStructure("kobold_den"),
        LocatorTarget.presetStructure("orpiment_catacombs"),
        LocatorTarget.presetStructure("orpiment_arid_sanctum"),
        LocatorTarget.presetStructure("abandoned_portal"),
        LocatorTarget.presetBiome("magnetic_caves"),
        LocatorTarget.presetBiome("primordial_caves"),
        LocatorTarget.presetBiome("toxic_caves"),
        LocatorTarget.presetBiome("abyssal_chasm"),
        LocatorTarget.presetBiome("forlorn_hollows"),
        LocatorTarget.presetBiome("candy_cavity")
    );

    public static final List<LocatorTarget> AERIAL_TARGETS = List.of(
        LocatorTarget.presetStructure("golden_nether_prison")
    );

    public static final List<LocatorTarget> OVERWORLD_TARGETS = List.of(
        LocatorTarget.presetStructure("village"),
        LocatorTarget.presetStructure("ancient_city"),
        LocatorTarget.presetStructure("trial_chambers"),
        LocatorTarget.presetStructure("woodland_mansion"),
        LocatorTarget.presetStructure("ocean_monument"),
        LocatorTarget.presetStructure("stronghold"),
        LocatorTarget.presetStructure("pillager_outpost"),
        LocatorTarget.presetStructure("desert_pyramid"),
        LocatorTarget.presetStructure("jungle_pyramid"),
        LocatorTarget.presetStructure("swamp_hut"),
        LocatorTarget.presetStructure("igloo"),
        LocatorTarget.presetStructure("mineshaft"),
        LocatorTarget.presetStructure("shipwreck"),
        LocatorTarget.presetStructure("ocean_ruin"),
        LocatorTarget.presetStructure("ruined_portal")
    );

    public static final List<LocatorTarget> NETHER_TARGETS = List.of(
        LocatorTarget.presetStructure("nether_fortress"),
        LocatorTarget.presetStructure("bastion_remnant")
    );

    public static final List<LocatorTarget> END_TARGETS = List.of(
        LocatorTarget.presetStructure("end_city")
    );

    public static final Map<ResourceKey<Level>, List<LocatorTarget>> WORLD_TARGETS = Map.of(
        Level.OVERWORLD,
        OVERWORLD_TARGETS,
        Level.NETHER,
        NETHER_TARGETS,
        Level.END,
        END_TARGETS
    );

    public static Item LOCATOR;
    public static Item REDSTONE_LOCATOR;
    public static final int MAX_CHARGES = 16;

    public static boolean isLocator(ItemStack stack) {
        return stack.is(LOCATOR) || stack.is(REDSTONE_LOCATOR);
    }

    static List<LocatorTarget> presets(ServerLevel level) {
        ResourceKey<Level> dimension = level.dimension();

        if (dimension == DungeonDimension.LEVEL) {
            return TARGETS;
        }

        if (LocatorSignal.isAerialHell(dimension)) {
            return AERIAL_TARGETS;
        }

        if (LocatorSignal.isExpedition(dimension)) {
            return List.of();
        }

        List<LocatorTarget> known = WORLD_TARGETS.get(dimension);

        return known != null
            ? known
            : Stream.of(
                    OVERWORLD_TARGETS,
                    NETHER_TARGETS,
                    END_TARGETS
                )
                .flatMap(List::stream)
                .filter(target -> generates(
                    level,
                    target
                ))
                .toList();
    }

    static boolean validIn(
        ServerLevel level,
        LocatorTarget target
    ) {
        ResourceKey<Level> dimension = level.dimension();
        boolean open = dimension == DungeonDimension.LEVEL || LocatorSignal.isAerialHell(dimension);

        return switch (target.kind()) {
            case PRESET -> presets(level)
                .stream()
                .anyMatch(entry -> entry.id().equals(target.id()));
            case STRUCTURE, BIOME -> open && generates(
                level,
                target
            );
            case BOSS, EXIT -> LocatorSignal.isExpedition(dimension);
            case BODY -> LocatorSignal.underground(dimension);
        };
    }

    private static boolean generates(
        ServerLevel level,
        LocatorTarget target
    ) {
        var biomes = level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();

        if (target.biome() != null) {
            return biomes.stream().anyMatch(biome -> biome.is(target.biome()));
        }

        Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        Stream<Holder<Structure>> structures = target.structures() != null
            ? registry.get(target.structures()).stream().flatMap(HolderSet::stream)
            : registry.get(target.structure()).stream().map(holder -> holder);

        return structures.anyMatch(structure -> biomes.stream().anyMatch(
            (Holder<Biome> biome) -> structure.value().biomes().contains(biome)
        ));
    }

    public static LocatorTarget preset(Identifier id) {
        return Stream.of(
                TARGETS,
                AERIAL_TARGETS,
                OVERWORLD_TARGETS,
                NETHER_TARGETS,
                END_TARGETS
            )
            .flatMap(List::stream)
            .filter(target -> target.id().equals(id))
            .findFirst()
            .orElse(null);
    }

    private Locators() {
    }

    public static void register() {
        Identifier id = MmsDungeons.id("locator");
        ResourceKey<Item> key = ResourceKey.create(
            BuiltInRegistries.ITEM.key(),
            id
        );

        LOCATOR = Registry.register(
            BuiltInRegistries.ITEM,
            id,
            new LocatorItem(
                new Item.Properties()
                    .stacksTo(1)
                    .durability(64)
                    .repairable(Items.COPPER_INGOT)
                    .setId(key),
                false
            )
        );

        Identifier redstoneId = MmsDungeons.id("redstone_locator");
        ResourceKey<Item> redstoneKey = ResourceKey.create(
            BuiltInRegistries.ITEM.key(),
            redstoneId
        );

        REDSTONE_LOCATOR = Registry.register(
            BuiltInRegistries.ITEM,
            redstoneId,
            new LocatorItem(
                new Item.Properties()
                    .stacksTo(1)
                    .setId(redstoneKey),
                true
            )
        );

        LocatorSounds.register();
        LocatorSessions.register();
        LocatorRegions.register();
        LocatorNetworking.register();
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
            .register(output -> {
                output.accept(LOCATOR);
                output.accept(REDSTONE_LOCATOR);
            });
    }
}
