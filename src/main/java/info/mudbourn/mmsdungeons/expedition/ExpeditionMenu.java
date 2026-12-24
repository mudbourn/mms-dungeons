package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.dungeon.DungeonBlocks;
import info.mudbourn.mmsdungeons.guild.Guild;
import info.mudbourn.mmsdungeons.guild.GuildPortals;
import info.mudbourn.mmsdungeons.guild.Guilds;
import info.mudbourn.mmsdungeons.net.ExpeditionActionPayload;
import info.mudbourn.mmsdungeons.net.ExpeditionMenuPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.dungeonz.DungeonzMain;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.util.DungeonHelper;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;

public final class ExpeditionMenu {

    private static final Map<UUID, GlobalPos> OPEN = new HashMap<>();
    private static final Map<String, Map<String, List<ItemStack>>> LOOT = new HashMap<>();

    private ExpeditionMenu() {
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(
            ExpeditionMenuPayload.TYPE,
            ExpeditionMenuPayload.CODEC
        );

        PayloadTypeRegistry.serverboundPlay().register(
            ExpeditionActionPayload.TYPE,
            ExpeditionActionPayload.CODEC
        );

        ServerPlayNetworking.registerGlobalReceiver(
            ExpeditionActionPayload.TYPE,
            (payload, context) -> act(
                context.player(),
                payload
            )
        );

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> OPEN.remove(handler.player.getUUID()));

        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> LOOT.clear());

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            OPEN.clear();

            LOOT.clear();
        });
    }

    public static void open(
        ServerPlayer player,
        BlockPos anchor
    ) {
        GlobalPos portal = GlobalPos.of(
            player.level().dimension(),
            anchor
        );

        OPEN.put(
            player.getUUID(),
            portal
        );

        send(
            player,
            portal,
            true,
            Optional.empty()
        );
    }

    static boolean touchingPortal(ServerPlayer player) {
        ServerLevel level = player.level();

        return BlockPos.betweenClosedStream(player.getBoundingBox())
            .anyMatch(pos -> isPortal(
                level,
                pos
            ));
    }

    private static boolean isPortal(
        ServerLevel level,
        BlockPos pos
    ) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(
            SectionPos.blockToSectionCoord(pos.getX()),
            SectionPos.blockToSectionCoord(pos.getZ())
        );

        return chunk != null && chunk.getBlockState(pos).is(DungeonBlocks.DUNGEON_PORTAL);
    }

    private static void act(
        ServerPlayer player,
        ExpeditionActionPayload payload
    ) {
        GlobalPos portal = OPEN.get(player.getUUID());

        if (portal == null || Expeditions.data() == null || !Expeditions.nearPortal(
            player,
            portal
        ) || !isPortal(
            player.level(),
            portal.pos()
        )) {
            return;
        }

        Guild guild = GuildPortals.ownerOf(portal);

        if (guild == null) {
            return;
        }

        Component problem = Expeditions.memberProblem(
            player,
            portal
        );

        if (problem == null) {
            problem = perform(
                player,
                portal,
                guild,
                payload
            );
        }

        if (payload.action() == ExpeditionActionPayload.Action.CAVERNS && problem == null) {
            return;
        }

        send(
            player,
            portal,
            false,
            Optional.ofNullable(problem)
        );
    }

    private static Component perform(
        ServerPlayer player,
        GlobalPos portal,
        Guild guild,
        ExpeditionActionPayload payload
    ) {
        if (payload.action() == ExpeditionActionPayload.Action.CAVERNS) {
            if (!touchingPortal(player)) {
                return Expeditions.text("problem.not_in_portal");
            }

            Expeditions.bindForCaverns(player);

            return null;
        }

        if (payload.action() == ExpeditionActionPayload.Action.JOIN) {
            return Expeditions.join(
                player,
                portal,
                guild
            );
        }

        Dungeon dungeon = Dungeon.getDungeon(payload.dungeon());

        if (dungeon == null || !dungeon.getDifficultyList().contains(payload.difficulty())) {
            return Expeditions.text("problem.failed");
        }

        return Expeditions.start(
            player,
            portal,
            guild,
            dungeon,
            payload.difficulty()
        );
    }

    private static void send(
        ServerPlayer player,
        GlobalPos portal,
        boolean open,
        Optional<Component> notice
    ) {
        Guild guild = GuildPortals.ownerOf(portal);
        ExpeditionData.Run run = Expeditions.data().run(guild.id);
        Optional<ExpeditionMenuPayload.Running> running = run != null && Expeditions.sharesParty(
            player,
            run
        )
            ? Optional.of(new ExpeditionMenuPayload.Running(
                run.dungeon,
                run.difficulty,
                Optional.ofNullable(Expeditions.joinProblem(
                    player,
                    portal,
                    guild
                ))
            ))
            : Optional.empty();
        Optional<Component> status = notice;

        if (status.isEmpty() && Expeditions.preparing(guild)) {
            status = Optional.of(Expeditions.text("problem.preparing"));
        } else if (status.isEmpty() && run != null && running.isEmpty()) {
            status = Optional.of(Expeditions.text("problem.in_use"));
        }

        ServerPlayNetworking.send(
            player,
            new ExpeditionMenuPayload(
                open,
                status,
                running,
                DungeonzMain.DUNGEONS.stream()
                    .map(dungeon -> entry(
                        player,
                        portal,
                        guild,
                        dungeon
                    ))
                    .toList()
            )
        );
    }

    private static ExpeditionMenuPayload.Entry entry(
        ServerPlayer player,
        GlobalPos portal,
        Guild guild,
        Dungeon dungeon
    ) {
        return new ExpeditionMenuPayload.Entry(
            dungeon.getDungeonTypeId(),
            Expeditions.minGroupSize(dungeon),
            dungeon.getMaxGroupSize(),
            Expeditions.cooldownSeconds(
                player.level().getServer(),
                guild,
                dungeon.getDungeonTypeId()
            ),
            dungeon.getDifficultyList()
                .stream()
                .map(difficulty -> difficulty(
                    player,
                    portal,
                    guild,
                    dungeon,
                    difficulty
                ))
                .toList()
        );
    }

    private static ExpeditionMenuPayload.Difficulty difficulty(
        ServerPlayer player,
        GlobalPos portal,
        Guild guild,
        Dungeon dungeon,
        String difficulty
    ) {
        List<ExpeditionMenuPayload.Required> required = Expeditions.required(
            dungeon,
            difficulty
        )
            .stream()
            .map(stack -> new ExpeditionMenuPayload.Required(
                stack,
                count(
                    player,
                    stack
                )
            ))
            .toList();

        return new ExpeditionMenuPayload.Difficulty(
            difficulty,
            required,
            loot(
                player.level().getServer(),
                dungeon
            ).getOrDefault(
                difficulty,
                List.of()
            ),
            members(
                player,
                portal,
                dungeon,
                difficulty
            ),
            Optional.ofNullable(Expeditions.startProblem(
                player,
                portal,
                guild,
                dungeon,
                difficulty
            ))
        );
    }

    private static int count(
        ServerPlayer player,
        ItemStack wanted
    ) {
        return player.getInventory()
            .getNonEquipmentItems()
            .stream()
            .filter(stack -> ItemStack.isSameItem(
                stack,
                wanted
            ))
            .mapToInt(ItemStack::getCount)
            .sum();
    }

    private static List<ExpeditionMenuPayload.Member> members(
        ServerPlayer player,
        GlobalPos portal,
        Dungeon dungeon,
        String difficulty
    ) {
        List<ExpeditionMenuPayload.Member> members = new ArrayList<>();

        for (UUID id : Guilds.partyMembers(player.getUUID())) {
            ServerPlayer member = player.level().getServer().getPlayerList().getPlayer(id);
            Component problem = Expeditions.memberProblem(
                member,
                portal
            );

            if (problem == null && !Expeditions.canPay(
                member,
                dungeon,
                difficulty
            )) {
                problem = Expeditions.text("problem.missing_items");
            }

            members.add(new ExpeditionMenuPayload.Member(
                member == null ? Guilds.nameOf(id) : member.getGameProfile().name(),
                Optional.ofNullable(problem)
            ));
        }

        return members;
    }

    private static Map<String, List<ItemStack>> loot(
        MinecraftServer server,
        Dungeon dungeon
    ) {
        return LOOT.computeIfAbsent(
            dungeon.getDungeonTypeId(),
            type -> {
                Map<String, List<ItemStack>> distinct = new HashMap<>();
                DungeonHelper.getPossibleLootItemStackMap(
                    dungeon,
                    server
                ).forEach((difficulty, stacks) -> {
                    List<ItemStack> items = new ArrayList<>();

                    for (ItemStack stack : stacks) {
                        if (!stack.isEmpty() && items.stream().noneMatch(seen -> ItemStack.isSameItem(
                            seen,
                            stack
                        ))) {
                            items.add(stack.copyWithCount(1));
                        }
                    }

                    distinct.put(
                        difficulty,
                        items
                    );
                });

                return distinct;
            }
        );
    }
}
