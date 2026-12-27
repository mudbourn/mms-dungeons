package info.mudbourn.mmsdungeons.aerialhell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

final class RegrowthData extends SavedData {

    private static final Codec<RegrowthData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.LONG.fieldOf("due").forGetter(data -> data.due),
        Codec.INT.fieldOf("generation").forGetter(data -> data.generation),
        Codec.LONG.fieldOf("seed").forGetter(data -> data.seed),
        Codec.BOOL.fieldOf("deleting").forGetter(data -> data.deleting),
        Codec.BOOL.fieldOf("cleanup").forGetter(data -> data.cleanup),
        UUIDUtil.CODEC.listOf().fieldOf("seen").forGetter(data -> List.copyOf(data.seen))
    ).apply(
        instance,
        RegrowthData::new
    ));

    private static final SavedDataType<RegrowthData> TYPE = new SavedDataType<>(
        MmsDungeons.id("aerial_regrowth"),
        RegrowthData::new,
        CODEC,
        DataFixTypes.LEVEL
    );

    private final Set<UUID> seen = new HashSet<>();
    private long due;
    private int generation;
    private long seed;
    private boolean deleting;
    private boolean cleanup;

    private RegrowthData() {
    }

    private RegrowthData(
        long due,
        int generation,
        long seed,
        boolean deleting,
        boolean cleanup,
        List<UUID> seen
    ) {
        this.due = due;
        this.generation = generation;
        this.seed = seed;
        this.deleting = deleting;
        this.cleanup = cleanup;
        this.seen.addAll(seen);
    }

    static RegrowthData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    long due() {
        return due;
    }

    void setDue(long time) {
        due = time;
        setDirty();
    }

    int generation() {
        return generation;
    }

    long seed() {
        return seed;
    }

    boolean deleting() {
        return deleting;
    }

    void setDeleting(boolean value) {
        deleting = value;
        setDirty();
    }

    void regrown(
        long newSeed,
        long nextDue
    ) {
        generation++;
        seed = newSeed;
        due = nextDue;
        deleting = false;
        cleanup = true;
        seen.clear();
        setDirty();
    }

    boolean cleanup() {
        return cleanup;
    }

    void cleaned() {
        cleanup = false;
        setDirty();
    }

    boolean seen(UUID player) {
        return seen.contains(player);
    }

    void see(UUID player) {
        if (seen.add(player)) {
            setDirty();
        }
    }
}
