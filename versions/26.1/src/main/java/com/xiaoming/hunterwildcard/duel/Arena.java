package com.xiaoming.hunterwildcard.duel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.duel.ArenaLayout.Piece;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The duel arena. It lives in its own void dimension ({@code hunterwildcard:arena},
 * defined in the 26.x data pack), so it never touches the players' world and
 * needs no setup: it is built from {@link ArenaLayout} the first time a duel
 * needs it in a session, rebuilt when the blueprint version changes, and
 * restored after every duel (placed blocks, fluids, drops and the collapsed
 * rings are all reset). Outside creative mode its blocks cannot be broken.
 *
 * <p>If the dimension is missing (the data pack was removed), the arena falls
 * back to the overworld sky above the world spawn.</p>
 *
 * <p>Holds the per-session state of the arena: where the state file
 * {@code hunterwildcard_arena.json} lives in the world folder and which
 * blueprint version it records, whether the arena was already checked in this
 * session, and which floor columns the collapse of the running duel has
 * marked or dropped. All of it is reset when a server starts.</p>
 *
 * <p>Ported from the PlayerSwap mod (MIT licence, same authors).</p>
 */
public final class Arena {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "arena"));
    private static final BlockPos HOME = new BlockPos(0, 100, 0);
    private static final int FALLBACK_Y = 240;
    private static final String STATE_FILE = "hunterwildcard_arena.json";

    private static Path stateFile;
    /** Blueprint version recorded in the state file, or -1 when there is none. */
    private static int storedVersion = -1;
    private static boolean verified;
    private static boolean warnedFallback;
    /** Floor columns already warned / dropped by the collapse of the running duel (packed x/z offsets). */
    private static final Set<Long> WARNED = new HashSet<>();
    private static final Set<Long> DROPPED = new HashSet<>();

    private Arena() {
    }

    // ---------------------------------------------------------------- lifecycle

    /** Hooks the arena into the server lifecycle and protects its blocks; call once from the mod initializer. */
    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(Arena::onServerStarted);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> allowBreak(level, player));
    }

    public static void onServerStarted(MinecraftServer server) {
        stateFile = server.getWorldPath(LevelResource.ROOT).resolve(STATE_FILE);
        storedVersion = readStoredVersion(stateFile);
        verified = false;
        warnedFallback = false;
        WARNED.clear();
        DROPPED.clear();
    }

    /**
     * Arena blocks cannot be broken outside creative mode: the arena is
     * restored after every duel, so blocks placed there need no breaking.
     */
    private static boolean allowBreak(Level level, Player player) {
        if (!isArenaLevel(level) || player.isCreative()) {
            return true;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendSystemMessage(
                    HunterWildcardText.translatable("msg.arena.protected").withStyle(ChatFormatting.RED), true);
        }
        return false;
    }

    // ---------------------------------------------------------------- where

    public static ServerLevel level(MinecraftServer server) {
        ServerLevel level = server.getLevel(DIMENSION);
        if (level != null) {
            return level;
        }
        if (!warnedFallback) {
            warnedFallback = true;
            HunterWildcardMod.LOGGER.warn("Dimension {} is missing (data pack disabled?); the arena uses the overworld sky.",
                    DIMENSION.identifier());
        }
        return server.overworld();
    }

    public static BlockPos center(MinecraftServer server) {
        if (server.getLevel(DIMENSION) != null) {
            return HOME;
        }
        BlockPos spawn = server.overworld().getRespawnData().pos();
        return new BlockPos(spawn.getX(), FALLBACK_Y, spawn.getZ());
    }

    public static boolean isArenaLevel(Level level) {
        return level != null && level.dimension().equals(DIMENSION);
    }

    /** Horizontal containment: inside the floor plus a little slack, never the stands. */
    public static boolean contains(BlockPos center, double x, double z) {
        double dx = x - (center.getX() + 0.5);
        double dz = z - (center.getZ() + 0.5);
        return dx * dx + dz * dz <= ArenaLayout.BOUNDARY * ArenaLayout.BOUNDARY;
    }

    public static boolean fellOff(BlockPos center, double y) {
        return y < center.getY() - ArenaLayout.FALL_LIMIT;
    }

    /** Pulls a position back inside the floor (used when leaving the floor is not a loss). */
    public static Vec3 clamp(BlockPos center, Vec3 position) {
        double cx = center.getX() + 0.5;
        double cz = center.getZ() + 0.5;
        double dx = position.x - cx;
        double dz = position.z - cz;
        double d = Math.sqrt(dx * dx + dz * dz);
        double max = ArenaLayout.R - 1.0;
        if (d <= max) {
            return new Vec3(position.x, center.getY(), position.z);
        }
        return new Vec3(cx + dx / d * max, center.getY(), cz + dz / d * max);
    }

    /** Start pad of side A ({@code side < 0}, west) or B (east). */
    public static Vec3 spawnSpot(BlockPos center, int side) {
        return new Vec3(center.getX() + Integer.signum(side) * ArenaLayout.SPAWN_OFFSET + 0.5, center.getY(),
                center.getZ() + 0.5);
    }

    /** Fighters face each other: A looks east, B looks west. */
    public static float spawnYaw(int side) {
        return side < 0 ? -90.0F : 90.0F;
    }

    /** A seat on the top tier of the stands, looking at the centre; {@code index} spreads players around. */
    public static Vec3 spectatorSpot(BlockPos center, int index) {
        double angle = Math.toRadians(22.5 * Math.floorMod(index, 16) + 11.25);
        double r = 31.0;
        return new Vec3(center.getX() + 0.5 + Math.cos(angle) * r, center.getY() + 4,
                center.getZ() + 0.5 + Math.sin(angle) * r);
    }

    public static float yawToCenter(BlockPos center, Vec3 from) {
        double dirX = center.getX() + 0.5 - from.x;
        double dirZ = center.getZ() + 0.5 - from.z;
        return (float) Math.toDegrees(Math.atan2(-dirX, dirZ));
    }

    /** Ground level at the overworld spawn (used to send stray players home). */
    public static Vec3 worldSpawnSurface(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        BlockPos spawn = overworld.getRespawnData().pos();
        int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
        return new Vec3(spawn.getX() + 0.5, Math.max(y, overworld.getMinY() + 1), spawn.getZ() + 0.5);
    }

    // ---------------------------------------------------------------- building

    /** Builds the arena once per session (and whenever the blueprint version changed). */
    public static void ensureBuilt(MinecraftServer server) {
        if (verified && storedVersion == ArenaLayout.VERSION) {
            return;
        }
        restore(server);
    }

    /**
     * Puts every block of the bounding box back to the blueprint and removes
     * every non-player entity in it (drops, arrows, falling blocks, mobs).
     * Returns the number of blocks that had to change.
     */
    public static int restore(MinecraftServer server) {
        ServerLevel level = level(server);
        BlockPos c = center(server);
        int changed = restoreBlocks(level, c);
        clearEntities(level, c);
        WARNED.clear();
        DROPPED.clear();
        verified = true;
        writeVersion();
        if (changed > 0) {
            HunterWildcardMod.LOGGER.info("Arena restored in {}: {} blocks changed.", level.dimension().identifier(), changed);
        }
        return changed;
    }

    private static int restoreBlocks(ServerLevel level, BlockPos c) {
        int changed = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -ArenaLayout.EXTENT; dx <= ArenaLayout.EXTENT; dx++) {
            for (int dz = -ArenaLayout.EXTENT; dz <= ArenaLayout.EXTENT; dz++) {
                for (int dy = ArenaLayout.MIN_DY; dy <= ArenaLayout.MAX_DY; dy++) {
                    BlockState want = Palette.STATES.get(ArenaLayout.piece(dx, dy, dz));
                    pos.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    if (level.getBlockState(pos) != want) {
                        level.setBlock(pos, want, Block.UPDATE_CLIENTS);
                        changed++;
                    }
                }
            }
        }
        return changed;
    }

    /** Removes drops, arrows, falling floor blocks and mobs, including what is still falling below the floor. */
    private static void clearEntities(ServerLevel level, BlockPos c) {
        AABB box = new AABB(c.getX() - ArenaLayout.EXTENT, c.getY() + ArenaLayout.MIN_DY - 40.0,
                c.getZ() - ArenaLayout.EXTENT, c.getX() + ArenaLayout.EXTENT + 1.0,
                c.getY() + ArenaLayout.MAX_DY + 1.0, c.getZ() + ArenaLayout.EXTENT + 1.0);
        for (Entity entity : level.getEntities((Entity) null, box, e -> !(e instanceof Player))) {
            entity.discard();
        }
    }

    /** Which block each blueprint piece is built from. */
    private static Block block(Piece piece) {
        return switch (piece) {
            case AIR -> Blocks.AIR;
            case FLOOR -> vanilla("black_concrete");
            case GRID -> vanilla("gray_concrete");
            case HAZARD, MAGENTA -> vanilla("magenta_concrete");
            case LIME -> vanilla("lime_concrete");
            case WHITE -> vanilla("white_concrete");
            case LIGHT -> Blocks.SEA_LANTERN;
            case LIGHT_A -> Blocks.VERDANT_FROGLIGHT;
            case LIGHT_B -> Blocks.PEARLESCENT_FROGLIGHT;
            case GLASS_A -> vanilla("lime_stained_glass");
            case GLASS_B -> vanilla("magenta_stained_glass");
            case GLASS -> vanilla("white_stained_glass");
            case BASE -> Blocks.POLISHED_BLACKSTONE;
            case TRIM -> Blocks.POLISHED_DEEPSLATE;
            case PILLAR -> Blocks.POLISHED_BLACKSTONE_BRICKS;
            case SEAT -> Blocks.SMOOTH_QUARTZ;
            case WALL -> Blocks.DEEPSLATE_TILES;
            case IRON -> Blocks.IRON_BLOCK;
            case BEACON -> Blocks.BEACON;
            case TIP -> Blocks.CRYING_OBSIDIAN;
        };
    }

    /**
     * Coloured blocks are looked up by id: 26.1 has one field per colour
     * ({@code Blocks.BLACK_CONCRETE}) while 26.2 groups them
     * ({@code Blocks.CONCRETE.black()}), but the ids are the same in both.
     */
    private static Block vanilla(String path) {
        Identifier id = Identifier.withDefaultNamespace(path);
        Block block = BuiltInRegistries.BLOCK.getValue(id);
        if (block == Blocks.AIR) {
            HunterWildcardMod.LOGGER.warn("Arena block {} is not registered; air is used instead.", id);
        }
        return block;
    }

    /** Block states of the blueprint, resolved on first use (when the block registry is complete). */
    private static final class Palette {
        static final Map<Piece, BlockState> STATES = build();
        /** Marks floor columns that are about to fall. */
        static final BlockState WARNING = vanilla("red_stained_glass").defaultBlockState();

        private static Map<Piece, BlockState> build() {
            Map<Piece, BlockState> states = new EnumMap<>(Piece.class);
            for (Piece piece : Piece.values()) {
                states.put(piece, block(piece).defaultBlockState());
            }
            return states;
        }
    }

    // ---------------------------------------------------------------- final collapse

    /**
     * Sudden death: the floor falls away ring by ring from the outside in.
     * {@code progress} runs from 0 (collapse starts) to 1 (only the last ring
     * of radius {@link ArenaLayout#COLLAPSE_MIN_RADIUS} is left). Columns are
     * first marked for two seconds, then dropped as falling blocks.
     */
    public static void collapseTick(MinecraftServer server, float progress) {
        ServerLevel level = level(server);
        BlockPos c = center(server);
        double outer = ArenaLayout.R + 1.5;
        double radius = outer - (outer - ArenaLayout.COLLAPSE_MIN_RADIUS) * Mth.clamp(progress, 0.0F, 1.0F);
        double warn = radius - 1.5;
        int dropped = 0;
        for (int dx = -ArenaLayout.R - 1; dx <= ArenaLayout.R + 1; dx++) {
            for (int dz = -ArenaLayout.R - 1; dz <= ArenaLayout.R + 1; dz++) {
                if (!ArenaLayout.isFloorColumn(dx, dz)) {
                    continue;
                }
                double d = ArenaLayout.dist(dx, dz);
                long key = BlockPos.asLong(dx, 0, dz);
                if (d > radius && DROPPED.add(key)) {
                    dropColumn(level, c, dx, dz);
                    dropped++;
                } else if (d > warn && d <= radius && WARNED.add(key)) {
                    BlockPos top = c.offset(dx, -1, dz);
                    if (!level.getBlockState(top).isAir()) {
                        level.setBlock(top, Palette.WARNING, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        if (dropped > 0) {
            level.playSound(null, c.getX() + 0.5, c.getY(), c.getZ() + 0.5, SoundEvents.DEEPSLATE_BREAK,
                    SoundSource.BLOCKS, 1.6F, 0.6F);
        }
    }

    private static void dropColumn(ServerLevel level, BlockPos c, int dx, int dz) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 4; dy >= ArenaLayout.MIN_DY; dy--) {
            pos.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            if (dy == -1) {
                // Only the floor surface falls visibly; the rest just goes, to keep the entity count low.
                FallingBlockEntity falling = FallingBlockEntity.fall(level, pos.immutable(), state);
                falling.disableDrop();
                level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        2, 0.3, 0.1, 0.3, 0.01);
            } else {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    // ---------------------------------------------------------------- state file

    /** Version recorded in the state file; -1 when the file is missing or unreadable (the arena is then rebuilt). */
    private static int readStoredVersion(Path file) {
        if (!Files.exists(file)) {
            return -1;
        }
        try {
            JsonObject state = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonElement version = state.get("version");
            return version != null && version.isJsonPrimitive() && version.getAsJsonPrimitive().isNumber()
                    ? version.getAsInt() : -1;
        } catch (IOException | JsonParseException | IllegalStateException e) {
            HunterWildcardMod.LOGGER.warn("Could not read the arena state {}; the arena is rebuilt before the next duel.",
                    file, e);
            return -1;
        }
    }

    private static void writeVersion() {
        if (stateFile == null || storedVersion == ArenaLayout.VERSION) {
            return;
        }
        JsonObject state = new JsonObject();
        state.addProperty("version", ArenaLayout.VERSION);
        try {
            Files.writeString(stateFile, state.toString(), StandardCharsets.UTF_8);
            storedVersion = ArenaLayout.VERSION;
        } catch (IOException e) {
            HunterWildcardMod.LOGGER.warn("Could not save the arena state {}; the arena is checked again before the next duel.",
                    stateFile, e);
        }
    }
}
