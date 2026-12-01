package info.mudbourn.mmsdungeons.dungeon.rigs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

// A rotation and mirroring of a rig about its own corner, shifted back so it fills the same footprint.
public record RigTransform(Rotation rotation, Mirror mirror) {

    private static final int LAST = FloorSlots.SIZE - 1;

    // The position turned and mirrored about the rig's corner, before the shift back into the footprint.
    public BlockPos raw(BlockPos pos) {
        return StructureTemplate.transform(pos, mirror, rotation, BlockPos.ZERO);
    }

    // A rig position as an offset from the footprint's minimum corner.
    public BlockPos map(BlockPos pos) {
        BlockPos turned = raw(pos);
        return new BlockPos(turned.getX() + shiftX(), pos.getY(), turned.getZ() + shiftZ());
    }

    public BoundingBox map(BoundingBox box) {
        BlockPos a = map(new BlockPos(box.minX(), box.minY(), box.minZ()));
        BlockPos b = map(new BlockPos(box.maxX(), box.maxY(), box.maxZ()));
        return BoundingBox.fromCorners(a, b);
    }

    public Direction map(Direction facing) {
        BlockPos turned = raw(new BlockPos(facing.getStepX(), 0, facing.getStepZ()));
        return Direction.getApproximateNearest(turned.getX(), 0, turned.getZ());
    }

    private int shiftX() {
        return -Math.min(raw(BlockPos.ZERO).getX(), raw(new BlockPos(LAST, 0, LAST)).getX());
    }

    private int shiftZ() {
        return -Math.min(raw(BlockPos.ZERO).getZ(), raw(new BlockPos(LAST, 0, LAST)).getZ());
    }
}
