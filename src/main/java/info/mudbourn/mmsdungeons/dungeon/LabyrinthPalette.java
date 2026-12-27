package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.dungeon.PaletteFamilies.Family;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.block.Block;

public final class LabyrinthPalette {

    private static final Map<Family, DddMaterial> MATERIALS = new ConcurrentHashMap<>();
    private static final int DEFAULT = 0;
    private static final Map<DddMaterial, DddMaterial> LUSH_MATERIALS = new ConcurrentHashMap<>();

    private LabyrinthPalette() {
    }

    public static DddMaterial material(
        int choice,
        boolean periculum
    ) {
        if (choice == DEFAULT) {
            return periculum ? DddMaterial.DEEPSLATE : DddMaterial.STONE;
        }

        Family family = PaletteFamilies.POOL.get(choice - 1);
        DddMaterial material = MATERIALS.computeIfAbsent(
            family,
            LabyrinthPalette::build
        );
        return family == PaletteFamilies.BY_BIOME.get(PaletteFamilies.LUSH)
            ? LUSH_MATERIALS.computeIfAbsent(
                material,
                plain -> plain.withAccent(LushAccent.INSTANCE)
            )
            : material;
    }

    private static DddMaterial build(Family family) {
        Map<Block, Block> mapping = new HashMap<>();
        for (Map.Entry<Block, PaletteFamilies.Role> source : PaletteFamilies.SOURCES.entrySet()) {
            Block target = family.resolve(source.getValue());
            if (target != null && target != source.getKey()) {
                mapping.put(
                    source.getKey(),
                    target
                );
            }
        }
        return new DddMaterial(mapping);
    }
}
