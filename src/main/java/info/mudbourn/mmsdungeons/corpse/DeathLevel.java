package info.mudbourn.mmsdungeons.corpse;

import com.mojang.serialization.Codec;
import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.expedition.Difficulties;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import java.util.Locale;
import net.dungeonz.init.DimensionInit;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.Nullable;

public enum DeathLevel implements StringRepresentable {

    SAFE(
        "sanctuary",
        DungeonDimension.SANCTUARY_BOTTOM,
        DungeonDimension.TOP
    ),
    EASY(
        "deep",
        DungeonDimension.PERICULUM_TOP + 1,
        DungeonDimension.SANCTUARY_BOTTOM - 1
    ),
    NORMAL(
        "upper",
        DungeonDimension.MIDDLE_TOP + 1,
        DungeonDimension.PERICULUM_TOP
    ),
    HARD(
        "middle",
        DungeonDimension.LOWEST_TOP + 1,
        DungeonDimension.MIDDLE_TOP
    ),
    EXTREME(
        "lowest",
        DungeonDimension.BOTTOM,
        DungeonDimension.LOWEST_TOP
    );

    static final Codec<DeathLevel> CODEC = StringRepresentable.fromEnum(DeathLevel::values);

    private final String region;
    private final int bottom;
    private final int top;

    DeathLevel(
        String region,
        int bottom,
        int top
    ) {
        this.region = region;
        this.bottom = bottom;
        this.top = top;
    }

    public static @Nullable DeathLevel at(
        ServerLevel level,
        BlockPos pos
    ) {
        if (DungeonDimension.isDungeon(level)) {
            return byDepth(pos.getY());
        }

        if (level.dimension().equals(AerialHellDimensions.AERIAL_HELL_DIMENSION)) {
            return HARD;
        }

        if (!level.dimension().equals(DimensionInit.DUNGEON_WORLD)) {
            return null;
        }

        Expeditions.Site site = Expeditions.siteAt(
            level,
            pos
        );

        return site == null ? null : ofDifficulty(site.difficulty());
    }

    static DeathLevel byDepth(int y) {
        for (DeathLevel level : values()) {
            if (y >= level.bottom) {
                return level;
            }
        }

        return EXTREME;
    }

    private static DeathLevel ofDifficulty(String difficulty) {
        String name = FeaturesConfig.get().deathDifficultyLevels.get(difficulty);

        if (name == null) {
            return switch (difficulty) {
                case Difficulties.EASY -> EASY;
                case Difficulties.EXTREME -> HARD;
                case Difficulties.INSANE -> EXTREME;
                default -> NORMAL;
            };
        }

        for (DeathLevel level : values()) {
            if (level.getSerializedName().equalsIgnoreCase(name)) {
                return level;
            }
        }

        return NORMAL;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    int bottom() {
        return bottom;
    }

    int top() {
        return top;
    }

    Component regionName() {
        return Component.translatable("gui.mms_dungeons.death.region." + region);
    }

    DeathLevel driftTarget() {
        return switch (this) {
            case SAFE, EASY, NORMAL -> SAFE;
            case HARD -> EASY;
            case EXTREME -> NORMAL;
        };
    }

    double foundShare() {
        FeaturesConfig config = FeaturesConfig.get();

        return switch (this) {
            case SAFE -> 0.0;
            case EASY -> config.deathFoundShareEasy;
            case NORMAL -> config.deathFoundShareNormal;
            case HARD -> config.deathFoundShareHard;
            case EXTREME -> config.deathFoundShareExtreme;
        };
    }

    int broughtStacks(
        int stacks,
        RandomSource random
    ) {
        FeaturesConfig config = FeaturesConfig.get();

        return switch (this) {
            case SAFE, EASY, NORMAL -> 0;
            case HARD -> Math.min(
                stacks,
                config.deathHardBroughtStacks
            );
            case EXTREME -> Carried.rolled(
                stacks * config.deathExtremeBroughtShare,
                random
            );
        };
    }
}
