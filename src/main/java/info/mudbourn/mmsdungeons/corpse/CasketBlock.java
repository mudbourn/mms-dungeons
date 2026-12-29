package info.mudbourn.mmsdungeons.corpse;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import xaero.pac.common.server.api.OpenPACServerAPI;

public final class CasketBlock extends HorizontalDirectionalBlock implements EntityBlock {

    static final EnumProperty<BedPart> PART = BlockStateProperties.BED_PART;
    static final BooleanProperty SEALED = BooleanProperty.create("sealed");

    private static final VoxelShape SEALED_SHAPE = Block.box(
        0,
        0,
        0,
        16,
        14,
        16
    );

    private static final VoxelShape OPEN_SHAPE = Block.box(
        0,
        0,
        0,
        16,
        10,
        16
    );

    CasketBlock(Properties properties) {
        super(properties);

        registerDefaultState(stateDefinition.any()
            .setValue(
                FACING,
                Direction.NORTH
            )
            .setValue(
                PART,
                BedPart.FOOT
            )
            .setValue(
                SEALED,
                false
            ));
    }

    static BlockPos foot(
        BlockState state,
        BlockPos pos
    ) {
        return state.getValue(PART) == BedPart.FOOT ? pos : pos.relative(state.getValue(FACING).getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(
            FACING,
            PART,
            SEALED
        );
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction facing = context.getHorizontalDirection();
        BlockPos head = pos.relative(facing);

        if (!level.getFluidState(pos).isEmpty()
            || !level.getFluidState(head).isEmpty()
            || !level.getBlockState(head).canBeReplaced(context)
            || level.isOutsideBuildHeight(head)
            || !level.getWorldBorder().isWithinBounds(head)
            || context.getPlayer() != null && !level.mayInteract(
                context.getPlayer(),
                head
            )
            || level instanceof ServerLevel server && OpenPACServerAPI.get(server.getServer())
                .getChunkProtection()
                .onEntityPlaceBlock(
                    context.getPlayer(),
                    server,
                    head
                )) {
            return null;
        }

        return defaultBlockState()
            .setValue(
                FACING,
                facing
            )
            .setValue(
                SEALED,
                context.getItemInHand().has(Caskets.SEAL)
            );
    }

    @Override
    public void setPlacedBy(
        Level level,
        BlockPos pos,
        BlockState state,
        @Nullable LivingEntity placer,
        ItemStack stack
    ) {
        level.setBlock(
            pos.relative(state.getValue(FACING)),
            state.setValue(
                PART,
                BedPart.HEAD
            ),
            Block.UPDATE_ALL
        );
    }

    @Override
    protected BlockState updateShape(
        BlockState state,
        LevelReader level,
        ScheduledTickAccess ticks,
        BlockPos pos,
        Direction direction,
        BlockPos neighbourPos,
        BlockState neighbour,
        RandomSource random
    ) {
        Direction other = state.getValue(PART) == BedPart.FOOT
            ? state.getValue(FACING)
            : state.getValue(FACING).getOpposite();

        if (direction == other && !(neighbour.is(this) && neighbour.getValue(PART) != state.getValue(PART))) {
            return Blocks.AIR.defaultBlockState();
        }

        return state;
    }

    @Override
    public BlockState playerWillDestroy(
        Level level,
        BlockPos pos,
        BlockState state,
        Player player
    ) {
        if (player instanceof ServerPlayer breaker) {
            Caskets.broken(
                breaker,
                foot(
                    state,
                    pos
                )
            );
        }

        return super.playerWillDestroy(
            level,
            pos,
            state,
            player
        );
    }

    @Override
    protected InteractionResult useWithoutItem(
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        BlockHitResult hit
    ) {
        if (!state.getValue(SEALED)) {
            return InteractionResult.PASS;
        }

        if (player instanceof ServerPlayer user) {
            Caskets.use(
                user,
                foot(
                    state,
                    pos
                )
            );
        }

        return InteractionResult.SUCCESS;
    }

    @Override
    protected VoxelShape getShape(
        BlockState state,
        BlockGetter level,
        BlockPos pos,
        CollisionContext context
    ) {
        return state.getValue(SEALED) ? SEALED_SHAPE : OPEN_SHAPE;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(
        BlockPos pos,
        BlockState state
    ) {
        return state.getValue(PART) == BedPart.FOOT ? new CasketBlockEntity(
            pos,
            state
        ) : null;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
        Level level,
        BlockState state,
        BlockEntityType<T> type
    ) {
        if (level.isClientSide()) {
            return null;
        }

        return (ticking, pos, current, entity) -> {
            if (entity instanceof CasketBlockEntity casket) {
                Caskets.tickBlock(
                    ticking,
                    pos,
                    casket
                );
            }
        };
    }
}
