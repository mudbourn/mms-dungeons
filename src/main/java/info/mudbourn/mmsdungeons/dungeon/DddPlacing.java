package info.mudbourn.mmsdungeons.dungeon;

import java.util.List;
import org.jspecify.annotations.Nullable;

// The layers of the structure start being placed on this thread, each with its block set, so a piece takes the processors of the layer it sits in.
public final class DddPlacing {

    private static final ThreadLocal<List<Layer>> CURRENT = new ThreadLocal<>();

    private DddPlacing() {
    }

    // One layer of the start being placed and the block set it is built in.
    public record Layer(DddRuin.Level level, DddMaterial material) {
    }

    // The layer a height belongs to: the highest layer whose band starts at or under it, or the last layer below every band.
    public static @Nullable Layer layerAt(int y) {
        List<Layer> layers = CURRENT.get();
        if (layers == null) {
            return null;
        }
        for (Layer layer : layers) {
            if (y >= layer.level().minY()) {
                return layer;
            }
        }
        return layers.get(layers.size() - 1);
    }

    // Sets the layers of the start being placed, listed top to bottom, or clears them with null.
    public static void set(@Nullable List<Layer> layers) {
        if (layers == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(layers);
        }
    }
}
