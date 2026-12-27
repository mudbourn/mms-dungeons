package info.mudbourn.mmsdungeons.locator;

import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.dungeonz.init.DimensionInit;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

record LocatorSignal(int chunks, int charges) {

    static @Nullable LocatorSignal of(
        ResourceKey<Level> dimension,
        boolean redstone
    ) {
        FeaturesConfig config = FeaturesConfig.get();
        boolean dungeon = underground(dimension);

        if (!redstone) {
            return dungeon
                ? new LocatorSignal(
                    config.locatorChunks,
                    1
                )
                : null;
        }

        if (dungeon) {
            return null;
        }

        return dimension == Level.OVERWORLD
            ? new LocatorSignal(
                config.redstoneLocatorChunks,
                config.redstoneLocatorCharges
            )
            : new LocatorSignal(
                config.redstoneLocatorWeakChunks,
                config.redstoneLocatorWeakCharges
            );
    }

    static boolean underground(ResourceKey<Level> dimension) {
        return dimension == DungeonDimension.LEVEL
            || isAerialHell(dimension)
            || isExpedition(dimension);
    }

    static boolean isAerialHell(ResourceKey<Level> dimension) {
        return dimension.equals(AerialHellDimensions.AERIAL_HELL_DIMENSION);
    }

    static boolean isExpedition(ResourceKey<Level> dimension) {
        return dimension == DimensionInit.DUNGEON_WORLD;
    }
}
