package info.mudbourn.mmsdungeons.corpse;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;

public final class CorpseEvents {

    public static final Event<Looted> LOOTED = EventFactory.createArrayBacked(
        Looted.class,
        listeners -> (corpse, looter) -> {
            for (Looted listener : listeners) {
                listener.looted(
                    corpse,
                    looter
                );
            }
        }
    );

    private CorpseEvents() {
    }

    public interface Looted {
        void looted(
            CorpseData.Corpse corpse,
            ServerPlayer looter
        );
    }
}
