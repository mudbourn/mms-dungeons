package info.mudbourn.mmsdungeons.dungeon;

import net.minecraft.world.level.biome.Climate;

public record MythicalGrowth(
    double alexsCavesWidth,
    boolean fillsBelowDeepBiomes,
    int netherSpacing,
    long netherErosion,
    long deepDarkErosion
) {

    private static final int DEEP = 1;
    private static final int PERICULUM = 2;
    private static final int ZERSETZUNG = 3;

    private static final MythicalGrowth NONE = of(
        1.0,
        false,
        128,
        -2.0f,
        -2.0f
    );
    private static final MythicalGrowth IN_PERICULUM = of(
        1.1,
        false,
        128,
        0.1f,
        -0.85f
    );
    private static final MythicalGrowth IN_ZERSETZUNG = of(
        0.95,
        true,
        112,
        0.3f,
        -0.8f
    );
    private static final MythicalGrowth IN_IFRIT = of(
        1.18,
        true,
        96,
        2.0f,
        -0.65f
    );

    public static MythicalGrowth at(int region) {
        if (region <= DEEP) {
            return NONE;
        }
        return switch (region) {
            case PERICULUM -> IN_PERICULUM;
            case ZERSETZUNG -> IN_ZERSETZUNG;
            default -> IN_IFRIT;
        };
    }

    private static MythicalGrowth of(
        double alexsCavesWidth,
        boolean fillsBelowDeepBiomes,
        int netherSpacing,
        float netherErosion,
        float deepDarkErosion
    ) {
        return new MythicalGrowth(
            alexsCavesWidth,
            fillsBelowDeepBiomes,
            netherSpacing,
            Climate.quantizeCoord(netherErosion),
            Climate.quantizeCoord(deepDarkErosion)
        );
    }
}
