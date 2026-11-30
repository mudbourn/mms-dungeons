package info.mudbourn.mmsdungeons.dungeon.rigs;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.JigsawBlockInfo;

// The layout style of a rig, applied as a weight on candidate order.
public enum Archetype {
    HUB,
    GALLERY,
    MAZE;

    public static Archetype of(long seed) {
        return values()[new Random(seed).nextInt(values().length)];
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    // Higher scores come first among candidates of the same coverage.
    public int score(FloorCatalog.Variant variant) {
        boolean hall = FloorPiece.kindOf(variant.id()) == FloorPiece.Kind.HALL;
        List<JigsawBlockInfo> doors = variant.jigsaws().stream().filter(FloorPruner::isDoorway).toList();
        return switch (this) {
            case HUB -> hall && straight(doors) ? 1 : 0;
            case GALLERY -> hall ? length(variant) : 0;
            case MAZE -> doors.size();
        };
    }

    private static boolean straight(List<JigsawBlockInfo> doors) {
        return doors.size() == 2
            && JigsawBlock.getFrontFacing(doors.get(0).state())
                == JigsawBlock.getFrontFacing(doors.get(1).state()).getOpposite();
    }

    private static int length(FloorCatalog.Variant variant) {
        Vec3i size = variant.template().getSize();
        return Math.max(size.getX(), size.getZ());
    }
}
