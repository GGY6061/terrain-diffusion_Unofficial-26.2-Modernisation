package com.github.xandergos.terraindiffusionmc.worldgen.decor;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A small loose object lying on the ground: pebbles, a rock, a boulder, sticks, a pinecone, a shell,
 * driftwood or bones. Its look comes from block models whose faces use only vanilla textures, so a
 * resource pack restyles it with the blocks it is made of. The blockstate picks one of several models
 * and a rotation at random per position, so the block needs no state but {@link #WATERLOGGED}.
 *
 * <p>It stands on any block whose top can carry it in the middle, can lie under water (waterlogged),
 * breaks at once, drops itself and is knocked off when the block below goes.
 */
public class GroundDecorBlock extends Block implements SimpleWaterloggedBlock {
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    /**
     * The kinds of decoration, with their outline (in 1/16 block), whether they collide and whether they
     * get a random sideways offset like flowers (only the small ones: an offset outline and model stay
     * inside the block; the wide ones vary by their rotation alone).
     */
    public enum Kind {
        PEBBLES("pebbles", box(4, 0, 4, 12, 2, 12), false, true),
        ROCK("rock", box(4, 0, 4, 12, 5, 12), false, true),
        BOULDER("boulder", box(1, 0, 1, 15, 10, 15), true, false),
        STICKS("sticks", box(1, 0, 1, 15, 2, 15), false, false),
        PINECONE("pinecone", box(5, 0, 5, 11, 4, 11), false, true),
        SEASHELL("seashell", box(4, 0, 4, 12, 2, 12), false, true),
        DRIFTWOOD("driftwood", box(1, 0, 1, 15, 4, 15), false, false),
        BONES("bones", box(2, 0, 2, 14, 3, 14), false, false);

        public final String id;
        final VoxelShape shape;
        final boolean collides, offset;

        Kind(String id, VoxelShape shape, boolean collides, boolean offset) {
            this.id = id;
            this.shape = shape;
            this.collides = collides;
            this.offset = offset;
        }
    }

    private static final VoxelShape BOULDER_COLLISION = box(2, 0, 2, 14, 8, 14);

    public final Kind kind;
    private final MapCodec<GroundDecorBlock> codec;

    public GroundDecorBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        this.codec = simpleCodec(p -> new GroundDecorBlock(kind, p));
        registerDefaultState(stateDefinition.any().setValue(WATERLOGGED, false));
    }

    @Override
    protected MapCodec<? extends GroundDecorBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WATERLOGGED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return kind.offset ? kind.shape.move(state.getOffset(pos)) : kind.shape;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return kind.collides ? BOULDER_COLLISION : Shapes.empty();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        FluidState fluid = ctx.getLevel().getFluidState(ctx.getClickedPos());
        return defaultBlockState().setValue(WATERLOGGED, fluid.getType() == Fluids.WATER && fluid.isSource());
    }

    /** Whether the block below can carry a decoration (a sturdy middle of its top face). */
    public static boolean canStandOn(LevelReader level, BlockPos below) {
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP, SupportType.CENTER);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return canStandOn(level, pos.below());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction dir, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        if (state.getValue(WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        if (dir == Direction.DOWN && !canSurvive(state, level, pos)) {
            // air, so that it drops itself; the level leaves the water of a waterlogged one in its place
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, level, ticks, pos, dir, neighborPos, neighborState, random);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }
}
