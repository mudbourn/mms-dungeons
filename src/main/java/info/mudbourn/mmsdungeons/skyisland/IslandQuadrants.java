package info.mudbourn.mmsdungeons.skyisland;

import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class IslandQuadrants {

    public record Surface(Block top, Block filler) {
    }

    public static final List<Identifier> ALL = List.of(
        Identifier.withDefaultNamespace("desert"),
        Identifier.withDefaultNamespace("badlands"),
        Identifier.withDefaultNamespace("jungle"),
        Identifier.withDefaultNamespace("snowy_plains"),
        Identifier.withDefaultNamespace("ice_spikes"),
        Identifier.withDefaultNamespace("snowy_taiga"),
        Identifier.parse("biomeswevegone:red_rock_valley"),
        Identifier.parse("biomeswevegone:mojave_desert"),
        Identifier.parse("biomeswevegone:tropical_rainforest"),
        Identifier.parse("biomeswevegone:frosted_taiga"),
        Identifier.parse("biomeswevegone:shattered_glacier"),
        Identifier.parse("biomeswevegone:crimson_tundra")
    );

    private static final List<Identifier> VANILLA_HOT = ALL.subList(0, 3);

    private static final List<Identifier> VANILLA_COLD = ALL.subList(3, 6);

    private static final List<Identifier> BWG_HOT = ALL.subList(6, 9);

    private static final List<Identifier> BWG_COLD = ALL.subList(9, 12);

    private static final Map<Identifier, String[]> SURFACES = Map.ofEntries(
        Map.entry(ALL.get(0), new String[] {"minecraft:sand", "minecraft:sandstone"}),
        Map.entry(ALL.get(1), new String[] {"minecraft:red_sand", "minecraft:terracotta"}),
        Map.entry(ALL.get(2), new String[] {"minecraft:grass_block", "minecraft:dirt"}),
        Map.entry(ALL.get(3), new String[] {"minecraft:snow_block", "minecraft:dirt"}),
        Map.entry(ALL.get(4), new String[] {"minecraft:snow_block", "minecraft:packed_ice"}),
        Map.entry(ALL.get(5), new String[] {"minecraft:snow_block", "minecraft:podzol"}),
        Map.entry(ALL.get(6), new String[] {"biomeswevegone:red_rock", "minecraft:red_sandstone"}),
        Map.entry(ALL.get(7), new String[] {"biomeswevegone:cracked_red_sand", "minecraft:red_sandstone"}),
        Map.entry(ALL.get(8), new String[] {"biomeswevegone:lush_grass_block", "biomeswevegone:lush_dirt"}),
        Map.entry(ALL.get(9), new String[] {"minecraft:snow_block", "minecraft:dirt"}),
        Map.entry(ALL.get(10), new String[] {"minecraft:blue_ice", "minecraft:packed_ice"}),
        Map.entry(ALL.get(11), new String[] {"biomeswevegone:peat", "minecraft:dirt"})
    );

    private IslandQuadrants() {
    }

    public static boolean hasBiomesWeveGone() {
        return FabricLoader.getInstance().isModLoaded("biomeswevegone");
    }

    public static int quadrantOf(BlockPos centre, int blockX, int blockZ) {
        boolean east = blockX >= centre.getX();

        boolean south = blockZ >= centre.getZ();

        if (east) {
            return south ? 1 : 0;
        }

        return south ? 2 : 3;
    }

    public static Identifier biome(long seed, BlockPos centre, int quadrant) {
        List<Identifier> pool = switch (quadrant) {
            case 0 -> VANILLA_HOT;
            case 1 -> hasBiomesWeveGone() ? BWG_COLD : VANILLA_COLD;
            case 2 -> hasBiomesWeveGone() ? BWG_HOT : VANILLA_HOT;
            default -> VANILLA_COLD;
        };

        long mixed = seed * 31 + centre.getX() * 7919L + centre.getZ() * 104729L + quadrant * 15485863L;

        return pool.get((int) Math.floorMod(mixed ^ (mixed >>> 29), (long) pool.size()));
    }

    public static Surface surface(Identifier biome) {
        String[] ids = SURFACES.getOrDefault(biome, new String[] {"minecraft:grass_block", "minecraft:dirt"});

        return new Surface(block(ids[0], Blocks.GRASS_BLOCK), block(ids[1], Blocks.DIRT));
    }

    private static Block block(String id, Block fallback) {
        return BuiltInRegistries.BLOCK.getOptional(Identifier.parse(id)).orElse(fallback);
    }
}
