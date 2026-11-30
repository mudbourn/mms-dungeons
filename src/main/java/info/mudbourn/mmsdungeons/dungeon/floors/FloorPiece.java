package info.mudbourn.mmsdungeons.dungeon.floors;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

// One placed template.
public record FloorPiece(
    Identifier id,
    Rotation rotation,
    BlockPos pos,
    BoundingBox box,
    Kind kind,
    int parent,
    BlockPos ownDoor,
    BlockPos parentDoor,
    List<StructureTemplate.JigsawBlockInfo> jigsaws
) {

    public enum Kind {
        HALL,
        ROOM,
        COMMON
    }

    public static Kind kindOf(Identifier id) {
        String path = id.getPath();
        if (path.startsWith("dungeon/common/")) {
            return Kind.COMMON;
        }
        return path.contains("/halls") ? Kind.HALL : Kind.ROOM;
    }
}
