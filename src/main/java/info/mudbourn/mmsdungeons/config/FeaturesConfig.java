package info.mudbourn.mmsdungeons.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FeaturesConfig {

    private static final Logger LOG = LoggerFactory.getLogger("mms_dungeons");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final FeaturesConfig INSTANCE = load();

    public int inviteSeconds = 60;
    public boolean hudEnabled = true;
    public String hudHorizontal = "left";
    public String hudVertical = "middle";
    public int hudOffsetX = 4;
    public int hudOffsetY = 0;
    public int syncIntervalTicks = 5;
    public double outlineDistance = 256.0;
    public int alertSeconds = 5;
    public int alertCooldownTicks = 40;
    public double portalWarningRadius = 64.0;
    public float portalBlastPower = 6.0F;
    public double deepRebuildDays = 3.0;
    public double deepRebuildForceHours = 6.0;
    public int deepRebuildCountdownSeconds = 300;
    public int deepRebuildUnloadSeconds = 30;
    public double aerialRegrowDays = 7.0;
    public double netherPatchShare = 0.67;
    public float mercenaryCoverChance = 0.3F;
    public boolean betterCombatMobSwings = true;
    public int maxRuns = 8;
    public double waitMinutes = 5.0;
    public double newBossWeight = 3.0;
    public double unfinishedHours = 24.0;
    public double healthPerExtraPlayer = 0.35;
    public double soloHealthShare = 0.5;
    public double soloArmorShare = 0.3;
    public double soloDamageShare = 0.3;
    public double damageSharePerExtraPlayer = 0.175;
    public double mimicShareD = 1.0 / 12.0;
    public double mimicShareC = 1.0 / 9.0;
    public double mimicShareB = 1.0 / 7.0;
    public double mimicShareA = 1.0 / 6.0;
    public double mimicShareS = 1.0 / 4.0;
    public int rankMarks = 4;
    public double chestJunkShare = 0.45;
    public double raisedBookChanceB = 0.15;
    public double raisedBookChanceA = 0.35;
    public double raisedBookChanceS = 0.7;
    public double raisedBookTopShareB = 0.1;
    public double raisedBookTopShareA = 0.25;
    public double raisedBookTopShareS = 0.5;
    public double raisedBookEssentialShare = 0.5;
    public double ghostRange = 24.0;
    public int ghostRechargeSeconds = 30;
    public double deathFoundShareEasy = 0.2;
    public double deathFoundShareNormal = 0.5;
    public double deathFoundShareHard = 0.8;
    public double deathFoundShareExtreme = 1.0;
    public int deathHardBroughtStacks = 2;
    public double deathExtremeBroughtShare = 0.5;
    public Map<String, String> deathDifficultyLevels = new LinkedHashMap<>();
    public int driftMinDistance = 200;
    public int driftMaxDistance = 500;
    public int locatorChunks = 48;
    public int locatorBiomeBlocks = 1024;
    public int redstoneLocatorChunks = 128;
    public int redstoneLocatorCharges = 1;
    public int redstoneLocatorWeakChunks = 48;
    public int redstoneLocatorWeakCharges = 2;

    public static FeaturesConfig get() {
        return INSTANCE;
    }

    private static FeaturesConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("mms_dungeons_features.json");
        FeaturesConfig config = new FeaturesConfig();
        if (Files.exists(path)) {
            try {
                FeaturesConfig loaded = GSON.fromJson(Files.readString(path), FeaturesConfig.class);
                if (loaded != null) {
                    config = loaded;
                }
            } catch (IOException | RuntimeException e) {
                LOG.error("Failed to read {}, using defaults", path, e);
            }
        }
        config.normalize();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(config));
        } catch (IOException e) {
            LOG.error("Failed to write {}", path, e);
        }
        return config;
    }

    private void normalize() {
        inviteSeconds = Math.max(5, inviteSeconds);
        syncIntervalTicks = Math.max(1, syncIntervalTicks);
        outlineDistance = Math.max(0.0, outlineDistance);
        alertSeconds = Math.max(1, alertSeconds);
        alertCooldownTicks = Math.max(0, alertCooldownTicks);
        portalWarningRadius = Math.max(0.0, portalWarningRadius);
        portalBlastPower = Math.max(1.0F, portalBlastPower);
        deepRebuildDays = Math.max(0.01, deepRebuildDays);
        deepRebuildForceHours = Math.max(0.0, deepRebuildForceHours);
        deepRebuildCountdownSeconds = Math.max(10, deepRebuildCountdownSeconds);
        deepRebuildUnloadSeconds = Math.max(1, deepRebuildUnloadSeconds);
        aerialRegrowDays = Math.max(0.01, aerialRegrowDays);
        netherPatchShare = Math.clamp(netherPatchShare, 0.0, 1.0);
        mercenaryCoverChance = Math.clamp(mercenaryCoverChance, 0.0F, 1.0F);
        maxRuns = Math.max(1, maxRuns);
        waitMinutes = Math.max(0.0, waitMinutes);
        newBossWeight = Math.max(1.0, newBossWeight);
        unfinishedHours = Math.max(0.0, unfinishedHours);
        healthPerExtraPlayer = Math.max(0.0, healthPerExtraPlayer);
        soloHealthShare = Math.clamp(
            soloHealthShare,
            0.0,
            1.0
        );
        soloArmorShare = Math.clamp(
            soloArmorShare,
            0.0,
            1.0
        );
        soloDamageShare = Math.clamp(
            soloDamageShare,
            0.0,
            1.0
        );
        damageSharePerExtraPlayer = Math.max(0.0, damageSharePerExtraPlayer);
        mimicShareD = Math.clamp(
            mimicShareD,
            0.0,
            1.0
        );

        mimicShareC = Math.clamp(
            mimicShareC,
            0.0,
            1.0
        );

        mimicShareB = Math.clamp(
            mimicShareB,
            0.0,
            1.0
        );

        mimicShareA = Math.clamp(
            mimicShareA,
            0.0,
            1.0
        );

        mimicShareS = Math.clamp(
            mimicShareS,
            0.0,
            1.0
        );

        rankMarks = Math.max(
            1,
            rankMarks
        );

        chestJunkShare = Math.clamp(
            chestJunkShare,
            0.0,
            1.0
        );

        raisedBookChanceB = Math.clamp(
            raisedBookChanceB,
            0.0,
            1.0
        );

        raisedBookChanceA = Math.clamp(
            raisedBookChanceA,
            0.0,
            1.0
        );

        raisedBookChanceS = Math.clamp(
            raisedBookChanceS,
            0.0,
            1.0
        );

        raisedBookTopShareB = Math.clamp(
            raisedBookTopShareB,
            0.0,
            1.0
        );

        raisedBookTopShareA = Math.clamp(
            raisedBookTopShareA,
            0.0,
            1.0
        );

        raisedBookTopShareS = Math.clamp(
            raisedBookTopShareS,
            0.0,
            1.0
        );

        raisedBookEssentialShare = Math.clamp(
            raisedBookEssentialShare,
            0.0,
            1.0
        );
        ghostRange = Math.max(
            4.0,
            ghostRange
        );
        ghostRechargeSeconds = Math.max(
            1,
            ghostRechargeSeconds
        );
        deathFoundShareEasy = Math.clamp(
            deathFoundShareEasy,
            0.0,
            1.0
        );
        deathFoundShareNormal = Math.clamp(
            deathFoundShareNormal,
            0.0,
            1.0
        );
        deathFoundShareHard = Math.clamp(
            deathFoundShareHard,
            0.0,
            1.0
        );
        deathFoundShareExtreme = Math.clamp(
            deathFoundShareExtreme,
            0.0,
            1.0
        );
        deathHardBroughtStacks = Math.max(
            0,
            deathHardBroughtStacks
        );
        deathExtremeBroughtShare = Math.clamp(
            deathExtremeBroughtShare,
            0.0,
            1.0
        );

        if (deathDifficultyLevels == null) {
            deathDifficultyLevels = new LinkedHashMap<>();
        }

        driftMinDistance = Math.max(
            0,
            driftMinDistance
        );
        driftMaxDistance = Math.max(
            driftMinDistance,
            driftMaxDistance
        );
        locatorChunks = Math.max(1, locatorChunks);
        locatorBiomeBlocks = Math.max(32, locatorBiomeBlocks);
        redstoneLocatorChunks = Math.max(1, redstoneLocatorChunks);
        redstoneLocatorCharges = Math.clamp(redstoneLocatorCharges, 1, 16);
        redstoneLocatorWeakChunks = Math.max(1, redstoneLocatorWeakChunks);
        redstoneLocatorWeakCharges = Math.clamp(redstoneLocatorWeakCharges, 1, 16);
        if (hudHorizontal == null || !hudHorizontal.equals("right")) {
            hudHorizontal = "left";
        }
        if (hudVertical == null || !(hudVertical.equals("top") || hudVertical.equals("bottom"))) {
            hudVertical = "middle";
        }
    }
}
