package com.solarbiscuit.terraslabs.support;

import com.mojang.logging.LogUtils;
import com.solarbiscuit.terraslabs.TerraSlabs;
import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import com.solarbiscuit.terraslabs.slab.TerrainSlabBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.level.block.state.properties.AttachFace;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;

/**
 * Lets torches, lanterns, candles, plants, pebbles and shells sit on bottom slabs (drawn and collided half a block
 * lower) and hang under top slabs (half a block higher). Nothing is stored: whether a block is lowered is read from
 * the block below it, so there are no extra block states and nothing to keep in sync.
 *
 * <p>Every hook first checks a per-state byte (added to BlockState by BlockStateBaseMixin). Its low four bits
 * ({@link #SUPPORT_MASK}) are the support kind and are zero for every block that cannot sit on or hang from a slab, so
 * the hooks return at once for those. The next two bits ({@link #BOTTOM_SLAB}, {@link #TOP_SLAB}) cache whether the
 * state is a bottom or top slab, which almost every hook asks about its neighbours; they replace an instanceof check and
 * one or two property map lookups with one field read, and cost no memory (they share the byte). {@link #FENCE} does the
 * same for fences.
 *
 * <p>Threading: the byte is written only by {@link #initSlabFlags()} and {@link #reclassify()}, which hold one lock, so
 * two passes (server thread, client thread, config watcher thread, network thread) never interleave. Readers on other
 * threads (worldgen, chunk meshing) may see the previous value for a moment; a byte cannot tear and every value is a
 * complete classification. The per-state shape cache is an immutable object, replaced as a whole, so racing readers
 * and writers only ever cost an extra allocation. Shapes and offsets are also asked for by the light engine's worker
 * thread, where reading a block from the level can deadlock: everything {@link #yOffset} reads goes through
 * {@link #readable}.
 */
public final class SlabSupport {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Sits on a bottom slab, half a block lower. */
    public static final byte LOWER = 1;
    /** Hangs under a top slab, half a block higher. */
    public static final byte RAISE = 2;
    /** Also lowered/raised when the block it rests on is (double plants, cane, chains...). */
    public static final byte STACK = 4;
    /** Rails: lowered like the others, but drawn by RailRamp (which also slopes the track) instead of getOffset. */
    public static final byte RAIL = 8;
    /** Mask of the support kind bits above. */
    public static final byte SUPPORT_MASK = 0x0F;
    /** Cached: the state is a bottom slab (slab_type=bottom). */
    public static final byte BOTTOM_SLAB = 0x10;
    /** Cached: the state is a top slab (slab_type=top). */
    public static final byte TOP_SLAB = 0x20;
    /** Cached: a lowering FenceBlock, whose connections and rails SlabFences adjusts. */
    public static final byte FENCE = 0x40;

    /** {@link #slabBelow}: not standing on a slab. */
    public static final int NO_SLAB = Integer.MIN_VALUE;

    private static final Object LOCK = new Object();
    /** Shape cache marker for states whose shapes are built anew on each call (never cached again). */
    private static final Object UNCACHEABLE = new Object();
    /** Distinct (shape, direction) pairs cached per state before giving up on it. */
    private static final int MAX_CACHED_SHAPES = 8;

    static final int MAX_STACK = 16;

    public static final TagKey<net.minecraft.world.level.block.Block> LOWERS = tag("lowers_on_slabs");
    public static final TagKey<net.minecraft.world.level.block.Block> RAISES = tag("raises_under_slabs");
    public static final TagKey<net.minecraft.world.level.block.Block> STACKS = tag("stacks_on_slabs");
    public static final TagKey<net.minecraft.world.level.block.Block> NEVER = tag("never_offset");
    /**
     * Blocks whose state says whether they stand or hang: a "face" property (floor/ceiling: candle holders), a "facing"
     * property (up/down: cranks) or a "hanging" property (false/true: paper lanterns), looked up in that order.
     */
    public static final TagKey<net.minecraft.world.level.block.Block> BY_FACING = tag("attached_by_facing");

    private static volatile boolean active;
    private static volatile boolean rails;

    /**
     * Other mods' slabs that stand for a full block (so plants accept them): slab id -> full block id. Resolved on each
     * reclassify; ids whose mod is absent are skipped.
     */
    private static final Map<String, String> EQUIVALENT_IDS = Map.of(
            "vinery:grass_slab", "minecraft:grass_block",
            "vinery:dirt_slab", "minecraft:dirt",
            "vinery:coarse_dirt_slab", "minecraft:coarse_dirt",
            "vinery:dirt_path_slab", "minecraft:dirt_path",
            "vinery:loam_slab", "vinery:loam"
    );
    private static volatile Map<net.minecraft.world.level.block.Block, BlockState> equivalents = Map.of();
    /** Run after a reclassify changed any state, from whatever thread did it (the client uses it to re-mesh chunks). */
    private static volatile Runnable changeListener;
    /** Client: swaps a chunk mesher's bounded view of the world for the whole level. See {@link #fullView}. */
    private static volatile UnaryOperator<BlockGetter> fullView = UnaryOperator.identity();

    private SlabSupport() {
    }

    private static TagKey<net.minecraft.world.level.block.Block> tag(String name) {
        return BlockTags.create(new ResourceLocation(TerraSlabs.MOD_ID, name));
    }

    /** The support kind bits of a state (0 for blocks that never sit on or hang from slabs). */
    public static byte kind(BlockState state) {
        return (byte) (((SlabSupportState) state).terraslabs$flags() & SUPPORT_MASK);
    }

    public static void setFullView(UnaryOperator<BlockGetter> view) {
        fullView = view;
    }

    /**
     * Sodium-based meshers see only two blocks past the chunk section they build and read air beyond, so a tall stack
     * crossing a section border would lose sight of its slab. For reads that may be further away than that.
     */
    static BlockGetter fullView(BlockGetter level) {
        return fullView.apply(level);
    }

    /**
     * The view to read pos's column from without ever waiting for a chunk, or null when it cannot be read that way. Off
     * the server thread, {@code ServerLevel.getBlockState} hands the read to the server thread and waits. The light
     * engine asks for shapes on a worker thread while the server thread may be waiting for that light, so such a read
     * deadlocks (T-TS-001). There, take the chunk the light engine itself reads: it is looked up without waiting and is
     * null until the chunk has its features. Every other view (client, worldgen region, server thread) is used as is.
     */
    @Nullable
    private static BlockGetter readable(BlockGetter level, BlockPos pos) {
        if (level instanceof ServerLevel server && !server.getServer().isSameThread()) {
            return server.getChunkSource().getChunkForLighting(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        }
        return level;
    }

    public static void setChangeListener(Runnable listener) {
        changeListener = listener;
    }

    private static byte slabFlags(BlockState state) {
        if (!state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            return 0;
        }
        SlabType type = state.getValue(BlockStateProperties.SLAB_TYPE);
        return type == SlabType.BOTTOM ? BOTTOM_SLAB : type == SlabType.TOP ? TOP_SLAB : 0;
    }

    /**
     * Sets the bottom/top slab bits of every state (they never change once blocks are registered). Called at common
     * setup, before any world exists; reclassify keeps them up to date as well.
     */
    public static void initSlabFlags() {
        synchronized (LOCK) {
            for (net.minecraft.world.level.block.Block block : ForgeRegistries.BLOCKS) {
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    SlabSupportState s = (SlabSupportState) state;
                    byte flags = s.terraslabs$flags();
                    s.terraslabs$setFlags((byte) ((flags & (SUPPORT_MASK | FENCE)) | slabFlags(state)));
                }
            }
        }
    }

    // ---- classification -------------------------------------------------------------------------------------------

    /**
     * Recomputes every state's kind. Called after tags load and after the server config loads (both sides). Tag
     * membership is a property of the block, so it is looked up once per block rather than once per state; the result
     * is the same as asking each state. If anything changed, the change listener runs afterwards (outside the lock).
     */
    public static void reclassify() {
        boolean changed;
        synchronized (LOCK) {
            changed = reclassifyLocked();
        }
        Runnable listener = changeListener;
        if (changed && listener != null) {
            listener.run();
        }
    }

    private static boolean reclassifyLocked() {
        boolean lights = TerraSlabsConfig.getOr(TerraSlabsConfig.LIGHTS_ON_SLABS::get, true);
        boolean plants = TerraSlabsConfig.getOr(TerraSlabsConfig.PLANTS_ON_SLABS::get, true);
        boolean decorations = TerraSlabsConfig.getOr(TerraSlabsConfig.DECORATIONS_ON_SLABS::get, true);
        BlockList extraNever = BlockList.of(TerraSlabsConfig.getOr(TerraSlabsConfig.NEVER_OFFSET::get, List.of()));
        BlockList extraStacks = BlockList.of(TerraSlabsConfig.getOr(TerraSlabsConfig.EXTRA_STACKS::get, List.of()));
        BlockList extraLowers = BlockList.of(TerraSlabsConfig.getOr(TerraSlabsConfig.EXTRA_LOWERS::get, List.of()));
        BlockList extraRaises = BlockList.of(TerraSlabsConfig.getOr(TerraSlabsConfig.EXTRA_RAISES::get, List.of()));
        int count = 0;
        boolean changed = false;
        for (net.minecraft.world.level.block.Block block : ForgeRegistries.BLOCKS) {
            Holder.Reference<net.minecraft.world.level.block.Block> holder = block.builtInRegistryHolder();
            boolean byFacing = holder.is(BY_FACING);
            BlockTagFlags tags = new BlockTagFlags(holder.is(NEVER) || extraNever.contains(holder), holder.is(STACKS) || extraStacks.contains(holder),
                    byFacing, holder.is(LOWERS) || extraLowers.contains(holder), holder.is(RAISES) || extraRaises.contains(holder),
                    byFacing ? attachProperty(block) : null);
            boolean fence = block instanceof FenceBlock;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                byte kind = classify(state, tags, lights, plants, decorations);
                byte flags = (byte) (kind | slabFlags(state) | (fence && (kind & LOWER) != 0 ? FENCE : 0));
                SlabSupportState s = (SlabSupportState) state;
                if (s.terraslabs$flags() != flags) {
                    s.terraslabs$setFlags(flags);
                    s.terraslabs$setShapeCache(null);
                    changed = true;
                }
                if (kind != 0) {
                    count++;
                }
            }
        }
        active = count > 0;
        rails = lights;
        Map<net.minecraft.world.level.block.Block, BlockState> resolved = new IdentityHashMap<>();
        EQUIVALENT_IDS.forEach((slab, full) -> putEquivalent(resolved, slab, full));
        for (String entry : TerraSlabsConfig.getOr(TerraSlabsConfig.SLAB_EQUIVALENTS::get, List.<String>of())) {
            int eq = entry.indexOf('=');
            if (eq > 0) {
                putEquivalent(resolved, entry.substring(0, eq).trim(), entry.substring(eq + 1).trim());
            }
        }
        equivalents = resolved;
        LOGGER.debug("TerraSlabs: {} block states can sit on or hang from slabs", count);
        return changed;
    }

    @Nullable
    private static Property<?> attachProperty(net.minecraft.world.level.block.Block block) {
        Property<?> property = block.getStateDefinition().getProperty("face");
        if (property == null) {
            property = block.getStateDefinition().getProperty("facing");
        }
        return property != null ? property : block.getStateDefinition().getProperty("hanging");
    }

    private static void putEquivalent(Map<net.minecraft.world.level.block.Block, BlockState> resolved, String slab, String full) {
        ResourceLocation slabId = ResourceLocation.tryParse(slab);
        ResourceLocation fullId = ResourceLocation.tryParse(full);
        if (slabId != null && fullId != null && ForgeRegistries.BLOCKS.containsKey(slabId) && ForgeRegistries.BLOCKS.containsKey(fullId)) {
            resolved.put(ForgeRegistries.BLOCKS.getValue(slabId), ForgeRegistries.BLOCKS.getValue(fullId).defaultBlockState());
        }
    }

    /** A server-config list of block ids and #tags (unknown ids are ignored, so absent mods cost nothing). */
    private record BlockList(java.util.Set<net.minecraft.world.level.block.Block> blocks, List<TagKey<net.minecraft.world.level.block.Block>> tags) {
        static BlockList of(List<? extends String> entries) {
            java.util.Set<net.minecraft.world.level.block.Block> blocks = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            List<TagKey<net.minecraft.world.level.block.Block>> tags = new ArrayList<>();
            for (String entry : entries) {
                boolean tag = entry.startsWith("#");
                ResourceLocation id = ResourceLocation.tryParse(tag ? entry.substring(1) : entry);
                if (id == null) {
                    continue;
                }
                if (tag) {
                    tags.add(BlockTags.create(id));
                } else if (ForgeRegistries.BLOCKS.containsKey(id)) {
                    blocks.add(ForgeRegistries.BLOCKS.getValue(id));
                }
            }
            return new BlockList(blocks, tags);
        }

        boolean contains(Holder.Reference<net.minecraft.world.level.block.Block> holder) {
            if (blocks.contains(holder.value())) {
                return true;
            }
            for (TagKey<net.minecraft.world.level.block.Block> tag : tags) {
                if (holder.is(tag)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** A block's membership in the TerraSlabs tags, and its "facing" property (for attached_by_facing blocks). */
    private record BlockTagFlags(boolean never, boolean stacks, boolean byFacing, boolean lowers, boolean raises,
                                 @Nullable Property<?> facing) {
    }

    private static byte classify(BlockState state, BlockTagFlags tags, boolean lights, boolean plants, boolean decorations) {
        if (tags.never) {
            return 0;
        }
        byte stack = tags.stacks ? STACK : 0;
        if (tags.byFacing) {
            String value = tags.facing == null ? null : valueName(state, tags.facing);
            if (value == null) {
                return 0;
            }
            return switch (value) {
                case "up", "floor", "false" -> (byte) (LOWER | stack);
                case "down", "ceiling" -> (byte) (RAISE | stack);
                case "true" -> (byte) (RAISE | STACK); // hanging=true, like a hanging lantern
                default -> 0;
            };
        }
        if (tags.lowers) {
            return (byte) (LOWER | stack);
        }
        if (tags.raises) {
            return (byte) (RAISE | stack);
        }
        net.minecraft.world.level.block.Block b = state.getBlock();
        if (decorations) {
            byte kind = classifyDecoration(state, b);
            if (kind >= 0) {
                return kind;
            }
        }
        if (lights) {
            if (b instanceof TorchBlock) {
                // Wall torches extend TorchBlock and are attached sideways.
                return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? 0 : LOWER;
            }
            if (b instanceof LanternBlock) {
                return state.getValue(LanternBlock.HANGING) ? (byte) (RAISE | STACK) : LOWER;
            }
            if (b instanceof AbstractCandleBlock) {
                return LOWER;
            }
            if (b instanceof ChainBlock) {
                return state.getValue(ChainBlock.AXIS) == Direction.Axis.Y ? (byte) (LOWER | RAISE | STACK) : 0;
            }
            if (b instanceof RodBlock || b instanceof AmethystClusterBlock) {
                Direction facing = state.getValue(BlockStateProperties.FACING);
                return facing == Direction.UP ? LOWER : facing == Direction.DOWN ? RAISE : 0;
            }
            if (b instanceof FlowerPotBlock || b instanceof CarpetBlock) {
                return LOWER;
            }
            // Redstone: wire, repeaters, comparators, pressure plates, floor/ceiling buttons and levers.
            if (b instanceof RedStoneWireBlock || b instanceof DiodeBlock || b instanceof BasePressurePlateBlock) {
                return LOWER;
            }
            if (b instanceof FaceAttachedHorizontalDirectionalBlock) {
                AttachFace face = state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE);
                return face == AttachFace.FLOOR ? LOWER : face == AttachFace.CEILING ? RAISE : 0;
            }
            if (b instanceof BaseRailBlock) {
                return (byte) (LOWER | RAIL);
            }
            // Lecterns, fences, walls and gates. Chests stay at full height: pipes and cables beside them would not line up.
            if (b instanceof LecternBlock || b instanceof FenceGateBlock) {
                return LOWER;
            }
            if (b instanceof FenceBlock || b instanceof WallBlock) {
                return (byte) (LOWER | STACK);
            }
        }
        if (plants) {
            if (b instanceof SaplingBlock || b instanceof AzaleaBlock || b instanceof FungusBlock) {
                return 0; // trees and huge fungi must not grow out of a slab
            }
            if (b instanceof DoublePlantBlock || b instanceof SugarCaneBlock || b instanceof CactusBlock
                    || b instanceof BambooStalkBlock || b instanceof BambooSaplingBlock
                    || b instanceof TwistingVinesBlock || b instanceof TwistingVinesPlantBlock
                    || b instanceof KelpBlock || b instanceof KelpPlantBlock) {
                return (byte) (LOWER | STACK);
            }
            if (b instanceof WeepingVinesBlock || b instanceof WeepingVinesPlantBlock
                    || b instanceof CaveVinesBlock || b instanceof CaveVinesPlantBlock) {
                return (byte) (RAISE | STACK);
            }
            if (b instanceof SporeBlossomBlock || b instanceof HangingRootsBlock) {
                return RAISE;
            }
            if (b instanceof BushBlock) {
                return LOWER;
            }
            if (b instanceof BaseCoralPlantTypeBlock && !(b instanceof BaseCoralWallFanBlock)) {
                return LOWER;
            }
        }
        return 0;
    }

    /**
     * Vanilla decorations that would otherwise float half a block above a bottom slab or could not hang under a top slab.
     * Returns -1 for blocks that are not one of them. Signs, banners, heads and bells are drawn by block-entity renderers,
     * which BlockEntityRenderDispatcherMixin moves with the block.
     */
    private static byte classifyDecoration(BlockState state, net.minecraft.world.level.block.Block b) {
        if (b instanceof PointedDripstoneBlock) {
            Direction tip = state.getValue(PointedDripstoneBlock.TIP_DIRECTION);
            return tip == Direction.UP ? (byte) (LOWER | STACK) : (byte) (RAISE | STACK);
        }
        if (b instanceof BigDripleafBlock || b instanceof BigDripleafStemBlock) {
            return (byte) (LOWER | STACK);
        }
        // Standing variants only: wall signs, wall banners and wall heads are separate classes.
        if (b instanceof StandingSignBlock || b instanceof BannerBlock || b instanceof SkullBlock) {
            return LOWER;
        }
        if (b instanceof CeilingHangingSignBlock) {
            return RAISE;
        }
        if (b instanceof BellBlock) {
            net.minecraft.world.level.block.state.properties.BellAttachType attach = state.getValue(BellBlock.ATTACHMENT);
            return attach == net.minecraft.world.level.block.state.properties.BellAttachType.FLOOR ? LOWER
                    : attach == net.minecraft.world.level.block.state.properties.BellAttachType.CEILING ? RAISE : 0;
        }
        if (b instanceof CakeBlock || b instanceof TurtleEggBlock || b instanceof SnifferEggBlock) {
            return LOWER;
        }
        return -1;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, net.minecraft.world.level.block.state.properties.Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** Whether rails may rest on slabs (follows the lights-on-slabs setting). */
    public static boolean railsOnSlabs() {
        return rails;
    }

    // ---- support geometry ------------------------------------------------------------------------------------------

    /** slab_type=bottom (vanilla, modded or TerraSlabs slab). One cached bit, see the class comment. */
    public static boolean isBottomSlab(BlockState state) {
        return (((SlabSupportState) state).terraslabs$flags() & BOTTOM_SLAB) != 0;
    }

    /** slab_type=top. One cached bit, see the class comment. */
    public static boolean isTopSlab(BlockState state) {
        return (((SlabSupportState) state).terraslabs$flags() & TOP_SLAB) != 0;
    }

    /** What a slab stands in for when asking whether something survives on it. */
    public static BlockState fullEquivalent(BlockState slab) {
        if (slab.getBlock() instanceof TerrainSlabBlock terrain) {
            return terrain.sourceState(slab);
        }
        BlockState equivalent = equivalents.get(slab.getBlock());
        if (equivalent != null) {
            return equivalent;
        }
        BlockState full = slab.setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE);
        return full.hasProperty(BlockStateProperties.WATERLOGGED) ? full.setValue(BlockStateProperties.WATERLOGGED, false) : full;
    }

    public static boolean isLowered(BlockGetter level, BlockPos pos, byte kind) {
        return slabBelow(level, pos, kind) != NO_SLAB;
    }

    /** The y of the bottom slab a lowered block (or the stack it is part of) stands on, or NO_SLAB. Never waits for a chunk. */
    static int slabBelow(BlockGetter level, BlockPos pos, byte kind) {
        if ((kind & LOWER) == 0) {
            return NO_SLAB;
        }
        level = readable(level, pos);
        if (level == null) {
            return NO_SLAB;
        }
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 0; i < MAX_STACK; i++) {
            BlockState below = level.getBlockState(cursor.move(Direction.DOWN));
            if (isBottomSlab(below)) {
                return cursor.getY();
            }
            byte belowKind = kind(below);
            if ((kind & STACK) == 0 || (belowKind & LOWER) == 0) {
                return NO_SLAB;
            }
            kind = belowKind;
            if (i == 0) {
                level = fullView(level);
            }
        }
        return NO_SLAB;
    }

    /** Whether a raised block (or the stack it is part of) hangs under a top slab. Never waits for a chunk. */
    public static boolean isRaised(BlockGetter level, BlockPos pos, byte kind) {
        if ((kind & RAISE) == 0) {
            return false;
        }
        level = readable(level, pos);
        if (level == null) {
            return false;
        }
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 0; i < MAX_STACK; i++) {
            BlockState above = level.getBlockState(cursor.move(Direction.UP));
            if (isTopSlab(above)) {
                return true;
            }
            byte aboveKind = kind(above);
            if ((kind & STACK) == 0 || (aboveKind & RAISE) == 0) {
                return false;
            }
            kind = aboveKind;
            if (i == 0) {
                level = fullView(level);
            }
        }
        return false;
    }

    /** -0.5 when lowered, +0.5 when raised, else 0. Safe on any thread, see {@link #readable}. */
    public static double yOffset(BlockState state, BlockGetter level, BlockPos pos) {
        byte kind = kind(state);
        if (kind == 0 || level == null || pos == null) {
            return 0;
        }
        if (isLowered(level, pos, kind)) {
            return -0.5;
        }
        return isRaised(level, pos, kind) ? 0.5 : 0;
    }

    /**
     * Client: a slab or stacked block changed, which moves everything stacked on it. Only the sections around the change
     * are re-meshed by themselves, so ask for the top of the stack as well.
     */
    public static void redrawStack(Level level, BlockPos pos, BlockState oldState, BlockState newState) {
        byte flags = (byte) (((SlabSupportState) oldState).terraslabs$flags() | ((SlabSupportState) newState).terraslabs$flags());
        if ((flags & (BOTTOM_SLAB | STACK)) == 0 || (oldState.getBlock() == newState.getBlock() && isBottomSlab(oldState) == isBottomSlab(newState))) {
            return;
        }
        BlockPos.MutableBlockPos top = pos.mutable();
        int height = 0;
        while (height < MAX_STACK && (kind(level.getBlockState(top.move(Direction.UP))) & LOWER) != 0) {
            height++;
        }
        if (height > 1) {
            BlockState state = level.getBlockState(top.move(Direction.DOWN));
            level.sendBlockUpdated(top, state, state, 0);
        }
    }

    // ---- hooks -----------------------------------------------------------------------------------------------------

    /** canSurvive returned false: would the block survive if the slab it rests on were its full block? */
    public static boolean canSurviveOnSlab(BlockState state, LevelReader level, BlockPos pos) {
        byte kind = kind(state);
        if ((kind & LOWER) != 0) {
            BlockPos below = pos.below();
            BlockState slab = level.getBlockState(below);
            if (isBottomSlab(slab)) {
                return state.getBlock().canSurvive(state, new SubstitutingLevelReader(level, below, fullEquivalent(slab)), pos);
            }
        }
        if ((kind & RAISE) != 0) {
            BlockPos above = pos.above();
            BlockState slab = level.getBlockState(above);
            if (isTopSlab(slab)) {
                return state.getBlock().canSurvive(state, new SubstitutingLevelReader(level, above, fullEquivalent(slab)), pos);
            }
        }
        return false;
    }

    // ---- survival guard ---------------------------------------------------------------------------------------------

    /**
     * Some blocks (Let's Do BeachParty's seashells, for one) ask {@code this.canSurvive(...)} from their own neighborChanged
     * or tick, which calls the Block method and skips the BlockState hook above, and then destroy themselves. While such a
     * call runs for a block that can rest on slabs, its position is remembered here, and Level.destroyBlock/removeBlock
     * (LevelMixin) refuse to remove it if the block survives on the slab it rests on.
     */
    private static final ThreadLocal<BlockPos> GUARDED = new ThreadLocal<>();
    /** Number of guards open on any thread: lets the Level hooks skip the thread-local read when it is 0. */
    private static final AtomicInteger OPEN_GUARDS = new AtomicInteger();

    /** Opens a guard for pos; pass the result to {@link #guardEnd}. */
    @Nullable
    public static BlockPos guardBegin(BlockPos pos) {
        BlockPos previous = GUARDED.get();
        GUARDED.set(pos.immutable());
        OPEN_GUARDS.incrementAndGet();
        return previous;
    }

    public static void guardEnd(@Nullable BlockPos previous) {
        OPEN_GUARDS.decrementAndGet();
        GUARDED.set(previous);
    }

    /**
     * Whether removing the block at pos must be refused: a guard is open for exactly that position, the block's own
     * canSurvive (without the slab hook) says no, and it would survive if the slab it rests on were its full block. So a
     * block that removes itself for any other reason, or whose slab is really gone, is still removed.
     */
    public static boolean refuseRemoval(Level level, BlockPos pos) {
        if (OPEN_GUARDS.get() == 0 || !pos.equals(GUARDED.get())) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return kind(state) != 0 && !state.getBlock().canSurvive(state, level, pos) && canSurviveOnSlab(state, level, pos);
    }

    /** updateShape ran on a block that can sit on or hang from slabs. */
    public static BlockState afterUpdateShape(BlockState state, BlockState result, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos) {
        if ((((SlabSupportState) result).terraslabs$flags() & FENCE) != 0) {
            return SlabFences.connect(result, level, pos);
        }
        return result.isAir() || result.getBlock() instanceof LiquidBlock ? keepOnSlab(state, result, direction, neighbor, level, pos) : result;
    }

    /**
     * updateShape turned the block into air because its support "can't" hold it. If that support is a slab it rests on
     * and the block survives there, keep it.
     */
    private static BlockState keepOnSlab(BlockState state, BlockState result, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos) {
        byte kind = kind(state);
        boolean support = (direction == Direction.DOWN && (kind & LOWER) != 0 && isBottomSlab(neighbor))
                || (direction == Direction.UP && (kind & RAISE) != 0 && isTopSlab(neighbor));
        if (!support || !canSurviveOnSlab(state, level, pos)) {
            return result;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return state;
    }

    /**
     * Shapes already moved for one state: identity of the input shape plus direction -> moved shape. Immutable and
     * replaced as a whole. Several entries, because the outline, collision, visual and interaction shapes of one state
     * often differ (fences, walls, gates, lecterns); a single slot was evicted by each in turn and rebuilt on every
     * collision query.
     */
    private static final class ShapeCache {
        private final VoxelShape[] in;
        private final boolean[] up;
        private final VoxelShape[] out;

        private ShapeCache(VoxelShape[] in, boolean[] up, VoxelShape[] out) {
            this.in = in;
            this.up = up;
            this.out = out;
        }

        @Nullable
        VoxelShape find(VoxelShape shape, boolean raised) {
            for (int i = 0; i < in.length; i++) {
                if (in[i] == shape && up[i] == raised) {
                    return out[i];
                }
            }
            return null;
        }

        static ShapeCache with(@Nullable ShapeCache cache, VoxelShape shape, boolean raised, VoxelShape moved) {
            int n = cache == null ? 0 : cache.in.length;
            VoxelShape[] in = cache == null ? new VoxelShape[1] : Arrays.copyOf(cache.in, n + 1);
            boolean[] up = cache == null ? new boolean[1] : Arrays.copyOf(cache.up, n + 1);
            VoxelShape[] out = cache == null ? new VoxelShape[1] : Arrays.copyOf(cache.out, n + 1);
            in[n] = shape;
            up[n] = raised;
            out[n] = moved;
            return new ShapeCache(in, up, out);
        }
    }

    public static VoxelShape offsetShape(BlockState state, VoxelShape shape, BlockGetter level, BlockPos pos) {
        if (shape.isEmpty()) {
            return shape;
        }
        double dy = yOffset(state, level, pos);
        if (dy == 0) {
            return shape;
        }
        boolean raised = dy > 0;
        SlabSupportState s = (SlabSupportState) state;
        Object cached = s.terraslabs$shapeCache();
        if (cached == UNCACHEABLE) {
            return shape.move(0, dy, 0);
        }
        ShapeCache cache = (ShapeCache) cached;
        if (cache != null) {
            VoxelShape hit = cache.find(shape, raised);
            if (hit != null) {
                return hit;
            }
        }
        VoxelShape moved = shape.move(0, dy, 0);
        // A block that builds new shapes on every call would fill the cache with garbage: stop caching it.
        s.terraslabs$setShapeCache(cache != null && cache.in.length >= MAX_CACHED_SHAPES ? UNCACHEABLE : ShapeCache.with(cache, shape, raised, moved));
        return moved;
    }

    /**
     * Most of a lowered block's shape lies inside the slab's cell, which a normal ray trace never asks the lowered
     * block about. Re-trace through slab cells up to the vanilla hit so those parts can be targeted.
     */
    public static HitResult extendPick(Entity entity, HitResult result, double distance, float partialTicks) {
        if (!active) {
            return result;
        }
        Vec3 from = entity.getEyePosition(partialTicks);
        Vec3 to = result.getType() == HitResult.Type.MISS ? from.add(entity.getViewVector(partialTicks).scale(distance)) : result.getLocation();
        BlockHitResult hit = traceSlabNeighbours(entity.level(), from, to, (state, level, pos) -> state.getShape(level, pos));
        return hit != null ? hit : result;
    }

    /** The same for a ClipContext ray trace (used for mods that trace on their own, like Jade). */
    public static BlockHitResult extendClip(BlockGetter level, ClipContext context, BlockHitResult result) {
        if (!active || result == null) {
            return result;
        }
        Vec3 to = result.getType() == HitResult.Type.MISS ? context.getTo() : result.getLocation();
        BlockHitResult hit = traceSlabNeighbours(level, context.getFrom(), to, context::getBlockShape);
        return hit != null ? hit : result;
    }

    private interface ShapeGetter {
        VoxelShape get(BlockState state, BlockGetter level, BlockPos pos);
    }

    private static BlockHitResult traceSlabNeighbours(BlockGetter level, Vec3 from, Vec3 to, ShapeGetter shapes) {
        return BlockGetter.traverseBlocks(from, to, level, (getter, cell) -> {
            BlockState state = getter.getBlockState(cell);
            if (isBottomSlab(state)) {
                return clipNeighbour(getter, cell.above(), LOWER, from, to, shapes);
            }
            if (isTopSlab(state)) {
                return clipNeighbour(getter, cell.below(), RAISE, from, to, shapes);
            }
            return null;
        }, getter -> null);
    }

    private static BlockHitResult clipNeighbour(BlockGetter level, BlockPos pos, byte needed, Vec3 from, Vec3 to, ShapeGetter shapes) {
        BlockState state = level.getBlockState(pos);
        if ((kind(state) & needed) == 0) {
            return null;
        }
        return shapes.get(state, level, pos).clip(from, to, pos);
    }
}
