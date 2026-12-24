package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.guild.Guild;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

public final class ExpeditionEvents {

    public static final Event<Finished> FINISHED = EventFactory.createArrayBacked(
        Finished.class,
        listeners -> (guild, dungeon, difficulty, members) -> {
            for (Finished listener : listeners) {
                listener.finished(
                    guild,
                    dungeon,
                    difficulty,
                    members
                );
            }
        }
    );

    private ExpeditionEvents() {
    }

    public interface Finished {
        void finished(
            Guild guild,
            String dungeon,
            String difficulty,
            Set<UUID> members
        );
    }
}
