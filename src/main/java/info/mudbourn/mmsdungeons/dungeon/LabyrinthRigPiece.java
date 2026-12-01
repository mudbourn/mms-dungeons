package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.rigs.RigCatalog;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

// One saved tile of a labyrinth rig, pasted turned and mirrored with the labyrinth's block set and loot.
public final class LabyrinthRigPiece extends StructurePiece {

    public static StructurePieceType TYPE;

    private static final int FLAGS = 18;

    private final Identifier template;
    private final BlockPos anchor;
    private final Rotation rotation;
    private final Mirror mirror;
    private final DddRuin ruin;
    private final int palette;

    public LabyrinthRigPiece(
        Identifier template,
        BlockPos anchor,
        Rotation rotation,
        Mirror mirror,
        DddRuin ruin,
        int palette,
        BoundingBox box
    ) {
        super(TYPE, 0, box);
        this.template = template;
        this.anchor = anchor;
        this.rotation = rotation;
        this.mirror = mirror;
        this.ruin = ruin;
        this.palette = palette;
    }

    public LabyrinthRigPiece(CompoundTag tag) {
        super(TYPE, tag);
        this.template = Identifier.parse(tag.getStringOr("Template", ""));
        this.anchor = new BlockPos(tag.getIntOr("AnchorX", 0), tag.getIntOr("AnchorY", 0), tag.getIntOr("AnchorZ", 0));
        this.rotation = Rotation.valueOf(tag.getStringOr("Rotation", Rotation.NONE.name()));
        this.mirror = Mirror.valueOf(tag.getStringOr("Mirror", Mirror.NONE.name()));
        this.ruin = DddRuin.valueOf(tag.getStringOr("Ruin", DddRuin.LABYRINTH.name()));
        this.palette = tag.getIntOr("Palette", 0);
    }

    public static void register() {
        TYPE = Registry.register(
            BuiltInRegistries.STRUCTURE_PIECE,
            MmsDungeons.id("labyrinth_rig"),
            (StructurePieceType.ContextlessType) LabyrinthRigPiece::new
        );
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Template", this.template.toString());
        tag.putInt("AnchorX", this.anchor.getX());
        tag.putInt("AnchorY", this.anchor.getY());
        tag.putInt("AnchorZ", this.anchor.getZ());
        tag.putString("Rotation", this.rotation.name());
        tag.putString("Mirror", this.mirror.name());
        tag.putString("Ruin", this.ruin.name());
        tag.putInt("Palette", this.palette);
    }

    @Override
    public void postProcess(
        WorldGenLevel level,
        StructureManager structureManager,
        ChunkGenerator generator,
        RandomSource random,
        BoundingBox chunkBB,
        ChunkPos chunkPos,
        BlockPos referencePos
    ) {
        Optional<StructureTemplate> tile = RigCatalog.tile(level.getLevel().getServer().getStructureTemplateManager(), this.template);
        if (tile.isEmpty()) {
            return;
        }
        StructurePlaceSettings settings = new StructurePlaceSettings()
            .setRotation(this.rotation)
            .setMirror(this.mirror)
            .setBoundingBox(chunkBB)
            .setIgnoreEntities(true)
            .setKnownShape(true)
            .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING)
            .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK)
            .addProcessor(JigsawReplacementProcessor.INSTANCE);
        DddPlacement.addProcessors(settings, this.ruin, LabyrinthPalette.material(this.palette, this.ruin.periculum()));
        tile.get().placeInWorld(level, this.anchor, this.anchor, settings, random, FLAGS);
    }
}
