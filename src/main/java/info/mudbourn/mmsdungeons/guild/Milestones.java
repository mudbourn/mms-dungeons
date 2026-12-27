package info.mudbourn.mmsdungeons.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class Milestones {

    private static final Trigger TRIGGER = new Trigger();

    private Milestones() {
    }

    public static void register() {
        Registry.register(
            BuiltInRegistries.TRIGGER_TYPES,
            MmsDungeons.id("milestone"),
            TRIGGER
        );

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> deliver(
            server,
            handler.player
        ));
    }

    // Reports //
        static void boardOpened(
            ServerPlayer player,
            Guild guild
        ) {
            if (guild.isPublic) {
                TRIGGER.reach(
                    player,
                    "board"
                );
            }
        }

        static void handedIn(ServerPlayer player) {
            TRIGGER.reach(
                player,
                "hand_in"
            );
        }

        public static void partied(
            MinecraftServer server,
            Collection<UUID> members
        ) {
            members.forEach(member -> report(
                server,
                member,
                "party"
            ));
        }

        public static void casketHome(
            MinecraftServer server,
            UUID carrier
        ) {
            report(
                server,
                carrier,
                "casket_home"
            );
        }

        public static void driftedBody(ServerPlayer player) {
            TRIGGER.reach(
                player,
                "drifted_body"
            );
        }

        public static void expeditionEntered(ServerPlayer player) {
            TRIGGER.reach(
                player,
                "expedition"
            );
        }

        static void joinedGuild(
            ServerPlayer player,
            Guild guild
        ) {
            if (!guild.isPublic) {
                TRIGGER.reach(
                    player,
                    "guild"
                );
            }
        }

        static void payday(
            MinecraftServer server,
            Guild guild,
            Collection<UUID> due
        ) {
            long quota = guild.market.quota;

            if (quota <= 0L) {
                return;
            }

            due.stream()
                .filter(member -> guild.market.state(member).handed() >= quota)
                .forEach(member -> report(
                    server,
                    member,
                    "quota"
                ));
        }

        public static void cleared(
            MinecraftServer server,
            Collection<UUID> members,
            String dungeon,
            String difficulty,
            Identifier boss,
            boolean alone
        ) {
            for (UUID member : members) {
                report(
                    server,
                    member,
                    "clear"
                );

                report(
                    server,
                    member,
                    "clear/" + difficulty
                );

                report(
                    server,
                    member,
                    "dungeon/" + dungeon
                );

                report(
                    server,
                    member,
                    "boss/" + boss
                );

                if (alone) {
                    report(
                        server,
                        member,
                        "clear_alone"
                    );
                }
            }
        }

        public static void ghostHelped(
            MinecraftServer server,
            Collection<UUID> ghosts
        ) {
            ghosts.forEach(ghost -> report(
                server,
                ghost,
                "ghost_help"
            ));
        }

        public static void chainedGodBeaten(
            MinecraftServer server,
            Collection<UUID> players
        ) {
            players.forEach(player -> report(
                server,
                player,
                "chained_god"
            ));
        }
    // END //

    // Delivery //
        private static void report(
            MinecraftServer server,
            UUID id,
            String milestone
        ) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);

            if (player != null) {
                TRIGGER.reach(
                    player,
                    milestone
                );
            } else {
                Pending.get(server).add(
                    id,
                    milestone
                );
            }
        }

        private static void deliver(
            MinecraftServer server,
            ServerPlayer player
        ) {
            Pending.get(server)
                .take(player.getUUID())
                .forEach(milestone -> TRIGGER.reach(
                    player,
                    milestone
                ));
        }
    // END //

    private static final class Trigger extends SimpleCriterionTrigger<Instance> {

        @Override
        public Codec<Instance> codec() {
            return Instance.CODEC;
        }

        private void reach(
            ServerPlayer player,
            String milestone
        ) {
            trigger(
                player,
                instance -> instance.milestone().equals(milestone)
            );
        }
    }

    private record Instance(String milestone) implements SimpleCriterionTrigger.SimpleInstance {

        private static final Codec<Instance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("milestone").forGetter(Instance::milestone)
        ).apply(
            instance,
            Instance::new
        ));

        @Override
        public Optional<Holder<LootItemCondition>> player() {
            return Optional.empty();
        }
    }

    private static final class Pending extends SavedData {

        private static final Codec<Set<String>> NAMES = Codec.STRING.listOf().xmap(
            LinkedHashSet::new,
            List::copyOf
        );

        private static final Codec<Pending> CODEC = Codec.unboundedMap(
            UUIDUtil.STRING_CODEC,
            NAMES
        ).xmap(
            Pending::new,
            data -> data.milestones
        );

        private static final SavedDataType<Pending> TYPE = new SavedDataType<>(
            MmsDungeons.id("pending_milestones"),
            Pending::new,
            CODEC,
            DataFixTypes.LEVEL
        );

        private final Map<UUID, Set<String>> milestones = new HashMap<>();

        private Pending() {
        }

        private Pending(Map<UUID, Set<String>> saved) {
            milestones.putAll(saved);
        }

        private static Pending get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        private void add(
            UUID player,
            String milestone
        ) {
            if (milestones.computeIfAbsent(
                player,
                key -> new LinkedHashSet<>()
            ).add(milestone)) {
                setDirty();
            }
        }

        private Set<String> take(UUID player) {
            Set<String> taken = milestones.remove(player);

            if (taken == null) {
                return Set.of();
            }

            setDirty();

            return taken;
        }
    }
}
