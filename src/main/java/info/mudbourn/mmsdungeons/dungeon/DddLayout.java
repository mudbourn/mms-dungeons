package info.mudbourn.mmsdungeons.dungeon;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.heightproviders.ConstantHeight;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

public final class DddLayout {

    private static final int JIGSAW_DEPTH = 8;
    private static final int REACH = 64;
    private static final DimensionPadding PADDING = new DimensionPadding(
        10,
        10
    );

    private DddLayout() {
    }

    public static Optional<Structure.GenerationStub> start(
        Structure.GenerationContext context,
        Structure.StructureSettings settings,
        DddRuin.Theme theme,
        int startY,
        int verticalReach
    ) {
        ResourceKey<StructureTemplatePool> key = ResourceKey.create(
            Registries.TEMPLATE_POOL,
            Identifier.fromNamespaceAndPath(
                "ddd",
                "dungeon/minor_" + theme.name().toLowerCase(Locale.ROOT) + "/mains"
            )
        );
        Holder<StructureTemplatePool> pool = context.registryAccess()
            .lookupOrThrow(Registries.TEMPLATE_POOL)
            .getOrThrow(key);
        JigsawStructure jigsaw = new JigsawStructure(
            settings,
            pool,
            Optional.empty(),
            JIGSAW_DEPTH,
            ConstantHeight.of(VerticalAnchor.absolute(startY)),
            false,
            Optional.empty(),
            new JigsawStructure.MaxDistance(
                REACH,
                verticalReach
            ),
            List.of(),
            PADDING,
            LiquidSettings.IGNORE_WATERLOGGING
        );
        return jigsaw.findGenerationPoint(context);
    }
}
