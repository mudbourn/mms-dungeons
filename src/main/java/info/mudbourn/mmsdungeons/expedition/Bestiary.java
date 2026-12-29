package info.mudbourn.mmsdungeons.expedition;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import info.mudbourn.mmsdungeons.mobs.orpiment.Orpiment;
import info.mudbourn.mmsdungeons.net.BestiaryGroup;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;

final class Bestiary {

    static final String BOSS_TAG = "mms_dungeons.expedition_boss";

    private static final Identifier TAR_CUBE = Orpiment.id("tar_cube");
    private static final int LARGEST_TAR_CUBE_HEALTH = 18;
    private static final int LARGEST_MAGMA_CUBE_HEALTH = 16;
    private static final int LARGEST_MAGMA_CUBE_ARMOR = 12;
    private static final Map<String, List<Identifier>> MOBS = MobSets.bySet();
    private static final Map<Identifier, List<ItemStack>> DROPS = new HashMap<>();

    private Bestiary() {
    }

    static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            meet(
                entity,
                source.getEntity()
            );

            meet(
                source.getEntity(),
                entity
            );

            return true;
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> kill(entity));

        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> DROPS.clear());

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> DROPS.clear());
    }

    // Recording //

        private static void meet(
            Entity victim,
            Entity attacker
        ) {
            if (!(victim instanceof ServerPlayer player)
                || !(attacker instanceof Mob mob)
                || RunScoring.runAt(mob) == null
                || Expeditions.isGhost(player)) {
                return;
            }

            ExpeditionProgress progress = ExpeditionProgress.get(player.level().getServer());
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());

            if (mob.entityTags().contains(BOSS_TAG)) {
                progress.meetBoss(
                    player.getUUID(),
                    id
                );
            } else if (listed(id)) {
                progress.meetMob(
                    player.getUUID(),
                    id
                );
            }
        }

        private static void kill(LivingEntity entity) {
            ExpeditionData.Run run = entity instanceof Mob ? RunScoring.runAt(entity) : null;
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());

            if (run == null
                || !(entity.getKillCredit() instanceof ServerPlayer)
                || entity.entityTags().contains(BOSS_TAG)
                || !listed(id)) {
                return;
            }

            ExpeditionProgress progress = ExpeditionProgress.get(entity.level().getServer());

            for (UUID player : run.inside) {
                if (!run.haunting.isGhost(player)) {
                    progress.killMob(
                        player,
                        id
                    );
                }
            }
        }

        private static boolean listed(Identifier id) {
            return MOBS.values()
                .stream()
                .anyMatch(mobs -> mobs.contains(id));
        }

    // END //

    // Pages //

        static List<BestiaryGroup> pages(ServerPlayer player) {
            List<BestiaryGroup> groups = new ArrayList<>();

            groups.add(new BestiaryGroup(
                BestiaryGroup.BOSSES,
                ExpeditionDraw.bosses()
                    .stream()
                    .map(boss -> boss(
                        player,
                        boss
                    ))
                    .toList()
            ));

            MOBS.forEach((name, mobs) -> groups.add(new BestiaryGroup(
                name,
                mobs.stream()
                    .filter(MobSets::installed)
                    .map(mob -> mob(
                        player,
                        mob
                    ))
                    .toList()
            )));

            return groups;
        }

        private static BestiaryGroup.Entry boss(
            ServerPlayer player,
            Identifier id
        ) {
            ExpeditionProgress progress = ExpeditionProgress.get(player.level().getServer());
            Map<String, ExpeditionProgress.Clears> clears = progress.clears(
                player.getUUID(),
                id
            );
            int beaten = progress.beaten(
                player.getUUID(),
                id
            );

            return entry(
                player,
                id,
                progress.metBoss(
                    player.getUUID(),
                    id
                ),
                beaten,
                beaten > 0,
                Difficulties.ORDER.stream()
                    .filter(clears::containsKey)
                    .map(difficulty -> new BestiaryGroup.Clear(
                        difficulty,
                        clears.get(difficulty).count(),
                        clears.get(difficulty).fastest()
                    ))
                    .toList()
            );
        }

        private static BestiaryGroup.Entry mob(
            ServerPlayer player,
            Identifier id
        ) {
            ExpeditionProgress progress = ExpeditionProgress.get(player.level().getServer());
            int kills = progress.mobKills(
                player.getUUID(),
                id
            );

            return entry(
                player,
                id,
                progress.metMob(
                    player.getUUID(),
                    id
                ),
                kills,
                kills >= BestiaryGroup.KILLS_FOR_DROPS,
                List.of()
            );
        }

        private static BestiaryGroup.Entry entry(
            ServerPlayer player,
            Identifier id,
            boolean met,
            int kills,
            boolean dropsKnown,
            List<BestiaryGroup.Clear> clears
        ) {
            return new BestiaryGroup.Entry(
                id,
                met,
                kills,
                kills == 0 ? 0 : health(id),
                kills == 0 ? 0 : armor(id),
                dropsKnown ? Optional.of(drops(
                    player.level().getServer(),
                    id
                )) : Optional.empty(),
                clears
            );
        }

        private static int health(Identifier id) {
            if (id.equals(TAR_CUBE)) {
                return LARGEST_TAR_CUBE_HEALTH;
            }

            if (id.equals(MobSets.MAGMA_CUBE)) {
                return LARGEST_MAGMA_CUBE_HEALTH;
            }

            return (int) Math.round(attributes(id).getBaseValue(Attributes.MAX_HEALTH));
        }

        private static int armor(Identifier id) {
            if (id.equals(MobSets.MAGMA_CUBE)) {
                return LARGEST_MAGMA_CUBE_ARMOR;
            }

            return (int) Math.round(attributes(id).getBaseValue(Attributes.ARMOR));
        }

        @SuppressWarnings("unchecked")
        private static AttributeSupplier attributes(Identifier id) {
            return DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type(id));
        }

        private static EntityType<?> type(Identifier id) {
            return BuiltInRegistries.ENTITY_TYPE.getValue(id);
        }

    // END //

    // Drops //

        private static List<ItemStack> drops(
            MinecraftServer server,
            Identifier id
        ) {
            return DROPS.computeIfAbsent(
                id,
                mob -> type(mob).getDefaultLootTable()
                    .map(key -> items(
                        server,
                        server.reloadableRegistries().getLootTable(key)
                    ))
                    .orElse(List.of())
            );
        }

        private static List<ItemStack> items(
            MinecraftServer server,
            LootTable table
        ) {
            Set<Identifier> names = new LinkedHashSet<>();

            LootTable.DIRECT_CODEC.encodeStart(
                server.reloadableRegistries().lookup().createSerializationContext(JsonOps.INSTANCE),
                table
            )
                .result()
                .ifPresent(json -> collect(
                    json,
                    names
                ));

            return names.stream()
                .map(BuiltInRegistries.ITEM::getValue)
                .map(ItemStack::new)
                .filter(stack -> !stack.isEmpty())
                .toList();
        }

        private static void collect(
            JsonElement element,
            Set<Identifier> names
        ) {
            if (element.isJsonArray()) {
                element.getAsJsonArray().forEach(each -> collect(
                    each,
                    names
                ));
            }

            if (!(element instanceof JsonObject object)) {
                return;
            }

            boolean item = object.get("type") instanceof JsonPrimitive type
                && type.getAsString().equals("minecraft:item");

            if (item && object.get("name") instanceof JsonPrimitive name) {
                names.add(Identifier.parse(name.getAsString()));
            }

            object.asMap()
                .values()
                .forEach(each -> collect(
                    each,
                    names
                ));
        }

    // END //
}
