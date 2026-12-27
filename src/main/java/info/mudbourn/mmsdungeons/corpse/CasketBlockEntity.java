package info.mudbourn.mmsdungeons.corpse;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class CasketBlockEntity extends BlockEntity {

    private static final String KEY = "seal";

    private @Nullable Seal seal;

    CasketBlockEntity(
        BlockPos pos,
        BlockState state
    ) {
        super(
            Caskets.BLOCK_ENTITY,
            pos,
            state
        );
    }

    @Nullable Seal seal() {
        return seal;
    }

    void seal(@Nullable Seal next) {
        seal = next;
        setChanged();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);

        output.storeNullable(
            KEY,
            Seal.CODEC,
            seal
        );
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);

        seal = input.read(
            KEY,
            Seal.CODEC
        ).orElse(null);
    }
}
