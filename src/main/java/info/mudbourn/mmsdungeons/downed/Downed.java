package info.mudbourn.mmsdungeons.downed;

import java.lang.reflect.Method;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

public final class Downed {

    private static final String HOLDER_CLASS = "goetic.mods.absolutrevive.common.AbsolutReviveDamageModelHolder";
    private static final String MODEL_CLASS = "goetic.mods.absolutrevive.common.damagesystem.PlayerDamageModel";

    private static final @Nullable Method GET_MODEL = method(
        HOLDER_CLASS,
        "absolutrevive$getDamageModelNullable"
    );
    private static final @Nullable Method IS_UNCONSCIOUS = method(
        MODEL_CLASS,
        "isUnconscious"
    );
    private static final @Nullable Method CLEAR_UNCONSCIOUS = method(
        MODEL_CLASS,
        "clearUnconsciousState"
    );

    private Downed() {
    }

    public static boolean isDowned(ServerPlayer player) {
        return model(player) != null;
    }

    public static boolean clear(ServerPlayer player) {
        Object model = model(player);

        if (model == null) {
            return false;
        }

        try {
            CLEAR_UNCONSCIOUS.invoke(model);

            return true;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static @Nullable Object model(ServerPlayer player) {
        if (GET_MODEL == null || IS_UNCONSCIOUS == null || CLEAR_UNCONSCIOUS == null) {
            return null;
        }

        try {
            Object model = GET_MODEL.invoke(player);

            return model != null
                && IS_UNCONSCIOUS.getDeclaringClass().isInstance(model)
                && (Boolean) IS_UNCONSCIOUS.invoke(model) ? model : null;
        } catch (ReflectiveOperationException | ClassCastException e) {
            return null;
        }
    }

    private static @Nullable Method method(
        String owner,
        String name
    ) {
        try {
            return Class.forName(owner).getMethod(name);
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }
}
