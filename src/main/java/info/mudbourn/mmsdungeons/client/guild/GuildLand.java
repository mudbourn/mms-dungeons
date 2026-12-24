package info.mudbourn.mmsdungeons.client.guild;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.client.api.OpenPACClientAPI;
import xaero.pac.client.claims.IClientClaimsManager;
import xaero.pac.client.claims.player.mode.ClaimingModeClientHandlers;
import xaero.pac.client.gui.CreateSubConfigScreen;
import xaero.pac.client.player.config.IPlayerConfigClientStorageManager;
import xaero.pac.client.player.config.PlayerConfigClientStorage;
import xaero.pac.client.player.config.PlayerConfigStringableOptionClientStorage;
import xaero.pac.common.claims.player.api.IPlayerChunkClaimAPI;
import xaero.pac.common.claims.player.mode.ClaimingMode;
import xaero.pac.common.claims.player.mode.api.ClaimingModes;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;

final class GuildLand {

    static final String NEW = "";

    private static final String MAIN = "main";
    private static final String SETTINGS_SCREENS = "info.mudbourn.mmssettings.opac.OpacScreens";
    private static final Logger LOG = LoggerFactory.getLogger("mms_dungeons");

    private GuildLand() {
    }

    static boolean available() {
        return !claims().isLoading() && ClaimingModeClientHandlers.PARTY.isConfigScreenViewable(configs());
    }

    static int claimed() {
        return claims().getClaimCount(ClaimingModes.PARTY);
    }

    static boolean claiming() {
        return claims().getClaimingMode() == ClaimingModes.PARTY;
    }

    static void claimAsGuild(boolean guild) {
        ClaimingMode mode = (ClaimingMode) (guild ? ClaimingModes.PARTY : ClaimingModes.PLAYER);

        claims().setClaimingMode(mode);

        Minecraft.getInstance().player.connection.sendCommand("oclaims " + mode.getId() + "-claim-mode");
    }

    static List<String> subclaims() {
        List<String> ids = new ArrayList<>(config().getSubConfigIds());

        if (config().getPermissions().canEdit()) {
            ids.add(NEW);
        }

        return ids;
    }

    static Component subclaimLabel(String id) {
        if (id.equals(NEW)) {
            return Component.translatable("gui.mms_dungeons.guild.subclaim_new");
        }

        return id.equals(MAIN)
            ? Component.translatable("gui.mms_dungeons.guild.subclaim_main")
            : Component.literal(id);
    }

    static String subclaim() {
        String id = myConfig().getOption(PlayerConfigOptions.USED_PARTY_SUBCLAIM).getValue();

        return id != null && config().getSubConfigIds().contains(id) ? id : MAIN;
    }

    static void selectSubclaim(
        String id,
        Screen parent
    ) {
        if (id.equals(NEW)) {
            Minecraft.getInstance().setScreenAndShow(CreateSubConfigScreen.Builder.begin()
                .setConfigData(config())
                .setTargetScreenSupplier(() -> parent)
                .setParent(parent)
                .build());

            return;
        }

        PlayerConfigStringableOptionClientStorage<String> option = myConfig().getOption(
            PlayerConfigOptions.USED_PARTY_SUBCLAIM
        );
        option.setCastValue(id);

        OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getPlayerConfigClientSynchronizer().syncToServer(
            myConfig(),
            option
        );
    }

    static void openSettings(Screen parent) {
        if (FabricLoader.getInstance().isModLoaded("mms_settings")) {
            try {
                Object screen = Class.forName(SETTINGS_SCREENS)
                    .getMethod(
                        "guildClaims",
                        Screen.class,
                        String.class
                    )
                    .invoke(
                        null,
                        parent,
                        subclaim()
                    );

                Minecraft.getInstance().setScreenAndShow((Screen) screen);

                return;
            } catch (ReflectiveOperationException error) {
                LOG.error(
                    "Failed to open the guild claim settings in MMS Settings",
                    error
                );
            }
        }

        OpenPACClientAPI.get().getPlayerConfigClientStorageManager().openPartyClaimsConfigScreen(
            parent,
            parent
        );
    }

    static ChunkPos chunk() {
        return Minecraft.getInstance().player.chunkPosition();
    }

    static Component chunkOwner() {
        IPlayerChunkClaimAPI claim = claimHere();

        return claim == null
            ? Component.translatable("gui.mms_dungeons.guild.unclaimed")
            : OpenPACClientAPI.get().getClaimsManager().getFullName(claim);
    }

    static boolean ownsChunk() {
        IPlayerChunkClaimAPI claim = claimHere();
        UUID guild = claims().getCurrentPartyOwner();

        return claim != null && claim.getPlayerId().equals(guild);
    }

    static boolean canToggleChunk() {
        return claimHere() == null || ownsChunk();
    }

    static void toggleChunk() {
        ChunkPos chunk = chunk();

        if (ownsChunk()) {
            claims().requestUnclaim(
                dimension(),
                chunk.x(),
                chunk.z(),
                ClaimingModes.PARTY
            );
        } else {
            claims().requestClaim(
                dimension(),
                chunk.x(),
                chunk.z(),
                ClaimingModes.PARTY
            );
        }
    }

    private static IPlayerChunkClaimAPI claimHere() {
        return OpenPACClientAPI.get().getClaimsManager().get(
            dimension(),
            chunk()
        );
    }

    private static Identifier dimension() {
        return Minecraft.getInstance().level.dimension().identifier();
    }

    private static IClientClaimsManager<?, ?, ?> claims() {
        return OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager();
    }

    private static IPlayerConfigClientStorageManager<?> configs() {
        return OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getPlayerConfigStorageManager();
    }

    private static PlayerConfigClientStorage config() {
        return (PlayerConfigClientStorage) configs().getPartyClaimsConfig();
    }

    private static PlayerConfigClientStorage myConfig() {
        return (PlayerConfigClientStorage) configs().getMyPlayerConfig();
    }
}
