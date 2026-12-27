package info.mudbourn.mmsdungeons.dungeon;

import java.util.List;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.AlwaysTrueTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.ProcessorRule;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;

public final class DddPlacement {

    private static final StructureProcessor NO_SPAWNERS = new RuleProcessor(List.of(
        new ProcessorRule(
            new BlockMatchTest(Blocks.SPAWNER),
            AlwaysTrueTest.INSTANCE,
            Blocks.VOID_AIR.defaultBlockState()
        )
    ));

    private DddPlacement() {
    }

    public static void addProcessors(
        StructurePlaceSettings settings,
        DddRuin.Level level,
        DddMaterial material
    ) {
        settings.addProcessor(NO_SPAWNERS);
        settings.getProcessors().add(
            0,
            OpenDoorways.INSTANCE
        );

        settings.addProcessor(material);
        if (material.accent() != null) {
            settings.addProcessor(material.accent());
        }

        settings.addProcessor(RuinWeathering.of(level));
        settings.addProcessor(RuinTreasure.of(level));
        if (level.richLoot()) {
            settings.addProcessor(DddLoot.of(level));
        }
        settings.addProcessor(RuinPots.of(level));
        settings.addProcessor(new RemovedBlocks(material));
    }
}
