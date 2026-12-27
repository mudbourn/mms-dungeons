package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmscombat.combatlog.CombatManager;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.config.GuildsConfig;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xaero.pac.common.claims.action.api.ClaimingAction;
import xaero.pac.common.claims.player.api.IPlayerChunkClaimAPI;
import xaero.pac.common.player.config.PlayerConfigConstants;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.claims.action.listener.api.IClaimActionListenerAPI;
import xaero.pac.common.server.claims.action.listener.override.api.ClaimActionPermissionOverride;
import xaero.pac.common.server.claims.action.listener.override.api.ClaimActionPermissionOverrideType;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigManagerAPI;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigOptionSpecAPI;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;

final class GuildClaims {

    private static final Logger LOG = LoggerFactory.getLogger(MmsDungeons.MOD_ID);
    private static final int SEARCH_RADIUS = 64;
    private static final int MAX_TRIES = 32;
    private static final int ROOF_THICKNESS = 8;

    private GuildClaims() {
    }

    static void register() {
        CombatManager.get().addPvpOverride(GuildClaims::banishedOnGuildLand);

        ServerLifecycleEvents.SERVER_STARTED.register(GuildClaims::start);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            GuildData data = Guilds.data();

            if (data == null) {
                return;
            }

            UUID id = handler.player.getUUID();

            for (Guild guild : data.guilds) {
                if (guild.moveOut.remove(id)) {
                    data.setDirty();
                    moveOut(
                        handler.player,
                        guild
                    );
                }
            }
        });
    }

    static void setUp(
        MinecraftServer server,
        Guild guild
    ) {
        pushLimit(
            server,
            guild
        );

        if (guild.landReady) {
            return;
        }

        allowFullAccess();

        IPlayerConfigAPI config = configs(server).getLoadedConfig(guild.id);
        boolean opened = set(
            config,
            PlayerConfigOptions.FULL_ACCESS,
            PlayerConfigConstants.PARTY_EXCEPTION_ID
        );
        String name = config.getRaw(PlayerConfigOptions.CLAIMS_NAME);
        boolean named = name != null && !name.isBlank() || set(
            config,
            PlayerConfigOptions.CLAIMS_NAME,
            guild.name
        );

        if (opened && named) {
            guild.landReady = true;
            Guilds.data().setDirty();
        }
    }

    static void pushLimit(
        MinecraftServer server,
        Guild guild
    ) {
        if (guild.isPublic) {
            return;
        }

        IPlayerConfigAPI config = configs(server).getLoadedConfig(guild.id);
        int bonus = Math.max(
            0,
            Grades.claims(guild) - ServerConfig.CONFIG.maxPlayerClaims.get()
        );

        if (!Integer.valueOf(bonus).equals(config.getRaw(PlayerConfigOptions.BONUS_CHUNK_CLAIMS))) {
            set(
                config,
                PlayerConfigOptions.BONUS_CHUNK_CLAIMS,
                bonus
            );
        }
    }

    static int claimCount(
        MinecraftServer server,
        Guild guild
    ) {
        return claims(server).getPlayerInfo(guild.id).getClaimCount();
    }

    static Guild guildAt(
        MinecraftServer server,
        ServerLevel level,
        BlockPos pos
    ) {
        GuildData data = Guilds.data();

        if (data == null) {
            return null;
        }

        IPlayerChunkClaimAPI claim = claims(server).get(
            level.dimension().identifier(),
            pos
        );

        if (claim == null) {
            return null;
        }

        Guild guild = data.byId(claim.getPlayerId());

        return guild == null || guild.isPublic ? null : guild;
    }

    static void moveOut(
        ServerPlayer player,
        Guild guild
    ) {
        if (!standsOn(
            player,
            guild
        )) {
            return;
        }

        ServerLevel level = (ServerLevel) player.level();

        tryNext(
            player,
            guild,
            level,
            unclaimedNear(
                level,
                player.chunkPosition()
            ).iterator()
        );
    }

    private static void tryNext(
        ServerPlayer player,
        Guild guild,
        ServerLevel level,
        Iterator<ChunkPos> chunks
    ) {
        if (!chunks.hasNext()) {
            sendToSpawn(
                player,
                guild
            );

            return;
        }

        ChunkPos chunk = chunks.next();

        whenLoaded(
            player,
            guild,
            level,
            chunk,
            () -> {
                BlockPos spot = safeSpot(
                    level,
                    chunk
                );

                if (spot == null) {
                    tryNext(
                        player,
                        guild,
                        level,
                        chunks
                    );
                } else {
                    place(
                        player,
                        guild,
                        level,
                        spot
                    );
                }
            }
        );
    }

    private static void sendToSpawn(
        ServerPlayer player,
        Guild guild
    ) {
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.findRespawnDimension();
        BlockPos spawn = server.getRespawnData().pos();
        ChunkPos chunk = ChunkPos.containing(spawn);

        whenLoaded(
            player,
            guild,
            level,
            chunk,
            () -> {
                BlockPos spot = safeSpot(
                    level,
                    chunk
                );

                place(
                    player,
                    guild,
                    level,
                    spot == null ? spawn : spot
                );
            }
        );
    }

    private static void whenLoaded(
        ServerPlayer player,
        Guild guild,
        ServerLevel level,
        ChunkPos chunk,
        Runnable action
    ) {
        MinecraftServer server = level.getServer();

        level.getChunkSource()
            .addTicketAndLoadWithRadius(
                TicketType.PORTAL,
                chunk,
                0
            )
            .whenCompleteAsync(
                (loaded, error) -> {
                    if (error != null) {
                        LOG.error(
                            "Failed to load the chunk to move a player off guild land",
                            error
                        );

                        return;
                    }

                    boolean online = server.getPlayerList().getPlayer(player.getUUID()) == player;

                    if (online && standsOn(
                        player,
                        guild
                    )) {
                        action.run();
                    }
                },
                server
            );
    }

    private static boolean standsOn(
        ServerPlayer player,
        Guild guild
    ) {
        return guildAt(
            player.level().getServer(),
            (ServerLevel) player.level(),
            player.blockPosition()
        ) == guild;
    }

    private static List<ChunkPos> unclaimedNear(
        ServerLevel level,
        ChunkPos origin
    ) {
        IServerClaimsManagerAPI claims = claims(level.getServer());
        Identifier dimension = level.dimension().identifier();
        List<ChunkPos> found = new ArrayList<>();

        for (int radius = 1; radius <= SEARCH_RADIUS; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(
                        Math.abs(dx),
                        Math.abs(dz)
                    ) != radius) {
                        continue;
                    }

                    ChunkPos chunk = new ChunkPos(
                        origin.x() + dx,
                        origin.z() + dz
                    );

                    if (claims.get(
                        dimension,
                        chunk
                    ) != null) {
                        continue;
                    }

                    found.add(chunk);

                    if (found.size() == MAX_TRIES) {
                        return found;
                    }
                }
            }
        }

        return found;
    }

    private static BlockPos safeSpot(
        ServerLevel level,
        ChunkPos chunk
    ) {
        boolean roofed = level.dimensionType().hasCeiling();
        int roof = level.getMinY() + level.dimensionType().logicalHeight() - ROOF_THICKNESS;

        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                int surface = level.getHeight(
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    x,
                    z
                );
                int top = roofed ? Math.min(
                    surface,
                    roof
                ) : surface;
                int bottom = roofed ? level.getMinY() + 1 : surface;

                for (int y = top; y >= bottom; y--) {
                    BlockPos feet = new BlockPos(
                        x,
                        y,
                        z
                    );

                    if (canStand(
                        level,
                        feet
                    )) {
                        return feet;
                    }
                }
            }
        }

        return null;
    }

    private static boolean canStand(
        ServerLevel level,
        BlockPos feet
    ) {
        BlockPos below = feet.below();
        BlockState floor = level.getBlockState(below);

        return floor.isFaceSturdy(
            level,
            below,
            Direction.UP
        ) && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(BlockTags.CAMPFIRES) && isOpen(
            level,
            feet
        ) && isOpen(
            level,
            feet.above()
        );
    }

    private static boolean isOpen(
        ServerLevel level,
        BlockPos pos
    ) {
        BlockState state = level.getBlockState(pos);

        return state.getFluidState().isEmpty()
            && !state.is(BlockTags.FIRE)
            && !state.is(Blocks.POWDER_SNOW)
            && state.getCollisionShape(
                level,
                pos
            ).isEmpty();
    }

    private static void place(
        ServerPlayer player,
        Guild guild,
        ServerLevel level,
        BlockPos spot
    ) {
        player.teleport(new TeleportTransition(
            level,
            Vec3.atBottomCenterOf(spot),
            Vec3.ZERO,
            player.getYRot(),
            player.getXRot(),
            TeleportTransition.DO_NOTHING
        ));

        player.sendSystemMessage(Component.literal("You were moved off the land of " + guild.name + "."));
    }

    static void applyServerSettings() {
        apply(
            ServerConfig.CONFIG.primaryPartySystem,
            GuildPartySystem.NAME
        );
        apply(
            ServerConfig.CONFIG.partyOwnedClaims,
            true
        );
        apply(
            ServerConfig.CONFIG.partiesEnabled,
            false
        );

        allowFullAccess();
    }

    private static void allowFullAccess() {
        List<String> settable = new ArrayList<>(ServerConfig.CONFIG.playerConfigurablePlayerConfigOptions.get());
        String access = PlayerConfigOptions.FULL_ACCESS.getShortenedId();

        if (!settable.contains(access) && !settable.contains(PlayerConfigOptions.FULL_ACCESS.getId())) {
            settable.add(access);
            apply(
                ServerConfig.CONFIG.playerConfigurablePlayerConfigOptions,
                settable
            );
        }
    }

    private static <T> void apply(
        ModConfigSpec.ConfigValue<T> option,
        T value
    ) {
        option.set(value);
        option.clearCache();
    }

    private static void start(MinecraftServer server) {
        claims(server).getActionListenerManager().register(new LimitListener());

        closePersonalLand(server);

        for (Guild guild : Guilds.data().guilds) {
            if (!guild.isPublic) {
                setUp(
                    server,
                    guild
                );
            }
        }
    }

    private static void closePersonalLand(MinecraftServer server) {
        IPlayerConfigAPI config = configs(server).getDefaultConfig();

        if (!PlayerConfigConstants.NO_EXCEPTION_ID.equals(config.getRaw(PlayerConfigOptions.FULL_ACCESS))) {
            set(
                config,
                PlayerConfigOptions.FULL_ACCESS,
                PlayerConfigConstants.NO_EXCEPTION_ID
            );
        }
    }

    private static <T> boolean set(
        IPlayerConfigAPI config,
        IPlayerConfigOptionSpecAPI<T> option,
        T value
    ) {
        IPlayerConfigAPI.SetResult result = config.tryToSet(
            option,
            value
        );

        if (result != IPlayerConfigAPI.SetResult.SUCCESS) {
            LOG.error(
                "Open Parties and Claims did not set {} to \"{}\": {}. Check playerConfigurablePlayerConfigOptions",
                option.getId(),
                value,
                result
            );

            return false;
        }

        return true;
    }

    private static IServerClaimsManagerAPI claims(MinecraftServer server) {
        return OpenPACServerAPI.get(server).getServerClaimsManager();
    }

    private static IPlayerConfigManagerAPI configs(MinecraftServer server) {
        return OpenPACServerAPI.get(server).getPlayerConfigManager();
    }

    private static boolean banishedOnGuildLand(ServerPlayer player) {
        GuildData data = Guilds.data();

        if (data == null || data.guilds.stream().noneMatch(guild -> guild.banished.contains(player.getUUID()))) {
            return false;
        }

        Guild land = guildAt(
            player.level().getServer(),
            (ServerLevel) player.level(),
            player.blockPosition()
        );

        return land != null && land.banished.contains(player.getUUID());
    }

    private static final class LimitListener implements IClaimActionListenerAPI {

        @Override
        public String getName() {
            return "mms_dungeons_guild_claims";
        }

        @Override
        public ClaimActionPermissionOverride overrideClaimingActionPermission(
            UUID owner,
            Identifier dimension,
            int x,
            int z,
            ClaimingAction action,
            IServerClaimsManagerAPI manager,
            ClaimActionPermissionOverride current,
            MinecraftServer server
        ) {
            ClaimActionPermissionOverride pass = new ClaimActionPermissionOverride(
                ClaimActionPermissionOverrideType.PASS,
                Component.empty()
            );
            GuildData data = Guilds.data();

            if (action != ClaimingAction.CLAIM || data == null) {
                return pass;
            }

            Guild guild = data.byId(owner);

            if (guild == null || guild.isPublic) {
                return pass;
            }

            IPlayerChunkClaimAPI claim = manager.get(
                dimension,
                x,
                z
            );
            int limit = Grades.claims(guild);

            if (claim != null && owner.equals(claim.getPlayerId()) || manager.getPlayerInfo(owner).getClaimCount() < limit) {
                return pass;
            }

            return new ClaimActionPermissionOverride(
                ClaimActionPermissionOverrideType.FORBID,
                Component.literal("Guild land is limited to " + limit + " chunks.")
            );
        }

        @Override
        public void handleSuccessfulClaimingAction(
            UUID owner,
            Identifier dimension,
            int x,
            int z,
            ClaimingAction action,
            IServerClaimsManagerAPI manager,
            MinecraftServer server
        ) {
        }
    }
}
