package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.aerialhell.AerialHellRegrowth;
import info.mudbourn.mmsdungeons.dungeon.DungeonBlocks;
import info.mudbourn.mmsdungeons.dungeon.GateCheck;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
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
import java.util.function.Function;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.util.DungeonHelper;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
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
        if (Ghosts.isGhost(player)) {
            return;
        }

        GlobalPos portal = OPEN.get(player.getUUID());

        if (portal == null || Expeditions.data() == null || !ExpeditionEntry.nearPortal(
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

        Component problem = ExpeditionEntry.memberProblem(
            player,
            portal
        );

        if (problem != null && GuildPortals.quotaBlocks(
            player,
            portal
        )) {
            player.sendSystemMessage(problem);
        }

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
        return switch (payload.action()) {
            case CAVERNS -> enterCaverns(player);
            case JOIN -> ExpeditionEntry.join(
                player,
                portal
            );
            case AERIAL -> AerialHellEntry.enter(
                player,
                portal
            );
            case START -> ExpeditionEntry.start(
                player,
                portal,
                guild,
                payload.difficulty()
            );
        };
    }

    private static Component enterCaverns(ServerPlayer player) {
        if (!touchingPortal(player)) {
            return Expeditions.text("problem.not_in_portal");
        }

        Expeditions.bindForCaverns(player);

        return null;
    }

    private static void send(
        ServerPlayer player,
        GlobalPos portal,
        boolean open,
        Optional<Component> notice
    ) {
        Guild guild = GuildPortals.ownerOf(portal);
        ExpeditionData.Run own = Expeditions.data().runOf(player.getUUID());
        Optional<Component> status = notice;

        if (status.isEmpty() && own != null && !own.ready) {
            status = Optional.of(Expeditions.text("problem.preparing"));
        }

        ServerPlayNetworking.send(
            player,
            new ExpeditionMenuPayload(
                open,
                status,
                ExpeditionEntry.joinable(
                    player,
                    portal
                ) != null,
                difficulties(
                    player,
                    portal,
                    guild
                ),
                party(
                    player,
                    member -> ExpeditionEntry.takeProblem(
                        member,
                        portal,
                        player
                    )
                ),
                aerial(
                    player,
                    portal
                ),
                opponents(player)
            )
        );
    }

    private static List<ExpeditionMenuPayload.Difficulty> difficulties(
        ServerPlayer player,
        GlobalPos portal,
        Guild guild
    ) {
        return Difficulties.ORDER
            .stream()
            .filter(difficulty -> !guild.isPublic || difficulty.equals(Difficulties.EASY))
            .filter(difficulty -> !ExpeditionDraw.candidates(difficulty).isEmpty())
            .map(difficulty -> difficulty(
                player,
                portal,
                guild,
                difficulty
            ))
            .toList();
    }

    private static ExpeditionMenuPayload.Difficulty difficulty(
        ServerPlayer player,
        GlobalPos portal,
        Guild guild,
        String difficulty
    ) {
        List<Dungeon> dungeons = ExpeditionDraw.candidates(difficulty)
            .stream()
            .map(ExpeditionDraw.Candidate::loaded)
            .distinct()
            .toList();
        List<ItemStack> items = new ArrayList<>();

        for (Dungeon dungeon : dungeons) {
            for (ItemStack stack : loot(
                player.level().getServer(),
                dungeon
            ).getOrDefault(
                difficulty,
                List.of()
            )) {
                addDistinct(
                    items,
                    stack
                );
            }
        }

        return new ExpeditionMenuPayload.Difficulty(
            difficulty,
            Optional.ofNullable(ExpeditionEntry.lockedReason(
                guild,
                difficulty
            )),
            items,
            dungeons.stream()
                .mapToInt(ExpeditionEntry::minGroupSize)
                .min()
                .getAsInt(),
            dungeons.stream()
                .mapToInt(Dungeon::getMaxGroupSize)
                .max()
                .getAsInt(),
            Optional.ofNullable(ExpeditionEntry.startProblem(
                player,
                portal,
                guild,
                difficulty
            ))
        );
    }

    private static List<ExpeditionMenuPayload.Member> party(
        ServerPlayer player,
        Function<ServerPlayer, Component> problemOf
    ) {
        List<ExpeditionMenuPayload.Member> members = new ArrayList<>();

        for (UUID id : Guilds.partyMembers(player.getUUID())) {
            ServerPlayer member = player.level().getServer().getPlayerList().getPlayer(id);

            members.add(new ExpeditionMenuPayload.Member(
                member == null ? Guilds.nameOf(id) : member.getGameProfile().name(),
                Optional.ofNullable(member == null ? Expeditions.text("problem.offline") : problemOf.apply(member))
            ));
        }

        return members;
    }

    private static ExpeditionMenuPayload.Aerial aerial(
        ServerPlayer player,
        GlobalPos portal
    ) {
        return new ExpeditionMenuPayload.Aerial(
            Optional.ofNullable(AerialHellEntry.lockedReason(
                player,
                portal
            )),
            Optional.ofNullable(AerialHellEntry.problem(
                player,
                portal
            )),
            AerialHellRegrowth.due(),
            !ExpeditionProgress.get(player.level().getServer()).aerialVisited(player.getUUID()),
            party(
                player,
                member -> aerialMemberProblem(
                    member,
                    portal,
                    player
                )
            )
        );
    }

    private static Component aerialMemberProblem(
        ServerPlayer member,
        GlobalPos portal,
        ServerPlayer viewer
    ) {
        Component problem = ExpeditionEntry.memberProblem(
            member,
            portal,
            viewer
        );

        if (problem != null) {
            return problem;
        }

        Component locked = AerialHellEntry.lockedReason(
            member,
            portal
        );

        if (locked != null) {
            return locked;
        }

        return GateCheck.passesDeep(member) ? null : GateCheck.shortfall(true);
    }

    private static List<ExpeditionMenuPayload.Opponent> opponents(ServerPlayer player) {
        ExpeditionProgress progress = ExpeditionProgress.get(player.level().getServer());

        return ExpeditionDraw.bosses()
            .stream()
            .map(boss -> {
                int count = progress.beaten(
                    player.getUUID(),
                    boss
                );

                return new ExpeditionMenuPayload.Opponent(
                    count == 0
                        ? Optional.empty()
                        : Optional.of(BuiltInRegistries.ENTITY_TYPE.getValue(boss).getDescription()),
                    count
                );
            })
            .toList();
    }

    private static void addDistinct(
        List<ItemStack> items,
        ItemStack stack
    ) {
        if (!stack.isEmpty() && items.stream().noneMatch(seen -> ItemStack.isSameItem(
            seen,
            stack
        ))) {
            items.add(stack.copyWithCount(1));
        }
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

                    stacks.forEach(stack -> addDistinct(
                        items,
                        stack
                    ));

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
