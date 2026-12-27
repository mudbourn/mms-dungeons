package info.mudbourn.mmsdungeons.corpse;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

public sealed interface Place {

    Codec<Place> CODEC = Codec.STRING.dispatch(
        "state",
        Place::state,
        state -> switch (state) {
            case Adrift.STATE -> Adrift.MAP_CODEC;
            case Casket.STATE -> Casket.MAP_CODEC;
            default -> Lying.MAP_CODEC;
        }
    );

    String state();

    @Nullable BlockPos in(ResourceKey<Level> dimension);

    record Lying(
        ResourceKey<Level> dimension,
        BlockPos pos,
        Optional<UUID> marker,
        float facing,
        Optional<UUID> run
    ) implements Place {

        static final String STATE = "lying";

        static final MapCodec<Lying> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(Lying::dimension),
            BlockPos.CODEC.fieldOf("pos").forGetter(Lying::pos),
            UUIDUtil.CODEC.optionalFieldOf("marker").forGetter(Lying::marker),
            Codec.FLOAT.fieldOf("facing").forGetter(Lying::facing),
            UUIDUtil.CODEC.optionalFieldOf("run").forGetter(Lying::run)
        ).apply(
            instance,
            Lying::new
        ));

        @Override
        public String state() {
            return STATE;
        }

        @Override
        public @Nullable BlockPos in(ResourceKey<Level> level) {
            return dimension.equals(level) ? pos : null;
        }
    }

    record Adrift(
        int x,
        int z,
        DeathLevel region
    ) implements Place {

        static final String STATE = "adrift";

        static final MapCodec<Adrift> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.fieldOf("x").forGetter(Adrift::x),
            Codec.INT.fieldOf("z").forGetter(Adrift::z),
            DeathLevel.CODEC.fieldOf("region").forGetter(Adrift::region)
        ).apply(
            instance,
            Adrift::new
        ));

        @Override
        public String state() {
            return STATE;
        }

        @Override
        public @Nullable BlockPos in(ResourceKey<Level> level) {
            return level.equals(DungeonDimension.LEVEL) ? new BlockPos(
                x,
                (region.bottom() + region.top()) / 2,
                z
            ) : null;
        }
    }

    record Casket(
        UUID token,
        GlobalPos at,
        boolean placed,
        Optional<UUID> run,
        Optional<UUID> carrier,
        long outside,
        long seen
    ) implements Place {

        static final String STATE = "casket";

        static final MapCodec<Casket> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("token").forGetter(Casket::token),
            GlobalPos.CODEC.fieldOf("at").forGetter(Casket::at),
            Codec.BOOL.fieldOf("placed").forGetter(Casket::placed),
            UUIDUtil.CODEC.optionalFieldOf("run").forGetter(Casket::run),
            UUIDUtil.CODEC.optionalFieldOf("carrier").forGetter(Casket::carrier),
            Codec.LONG.fieldOf("outside").forGetter(Casket::outside),
            Codec.LONG.fieldOf("seen").forGetter(Casket::seen)
        ).apply(
            instance,
            Casket::new
        ));

        @Override
        public String state() {
            return STATE;
        }

        @Override
        public @Nullable BlockPos in(ResourceKey<Level> level) {
            return placed && at.dimension().equals(level) ? at.pos() : null;
        }
    }
}
