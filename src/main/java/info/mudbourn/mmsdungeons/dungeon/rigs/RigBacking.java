package info.mudbourn.mmsdungeons.dungeon.rigs;

import com.mojang.serialization.Codec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

// Whether each layer builds from rigs, decided the first time generation asks and kept in the world from then on.
public final class RigBacking extends SavedData {

    public static final Codec<RigBacking> CODEC = Codec.unboundedMap(Codec.STRING, Codec.BOOL)
        .xmap(RigBacking::new, data -> Map.copyOf(data.decided));

    public static final SavedDataType<RigBacking> TYPE = new SavedDataType<>(
        MmsDungeons.id("rig_backing"),
        RigBacking::new,
        CODEC,
        DataFixTypes.LEVEL
    );

    private static volatile RigBacking loaded;

    private final Map<String, Boolean> decided = new ConcurrentHashMap<>();

    public RigBacking() {
    }

    private RigBacking(Map<String, Boolean> decided) {
        this.decided.putAll(decided);
    }

    public static void register() {
        ServerLevelEvents.LOAD.register((server, level) -> {
            if (level.dimension() == Level.OVERWORLD) {
                loaded = server.overworld().getDataStorage().computeIfAbsent(TYPE);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> loaded = null);
    }

    // The layer's saved answer, taken from the catalog and saved when it has none yet.
    public static boolean backed(RigLayer layer) {
        RigBacking data = loaded;
        if (data == null) {
            return !RigCatalog.of(layer).isEmpty();
        }
        Boolean known = data.decided.get(layer.id());
        if (known != null) {
            return known;
        }
        boolean answer = !RigCatalog.of(layer).isEmpty();
        Boolean raced = data.decided.putIfAbsent(layer.id(), answer);
        data.setDirty();
        return raced != null ? raced : answer;
    }

    // Forgets the answers of every layer a Deep Region rebuild regenerates; the Sanctuary keeps its own.
    public static void reset() {
        RigBacking data = loaded;
        if (data == null) {
            return;
        }
        for (RigLayer layer : RigLayer.values()) {
            if (layer != RigLayer.SANCTUARY) {
                data.decided.remove(layer.id());
            }
        }
        data.setDirty();
    }
}
