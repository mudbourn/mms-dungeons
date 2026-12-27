package info.mudbourn.mmsdungeons.ghost;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.phys.Vec3;

public final class Haunting {

    public record Ghost(
        Vec3 pos,
        float yaw,
        float pitch,
        long readyAt
    ) {

        private static final Codec<Ghost> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Vec3.CODEC.fieldOf("pos").forGetter(Ghost::pos),
            Codec.FLOAT.fieldOf("yaw").forGetter(Ghost::yaw),
            Codec.FLOAT.fieldOf("pitch").forGetter(Ghost::pitch),
            Codec.LONG.fieldOf("ready_at").forGetter(Ghost::readyAt)
        ).apply(
            instance,
            Ghost::new
        ));
    }

    public record Light(
        BlockPos pos,
        long expires
    ) {

        private static final Codec<Light> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(Light::pos),
            Codec.LONG.fieldOf("expires").forGetter(Light::expires)
        ).apply(
            instance,
            Light::new
        ));
    }

    public static final Codec<Haunting> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.unboundedMap(
            UUIDUtil.STRING_CODEC,
            Ghost.CODEC
        ).fieldOf("ghosts").forGetter(haunting -> haunting.ghosts),
        Codec.unboundedMap(
            UUIDUtil.STRING_CODEC,
            Codec.LONG
        ).fieldOf("last_seen").forGetter(haunting -> haunting.lastSeen),
        Codec.LONG.fieldOf("last_moved").forGetter(haunting -> haunting.lastMoved),
        UUIDUtil.CODEC.listOf().fieldOf("helpers").forGetter(haunting -> List.copyOf(haunting.helpers)),
        Light.CODEC.listOf().fieldOf("lights").forGetter(haunting -> haunting.lights)
    ).apply(
        instance,
        Haunting::new
    ));

    private final Map<UUID, Ghost> ghosts = new LinkedHashMap<>();
    private final Map<UUID, Long> lastSeen = new LinkedHashMap<>();
    private final Set<UUID> helpers = new LinkedHashSet<>();
    private final List<Light> lights = new ArrayList<>();
    private long lastMoved;

    public Haunting() {
    }

    private Haunting(
        Map<UUID, Ghost> ghosts,
        Map<UUID, Long> lastSeen,
        long lastMoved,
        List<UUID> helpers,
        List<Light> lights
    ) {
        this.ghosts.putAll(ghosts);
        this.lastSeen.putAll(lastSeen);
        this.lastMoved = lastMoved;
        this.helpers.addAll(helpers);
        this.lights.addAll(lights);
    }

    public boolean isGhost(UUID player) {
        return ghosts.containsKey(player);
    }

    public Set<UUID> ghosts() {
        return new LinkedHashSet<>(ghosts.keySet());
    }

    public Ghost ghost(UUID player) {
        return ghosts.get(player);
    }

    public void add(
        UUID player,
        Vec3 pos,
        float yaw,
        float pitch,
        long now
    ) {
        ghosts.put(
            player,
            new Ghost(
                pos,
                yaw,
                pitch,
                now
            )
        );
        lastSeen.remove(player);
        lastMoved = now;
    }

    public void forget(UUID player) {
        ghosts.remove(player);
        lastSeen.remove(player);
    }

    void spend(
        UUID player,
        long readyAt
    ) {
        Ghost ghost = ghosts.get(player);

        ghosts.put(
            player,
            new Ghost(
                ghost.pos(),
                ghost.yaw(),
                ghost.pitch(),
                readyAt
            )
        );
        helpers.add(player);
    }

    public Set<UUID> helpers() {
        return new LinkedHashSet<>(helpers);
    }

    public void seen(
        UUID player,
        long now
    ) {
        lastSeen.put(
            player,
            now
        );
    }

    public long lastSeen(
        UUID player,
        long now
    ) {
        return lastSeen.computeIfAbsent(
            player,
            id -> now
        );
    }

    public long lastMoved() {
        return lastMoved;
    }

    void moved(long now) {
        lastMoved = now;
    }

    List<Light> lights() {
        return List.copyOf(lights);
    }

    void light(Light light) {
        lights.add(light);
    }

    void douse(Light light) {
        lights.remove(light);
    }
}
