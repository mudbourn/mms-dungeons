package info.mudbourn.mmsdungeons.locator;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.AerialPortalRoom;
import info.mudbourn.mmsdungeons.dungeon.DddEntranceTunnel;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.dungeon.LabyrinthStairs;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

// Registers the two locator items and lists what they can find.
public final class Locators {

    public static final List<LocatorTarget> TARGETS = List.of(
        LocatorTarget.presetStructure("labyrinth"),
        LocatorTarget.presetPiece("labyrinth_stairwell", "labyrinth", piece -> piece instanceof LabyrinthStairs),
        LocatorTarget.presetPiece("labyrinth_corridor", "labyrinth", piece -> piece instanceof DddEntranceTunnel),
        LocatorTarget.presetPiece("aerial_portal_room", "labyrinth", AerialPortalRoom::isRoom),
        LocatorTarget.presetStructure("kobold_den"),
        LocatorTarget.presetStructure("orpiment_catacombs"),
        LocatorTarget.presetStructure("orpiment_arid_sanctum"),
        LocatorTarget.presetStructure("abandoned_portal"),
        LocatorTarget.presetBiome("magnetic_caves"),
        LocatorTarget.presetBiome("primordial_caves"),
        LocatorTarget.presetBiome("toxic_caves"),
        LocatorTarget.presetBiome("abyssal_chasm"),
        LocatorTarget.presetBiome("forlorn_hollows"),
        LocatorTarget.presetBiome("candy_cavity"));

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
        LocatorTarget.presetStructure("ruined_portal"));

    public static final List<LocatorTarget> NETHER_TARGETS = List.of(
        LocatorTarget.presetStructure("nether_fortress"),
        LocatorTarget.presetStructure("bastion_remnant"));

    public static final List<LocatorTarget> END_TARGETS = List.of(
        LocatorTarget.presetStructure("end_city"));

    public static final Map<ResourceKey<Level>, List<LocatorTarget>> WORLD_TARGETS = Map.of(
        Level.OVERWORLD, OVERWORLD_TARGETS,
        Level.NETHER, NETHER_TARGETS,
        Level.END, END_TARGETS);

    public static Item LOCATOR;
    public static Item REDSTONE_LOCATOR;
    public static final int MAX_CHARGES = 16;

    public static boolean isLocator(ItemStack stack) {
        return stack.is(LOCATOR) || stack.is(REDSTONE_LOCATOR);
    }

    public static boolean validIn(ResourceKey<Level> dimension, LocatorTarget target) {
        List<LocatorTarget> world = WORLD_TARGETS.get(dimension);
        boolean isWorld = false;
        for (List<LocatorTarget> list : WORLD_TARGETS.values()) {
            isWorld |= list.stream().anyMatch(entry -> entry.id().equals(target.id()));
        }
        if (dimension == DungeonDimension.LEVEL) {
            return !isWorld;
        }
        return world != null && world.stream().anyMatch(entry -> entry.id().equals(target.id()));
    }

    public static LocatorTarget preset(Identifier id) {
        for (LocatorTarget target : TARGETS) {
            if (target.id().equals(id)) {
                return target;
            }
        }
        for (List<LocatorTarget> list : WORLD_TARGETS.values()) {
            for (LocatorTarget target : list) {
                if (target.id().equals(id)) {
                    return target;
                }
            }
        }
        return null;
    }

    private Locators() {
    }

    public static void register() {
        Identifier id = MmsDungeons.id("locator");
        ResourceKey<Item> key = ResourceKey.create(BuiltInRegistries.ITEM.key(), id);
        LOCATOR = Registry.register(
            BuiltInRegistries.ITEM,
            id,
            new LocatorItem(
                new Item.Properties()
                    .stacksTo(1)
                    .durability(64)
                    .repairable(Items.COPPER_INGOT)
                    .setId(key),
                false));
        Identifier redstoneId = MmsDungeons.id("redstone_locator");
        ResourceKey<Item> redstoneKey = ResourceKey.create(BuiltInRegistries.ITEM.key(), redstoneId);
        REDSTONE_LOCATOR = Registry.register(
            BuiltInRegistries.ITEM,
            redstoneId,
            new LocatorItem(
                new Item.Properties()
                    .stacksTo(1)
                    .setId(redstoneKey),
                true));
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
