package com.xiaoming.hunterwildcard.block;

import com.mojang.serialization.MapCodec;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.wildcard.rules.PortalRule;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * The rift gate of the Portals wildcard: one block at the feet position, drawn two blocks tall by
 * {@code RiftGateRenderer} (a swirling oval that always faces the viewer, a pulsing core and a beam).
 *
 * <ul>
 *   <li>No collision and no outline; indestructible, unpushable, no drops, no item.</li>
 *   <li>Only placed into air, so nothing the world had is ever replaced.</li>
 *   <li>Removes itself once the Portals wildcard no longer owns it, which also cleans up gates left behind by a
 *       crash or restart as soon as their chunk ticks.</li>
 *   <li>{@link #COLOR} picks one of {@link #COLORS}; both gates of a pair share it.</li>
 * </ul>
 */
public final class RiftGate {
    public static final IntegerProperty COLOR = IntegerProperty.create("color", 0, 5);
    /** Lime, magenta, cyan, amber, violet, mint. */
    public static final int[] COLORS = {0xD4FF2A, 0xFF2E7A, 0x3DE0FF, 0xFFB12A, 0xA66BFF, 0x4DFFB0};

    private static final ResourceKey<Block> KEY = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "rift_gate"));
    public static final GateBlock BLOCK = Registry.register(BuiltInRegistries.BLOCK, KEY, new GateBlock(BlockBehaviour.Properties.of()
            .setId(KEY).noCollision().noOcclusion().noLootTable().strength(-1.0F, 3_600_000.0F)
            .pushReaction(PushReaction.BLOCK).lightLevel(state -> 13).sound(SoundType.AMETHYST)));
    public static final BlockEntityType<GateEntity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "rift_gate"), FabricBlockEntityTypeBuilder.create(GateEntity::new, BLOCK).build());

    private RiftGate() {
    }

    /** Touching the class registers the block; call once from mod init. */
    public static void register() {
        HunterWildcardMod.LOGGER.info("Rift gate registered.");
    }

    public static int color(BlockState state) {
        return COLORS[state.getValue(COLOR) % COLORS.length];
    }

    public static final class GateBlock extends BaseEntityBlock {
        private static final MapCodec<GateBlock> CODEC = simpleCodec(GateBlock::new);

        public GateBlock(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(COLOR, 0));
        }

        @Override
        protected MapCodec<? extends BaseEntityBlock> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(COLOR);
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.INVISIBLE;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return Shapes.empty();
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new GateEntity(pos, state);
        }

        @Override
        public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return createTickerHelper(type, ENTITY, level.isClientSide() ? GateEntity::clientTick : GateEntity::serverTick);
        }
    }

    public static final class GateEntity extends BlockEntity {
        /** Client only: game time the gate was first drawn, for the opening animation. */
        public long openedAt = Long.MIN_VALUE;

        public GateEntity(BlockPos pos, BlockState state) {
            super(ENTITY, pos, state);
        }

        static void serverTick(Level level, BlockPos pos, BlockState state, GateEntity gate) {
            if (level.getGameTime() % 20 == 0 && !PortalRule.isManagedRift(level, pos)) {
                level.removeBlock(pos, false);
            }
        }

        /** Particles drawn into the core: purple portal motes, a ring of the pair colour and a few sparks. */
        static void clientTick(Level level, BlockPos pos, BlockState state, GateEntity gate) {
            if (gate.openedAt == Long.MIN_VALUE) {
                gate.openedAt = level.getGameTime();
            }
            RandomSource random = level.getRandom();
            double cx = pos.getX() + 0.5, cy = pos.getY() + 1.0, cz = pos.getZ() + 0.5;
            // The portal particle flies from (x + d, y + d, z + d) back to (x, y, z): it is pulled into the core.
            for (int i = 0; i < 2; i++) {
                double a = random.nextDouble() * Math.PI * 2.0;
                double r = 0.9 + random.nextDouble() * 0.5;
                level.addParticle(ParticleTypes.PORTAL, cx, cy, cz, Math.cos(a) * r, (random.nextDouble() - 0.5) * 1.8, Math.sin(a) * r);
            }
            long t = level.getGameTime();
            double spin = t * 0.35;
            DustParticleOptions dust = new DustParticleOptions(color(state), 0.9F);
            for (int arm = 0; arm < 2; arm++) {
                double a = spin + arm * Math.PI;
                double h = ((t + arm * 10) % 20) / 20.0 * 2.0 - 1.0;
                double r = 0.55 * Math.sqrt(Math.max(0.0, 1.0 - h * h * 0.8));
                level.addParticle(dust, cx + Math.cos(a) * r, cy + h, cz + Math.sin(a) * r, 0.0, 0.0, 0.0);
            }
            if (random.nextInt(6) == 0) {
                level.addParticle(ParticleTypes.END_ROD, cx, cy, cz, (random.nextDouble() - 0.5) * 0.12, 0.06 + random.nextDouble() * 0.06, (random.nextDouble() - 0.5) * 0.12);
            }
        }
    }
}
