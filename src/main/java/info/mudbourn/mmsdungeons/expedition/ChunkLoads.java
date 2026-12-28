package info.mudbourn.mmsdungeons.expedition;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

public final class ChunkLoads {

    static final int TICKET_REFRESH_TICKS = 100;
    private static final int TIMEOUT_TICKS = 1200;

    private static final List<Pending> PENDING = new ArrayList<>();

    private ChunkLoads() {
    }

    static void load(
        ServerLevel level,
        BlockPos pos,
        Consumer<Boolean> done
    ) {
        load(
            level,
            List.of(ChunkPos.containing(pos)),
            done
        );
    }

    public static void load(
        ServerLevel level,
        Collection<ChunkPos> chunks,
        Consumer<Boolean> done
    ) {
        Pending pending = new Pending(
            level,
            List.copyOf(chunks),
            done
        );
        ticket(
            level,
            pending.chunks
        );
        PENDING.add(pending);
    }

    static void tick() {
        for (Pending pending : List.copyOf(PENDING)) {
            pending.age++;
            boolean ready = pending.ready();

            if (ready || pending.age >= TIMEOUT_TICKS) {
                PENDING.remove(pending);
                pending.done.accept(ready);
            } else if (pending.age % TICKET_REFRESH_TICKS == 0) {
                ticket(
                    pending.level,
                    pending.chunks
                );
            }
        }
    }

    static void ticket(
        ServerLevel level,
        Collection<ChunkPos> chunks
    ) {
        for (ChunkPos chunk : chunks) {
            level.getChunkSource().addTicketWithRadius(
                TicketType.PORTAL,
                chunk,
                0
            );
        }
    }

    static boolean loaded(
        ServerLevel level,
        ChunkPos chunk
    ) {
        return level.getChunkSource().getChunkNow(
            chunk.x(),
            chunk.z()
        ) != null && level.areEntitiesLoaded(chunk.pack());
    }

    static void clear() {
        PENDING.clear();
    }

    private static final class Pending {

        private final ServerLevel level;
        private final List<ChunkPos> chunks;
        private final Consumer<Boolean> done;
        private int age;

        private Pending(
            ServerLevel level,
            List<ChunkPos> chunks,
            Consumer<Boolean> done
        ) {
            this.level = level;
            this.chunks = chunks;
            this.done = done;
        }

        private boolean ready() {
            return chunks.stream().allMatch(chunk -> loaded(
                level,
                chunk
            ));
        }
    }
}
