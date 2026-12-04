package com.xiaoming.hunterwildcard.wildcard.rules;

import com.mojang.math.Transformation;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.mixin.BlockDisplayInvoker;
import com.xiaoming.hunterwildcard.mixin.DisplayInvoker;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Supply drops between the two sides.
 *
 * <ul>
 *   <li>The shop's Supply Flare calls one chest near its user through the same path ({@link #callDrop}), without blaze
 *       rods, ender pearls and obsidian; those drops are ticked by the server tick rather than by a running card.</li>
 *   <li>The loot of every chest is rolled when the drop is announced, so the HUD shows its high-value items twenty
 *       seconds ahead (see SupplyDropsClient).</li>
 *   <li>Announced and unopened drops are marked by a gold beam the client draws; nothing is placed in the world.
 *       The beacon and nine iron blocks this used to build could be mined, left holes and replaced the Nether's
 *       bedrock roof.</li>
 *   <li>A landed, unopened chest glows like an entity with the Glowing effect, visible through walls. Vanilla only
 *       outlines entities, so a glowing copy of the chest (a block display) one percent larger covers it; players
 *       see the chest itself glow. It goes when the chest is opened, emptied or removed, and copies left
 *       by a crash remove themselves when loaded.</li>
 *   <li>Landing spots are open ground: no tree tops, no water, never the Nether roof; the whole fall must be clear.</li>
 *   <li>Only the chest this drop placed is ever filled or removed, never a chest someone built nearby.</li>
 *   <li>When a drop is announced, every player in the field in its dimension gets one parachute
 *       ({@link SupplyParachute}) leading to it. Unused parachutes are taken back once a chest of that drop is
 *       opened, the drop is gone, or the card ends.</li>
 *   <li>Every chest holds some of the route to the End (blaze rods, ender pearls, obsidian, flint and steel) and
 *       more often a piece of diamond gear.</li>
 * </ul>
 */
public class SupplyDropRule implements WildcardRule {
    private static final int SCATTER_RADIUS = 6;
    private static final int MAX_CHESTS = 4;
    private static final int ANNOUNCE_LEAD_TICKS = 20 * 20;
    private static final int DROP_HEIGHT = 44;
    private static final int MIN_CLEAR_FALL = 8;
    private static final int MAX_FALL_TICKS = 220;
    private static final int LANDING_BEAM_TICKS = 20 * 20;
    /** An opened chest is left as an ordinary chest after this long. */
    private static final int OPENED_TRACK_TICKS = 5 * 60 * 20;
    private static final int RESEND_INTERVAL_TICKS = 100;
    /** Blocks round a drop's spot, measured flat, within which a player is not shown its particles. */
    private static final double MARKER_CLEARANCE = 3.0;
    private static final int GLOW_COLOR = 0xFFC832;
    private static final String GLOW_TAG = "hunterwildcard_supply_glow";
    /** Parachutes are taken back this often (and at once when a chest is opened). */
    private static final int RECLAIM_INTERVAL_TICKS = 10;
    private static int nextDropId;
    private static final List<ActiveDrop> ACTIVE_DROPS = new ArrayList<>();
    private static final List<Announced> ANNOUNCED = new ArrayList<>();
    /** Drops called with a Supply Flare from the shop: they do not belong to a running card, so they tick here. */
    private static final List<CalledDrop> CALLED = new ArrayList<>();
    private static final Set<UUID> GLOW_DISPLAYS = new HashSet<>();
    private static final Set<ResourceKey<Level>> SHOWN_DIMENSIONS = new HashSet<>();
    private static final Map<ResourceKey<Level>, List<HunterWildcardPackets.SupplyDrop>> LAST_SENT = new HashMap<>();
    private static final Random LOOT_RANDOM = new Random();

    private final List<ScheduledDrop> scheduled = new ArrayList<>();
    private int ticks;

    public static void registerEvents() {
        // A glow copy that outlived its drop (crash, restart) removes itself as soon as it is loaded.
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity.entityTags().contains(GLOW_TAG) && !GLOW_DISPLAYS.contains(entity.getUUID())) {
                entity.discard();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ACTIVE_DROPS.clear();
            ANNOUNCED.clear();
            CALLED.clear();
            GLOW_DISPLAYS.clear();
            SHOWN_DIMENSIONS.clear();
            LAST_SENT.clear();
            SupplyParachute.clear();
        });
    }

    /** True while the parachutes of this drop still lead somewhere: announced or landed, and no chest opened yet. */
    public static boolean parachuteLive(int dropId) {
        boolean present = false;
        for (Announced announced : ANNOUNCED) {
            if (announced.owner().id() == dropId) {
                present = true;
                break;
            }
        }
        for (ActiveDrop drop : ACTIVE_DROPS) {
            if (drop.dropId == dropId) {
                if (drop.opened) {
                    return false;
                }
                present = true;
            }
        }
        return present;
    }

    /** The landing spot of this drop nearest to the player in the player's dimension, or null. */
    private static BlockPos parachuteTarget(int dropId, ServerPlayer player) {
        ResourceKey<Level> dimension = player.level().dimension();
        BlockPos best = null;
        for (Announced announced : ANNOUNCED) {
            if (announced.owner().id() == dropId && announced.worldKey() == dimension) {
                best = nearer(player, best, announced.point().landingPos());
            }
        }
        for (ActiveDrop drop : ACTIVE_DROPS) {
            if (drop.dropId == dropId && drop.worldKey == dimension) {
                best = nearer(player, best, drop.chestPos != null ? drop.chestPos : drop.landingPos);
            }
        }
        return best;
    }

    private static BlockPos nearer(ServerPlayer player, BlockPos best, BlockPos candidate) {
        BlockPos at = player.blockPosition();
        return best == null || at.distSqr(candidate) < at.distSqr(best) ? candidate : best;
    }

    public static void tickTrackedDrops(MinecraftServer server) {
        SupplyParachute.tick(server);
        if (server.getTickCount() % RECLAIM_INTERVAL_TICKS == 0) {
            SupplyParachute.reclaim(server, SupplyDropRule::parachuteLive);
        }
        tickCalledDrops(server);
        Iterator<ActiveDrop> iterator = ACTIVE_DROPS.iterator();
        while (iterator.hasNext()) {
            ActiveDrop drop = iterator.next();
            drop.age++;
            ServerLevel world = server.getLevel(drop.worldKey);
            if (world == null) {
                removeGlow(server, drop);
                iterator.remove();
                continue;
            }
            if (drop.chestPos != null) {
                if (tickLandedDrop(world, drop)) {
                    iterator.remove();
                }
                continue;
            }

            Entity entity = world.getEntity(drop.fallingEntityUuid);
            if (entity != null && !entity.isRemoved() && drop.age <= MAX_FALL_TICKS) {
                drop.lastFallPos = entity.blockPosition();
                spawnFallingTrail(world, entity, drop);
                continue;
            }

            BlockPos chestPos = findOwnChest(world, drop.lastFallPos);
            if (chestPos == null && drop.age > MAX_FALL_TICKS) {
                if (entity != null && !entity.isRemoved()) {
                    entity.discard();
                }
                chestPos = forcePlaceChest(world, drop.landingPos);
            }
            if (chestPos != null && world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                fillChest(chest, drop.loot, LOOT_RANDOM);
                drop.chestPos = chestPos;
                drop.beamActive = true;
                drop.beamExpireAge = drop.age + LANDING_BEAM_TICKS;
                drop.glowUuid = spawnGlow(world, chestPos);
                playLandingEffects(world, chestPos);
            } else if (drop.age > MAX_FALL_TICKS + 20) {
                iterator.remove();
            }
        }
        broadcast(server);
    }

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        scheduled.clear();
        announceSupplyDrop(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        if (remainingTicks > 0 && remainingTicks % context.getConfig().getSupplyDropIntervalTicks() == 0) {
            announceSupplyDrop(context);
        }

        Iterator<ScheduledDrop> iterator = scheduled.iterator();
        while (iterator.hasNext()) {
            ScheduledDrop drop = iterator.next();
            ServerLevel world = context.getServer().getLevel(drop.worldKey());
            if (world == null) {
                ANNOUNCED.removeIf(a -> a.owner() == drop);
                iterator.remove();
                continue;
            }
            if (ticks >= drop.spawnTick()) {
                iterator.remove();
                ANNOUNCED.removeIf(a -> a.owner() == drop);
                spawnScheduledDrop(context, world, drop);
                continue;
            }
            if (ticks % 10 == 0) {
                for (DropPoint point : drop.points()) {
                    spawnGroundMarker(world, point.landingPos());
                }
            }
        }
    }

    @Override
    public void onStop(GameContext context) {
        for (ScheduledDrop drop : scheduled) {
            ANNOUNCED.removeIf(a -> a.owner() == drop);
        }
        scheduled.clear();
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardItems.removeAll(player, SupplyParachute.CARD_ID);
        }
    }

    @Override
    public void onItemUse(GameContext context, ServerPlayer player, InteractionHand hand, ItemStack stack) {
        int dropId = SupplyParachute.dropOf(stack);
        if (dropId < 0) {
            return;
        }
        if (!parachuteLive(dropId)) {
            stack.setCount(0);
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.supply_drop.parachute_over"), true);
            return;
        }
        BlockPos landing = parachuteTarget(dropId, player);
        if (landing == null) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.supply_drop.parachute_wrong_dimension"), true);
            return;
        }
        stack.shrink(1);
        SupplyParachute.jump(player, player.level(), landing);
        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.supply_drop.parachute_used"), true);
    }

    @Override
    public void onItemDropped(GameContext context, ServerPlayer player, ItemEntity item) {
        if (SupplyParachute.dropOf(item.getItem()) >= 0) {
            item.discard();
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardItems.removeAll(player, SupplyParachute.CARD_ID);
    }

    /**
     * Picks the dimension holding the most players in the field, aims at the midpoint between the runners' and the
     * hunters' centres there, rolls the loot and tells everyone where the chests will land twenty seconds ahead.
     */
    private void announceSupplyDrop(GameContext context) {
        ServerLevel world = pickWorld(context);
        if (world == null) {
            return;
        }
        Vec3 center = midpoint(context, world);
        if (center == null) {
            return;
        }

        int chestCount = Math.max(1, Math.min(MAX_CHESTS, context.getActiveRunners().size()));
        List<DropPoint> points = findDropPositions(world, BlockPos.containing(center), chestCount, context.getRandom(), false);
        if (points.isEmpty()) {
            return;
        }
        ScheduledDrop drop = new ScheduledDrop(++nextDropId, world.dimension(), points, ticks + ANNOUNCE_LEAD_TICKS);
        scheduled.add(drop);
        int releaseAt = context.getServer().getTickCount() + ANNOUNCE_LEAD_TICKS;
        for (DropPoint point : points) {
            ANNOUNCED.add(new Announced(drop, world.dimension(), point, releaseAt));
        }

        BlockPos first = points.get(0).landingPos();
        Component message = HunterWildcardText.prefixed(HunterWildcardText.translatable(
                "msg.wildcard.supply_drop.incoming",
                ANNOUNCE_LEAD_TICKS / 20,
                first.getX(), first.getY(), first.getZ(),
                points.size()
        ).withStyle(ChatFormatting.GOLD));
        for (ServerPlayer player : context.getParticipants()) {
            player.sendSystemMessage(message, false);
            PlayerSounds.cue(player, SoundEvents.BELL_BLOCK, 1.0F, 1.2F);
        }
        for (DropPoint point : points) {
            playDropStartEffects(world, point.landingPos());
        }
        SupplyParachute.hand(context, world, drop.id());
    }

    /**
     * Supply Flare: one chest lands near the caller, announced to everyone twenty seconds ahead like a card's drop.
     * Returns the landing spot, or null when there is no open ground with a clear fall around the caller.
     */
    public static BlockPos callDrop(GameContext context, ServerPlayer caller) {
        if (!(caller.level() instanceof ServerLevel world)) {
            return null;
        }
        List<DropPoint> points = findDropPositions(world, caller.blockPosition(), 1, context.getRandom(), true);
        if (points.isEmpty()) {
            return null;
        }
        int releaseAt = context.getServer().getTickCount() + ANNOUNCE_LEAD_TICKS;
        ScheduledDrop drop = new ScheduledDrop(++nextDropId, world.dimension(), points, releaseAt);
        CALLED.add(new CalledDrop(drop, releaseAt));
        DropPoint point = points.get(0);
        ANNOUNCED.add(new Announced(drop, world.dimension(), point, releaseAt));
        BlockPos pos = point.landingPos();
        Component message = HunterWildcardText.prefixed(HunterWildcardText.translatable(
                "msg.wildcard.supply_drop.incoming", ANNOUNCE_LEAD_TICKS / 20, pos.getX(), pos.getY(), pos.getZ(), 1
        ).withStyle(ChatFormatting.GOLD));
        for (ServerPlayer player : context.getParticipants()) {
            player.sendSystemMessage(message, false);
            PlayerSounds.cue(player, SoundEvents.BELL_BLOCK, 1.0F, 1.2F);
        }
        playDropStartEffects(world, pos);
        return pos;
    }

    /** Number of flare drops still waiting to be released; for the client tests. */
    public static int calledDropCount() {
        return CALLED.size();
    }

    /** A new round drops the flares nobody has seen land yet. */
    public static void clearCalledDrops() {
        for (CalledDrop called : CALLED) {
            ANNOUNCED.removeIf(a -> a.owner() == called.drop());
        }
        CALLED.clear();
    }

    private static void tickCalledDrops(MinecraftServer server) {
        if (CALLED.isEmpty()) {
            return;
        }
        int tick = server.getTickCount();
        Iterator<CalledDrop> iterator = CALLED.iterator();
        while (iterator.hasNext()) {
            CalledDrop called = iterator.next();
            ServerLevel world = server.getLevel(called.drop().worldKey());
            if (world == null || tick >= called.releaseTick()) {
                iterator.remove();
                ANNOUNCED.removeIf(a -> a.owner() == called.drop());
                if (world != null) {
                    releaseDrop(world, called.drop(), server.getPlayerList().getPlayers());
                }
            } else if (tick % 10 == 0) {
                for (DropPoint point : called.drop().points()) {
                    spawnGroundMarker(world, point.landingPos());
                }
            }
        }
    }

    private void spawnScheduledDrop(GameContext context, ServerLevel world, ScheduledDrop drop) {
        releaseDrop(world, drop, context.getParticipants());
    }

    /** Releases the chests of a drop from the sky and tells {@code recipients}. */
    private static void releaseDrop(ServerLevel world, ScheduledDrop drop, List<ServerPlayer> recipients) {
        int spawned = 0;
        BlockPos first = null;
        for (DropPoint point : drop.points()) {
            if (!world.getBlockState(point.spawnPos()).isAir()) {
                continue;
            }
            BlockState chestState = Blocks.CHEST.defaultBlockState();
            if (!world.setBlock(point.spawnPos(), chestState, Block.UPDATE_ALL)) {
                continue;
            }
            FallingBlockEntity fallingChest = FallingBlockEntity.fall(world, point.spawnPos(), chestState);
            fallingChest.dropItem = false;
            fallingChest.setGlowingTag(true);
            fallingChest.setDeltaMovement(0.0, -0.18, 0.0);
            ACTIVE_DROPS.add(new ActiveDrop(drop.id(), world.dimension(), point.landingPos(), point.spawnPos(),
                    fallingChest.getUUID(), point.loot()));
            playDropStartEffects(world, point.landingPos());
            spawned++;
            if (first == null) {
                first = point.landingPos();
            }
        }
        if (spawned == 0) {
            return;
        }

        Component message = HunterWildcardText.prefixed(HunterWildcardText.translatable(
                "msg.wildcard.supply_drop.dropping", first.getX(), first.getY(), first.getZ(), spawned
        ).withStyle(ChatFormatting.GOLD));
        for (ServerPlayer player : recipients) {
            player.sendSystemMessage(message, false);
        }
    }

    private static ServerLevel pickWorld(GameContext context) {
        Map<ServerLevel, Integer> counts = new LinkedHashMap<>();
        for (ServerPlayer player : context.getActiveParticipants()) {
            if (player.level() instanceof ServerLevel world) {
                counts.merge(world, 1, Integer::sum);
            }
        }
        ServerLevel best = null;
        int bestCount = 0;
        for (Map.Entry<ServerLevel, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > bestCount) {
                best = entry.getKey();
                bestCount = entry.getValue();
            }
        }
        return best;
    }

    private static Vec3 midpoint(GameContext context, ServerLevel world) {
        Vec3 runners = centroid(context.getActiveRunners(), world);
        Vec3 hunters = centroid(context.getActiveHunters(), world);
        if (runners != null && hunters != null) {
            return runners.add(hunters).scale(0.5);
        }
        if (runners != null) {
            return runners;
        }
        if (hunters != null) {
            return hunters;
        }
        return centroid(context.getActiveParticipants(), world);
    }

    private static Vec3 centroid(List<ServerPlayer> players, ServerLevel world) {
        double x = 0.0;
        double y = 0.0;
        double z = 0.0;
        int count = 0;
        for (ServerPlayer player : players) {
            if (player.level() == world) {
                x += player.getX();
                y += player.getY();
                z += player.getZ();
                count++;
            }
        }
        return count == 0 ? null : new Vec3(x / count, y / count, z / count);
    }

    /** {@code flare}: the chest of the shop's Supply Flare, which holds nothing on the route to the End but flint and steel. */
    private static List<DropPoint> findDropPositions(ServerLevel world, BlockPos center, int count, Random random, boolean flare) {
        List<DropPoint> points = new ArrayList<>();
        int maxY = world.getMinY() + world.getHeight() - 2;
        for (int attempt = 0; attempt < 40 && points.size() < count; attempt++) {
            int dx = attempt == 0 ? 0 : random.nextInt(SCATTER_RADIUS * 2 + 1) - SCATTER_RADIUS;
            int dz = attempt == 0 ? 0 : random.nextInt(SCATTER_RADIUS * 2 + 1) - SCATTER_RADIUS;
            BlockPos landingPos = landingFor(world, center.offset(dx, 0, dz));
            if (landingPos == null) {
                continue;
            }
            // Released from up to DROP_HEIGHT above, never through a roof: the whole fall must be air.
            int top = landingPos.getY();
            int limit = Math.min(landingPos.getY() + DROP_HEIGHT, maxY);
            while (top + 1 <= limit && world.getBlockState(new BlockPos(landingPos.getX(), top + 1, landingPos.getZ())).isAir()) {
                top++;
            }
            if (top < landingPos.getY() + MIN_CLEAR_FALL) {
                continue;
            }
            BlockPos spawnPos = new BlockPos(landingPos.getX(), top, landingPos.getZ());
            boolean tooClose = false;
            for (DropPoint existing : points) {
                if (existing.landingPos().distManhattan(landingPos) < 2) {
                    tooClose = true;
                    break;
                }
            }
            if (!tooClose) {
                points.add(new DropPoint(landingPos.immutable(), spawnPos.immutable(),
                        flare ? SupplyLoot.rollFlare(LOOT_RANDOM) : SupplyLoot.roll(LOOT_RANDOM)));
            }
        }
        return points;
    }

    /**
     * Open ground in this column. With a ceiling (the Nether) the heightmap points above the bedrock roof, so the
     * search stays near the players' height; elsewhere the column must be free of leaves (no landing in a canopy).
     */
    private static BlockPos landingFor(ServerLevel world, BlockPos column) {
        BlockPos feet;
        if (world.dimensionType().hasCeiling()) {
            feet = SafeSpots.nearestInColumn(world, column, 12);
        } else {
            BlockPos withLeaves = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
            BlockPos ground = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            feet = withLeaves.getY() == ground.getY() ? ground : null;
        }
        if (feet == null || !SafeSpots.isSafeStanding(world, feet) || !world.getBlockState(feet).isAir()) {
            return null;
        }
        return feet;
    }

    /** Returns true once the drop is finished and no longer tracked. */
    private static boolean tickLandedDrop(ServerLevel world, ActiveDrop drop) {
        // An unloaded chunk is simply waited for; looking it up would load it synchronously.
        if (!world.isLoaded(drop.chestPos)) {
            return false;
        }
        if (!(world.getBlockEntity(drop.chestPos) instanceof ChestBlockEntity chest)) {
            removeGlow(world.getServer(), drop);
            return true;
        }

        boolean openedNow = !chest.getEntitiesWithContainerOpen().isEmpty();
        if (openedNow && !drop.opened) {
            for (var user : chest.getEntitiesWithContainerOpen()) {
                if (user instanceof ServerPlayer opener) {
                    GameManager.getInstance().awardPoints(opener, ShopCatalog.SUPPLY_DROP);
                    break;
                }
            }
            drop.opened = true;
            drop.openedAge = drop.age;
            drop.beamActive = false;
            removeGlow(world.getServer(), drop);
            playBeamStopEffects(world, drop.chestPos, true);
            SupplyParachute.reclaim(world.getServer(), SupplyDropRule::parachuteLive);
        }
        if (!drop.opened && drop.age >= drop.beamExpireAge) {
            removeUnopenedChest(world, drop);
            return true;
        }
        if (drop.opened && drop.age - drop.openedAge > OPENED_TRACK_TICKS) {
            return true;
        }
        if (!chest.isEmpty()) {
            if (drop.age % 10 == 0 && !drop.opened) {
                spawnGroundMarker(world, drop.chestPos);
            }
            return false;
        }

        world.sendParticles(ParticleTypes.CLOUD, drop.chestPos.getX() + 0.5, drop.chestPos.getY() + 0.8, drop.chestPos.getZ() + 0.5, 16, 0.25, 0.2, 0.25, 0.02);
        world.sendParticles(ParticleTypes.END_ROD, drop.chestPos.getX() + 0.5, drop.chestPos.getY() + 0.9, drop.chestPos.getZ() + 0.5, 8, 0.2, 0.25, 0.2, 0.01);
        world.playSound(null, drop.chestPos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.8F, 1.3F);
        world.removeBlock(drop.chestPos, false);
        removeGlow(world.getServer(), drop);
        return true;
    }

    /** The chest this drop's falling block placed: at its last position or right below, and still empty. */
    private static BlockPos findOwnChest(ServerLevel world, BlockPos lastFallPos) {
        if (lastFallPos == null) {
            return null;
        }
        for (BlockPos pos : List.of(lastFallPos, lastFallPos.below())) {
            if (world.isLoaded(pos) && world.getBlockEntity(pos) instanceof ChestBlockEntity chest && chest.isEmpty()) {
                return pos.immutable();
            }
        }
        return null;
    }

    private static BlockPos forcePlaceChest(ServerLevel world, BlockPos landingPos) {
        if (!world.isLoaded(landingPos) || !world.getBlockState(landingPos).isAir()) {
            return null;
        }
        world.setBlock(landingPos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        return world.getBlockEntity(landingPos) instanceof ChestBlockEntity ? landingPos.immutable() : null;
    }

    /** The glowing copy inside the chest; its gold outline is what makes the chest glow through walls. */
    private static UUID spawnGlow(ServerLevel world, BlockPos chestPos) {
        Display.BlockDisplay display = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, world);
        ((BlockDisplayInvoker) display).hunterwildcard$setBlockState(Blocks.CHEST.defaultBlockState());
        // One percent larger than the real chest: it covers the chest exactly (no z-fighting) and the outline falls
        // just outside the chest, as vanilla Glowing does. Smaller, the outline hid inside the chest's own edges.
        ((DisplayInvoker) display).hunterwildcard$setTransformation(new Transformation(
                new Vector3f(-0.005F, -0.002F, -0.005F), new Quaternionf(), new Vector3f(1.01F, 1.01F, 1.01F), new Quaternionf()));
        ((DisplayInvoker) display).hunterwildcard$setGlowColorOverride(GLOW_COLOR);
        ((DisplayInvoker) display).hunterwildcard$setViewRange(8.0F);
        display.setGlowingTag(true);
        display.addTag(GLOW_TAG);
        display.setPos(chestPos.getX(), chestPos.getY(), chestPos.getZ());
        GLOW_DISPLAYS.add(display.getUUID());
        world.addFreshEntity(display);
        return display.getUUID();
    }

    private static void removeGlow(MinecraftServer server, ActiveDrop drop) {
        if (drop.glowUuid == null || server == null) {
            return;
        }
        ServerLevel world = server.getLevel(drop.worldKey);
        Entity display = world == null ? null : world.getEntity(drop.glowUuid);
        if (display != null) {
            display.discard();
        }
        GLOW_DISPLAYS.remove(drop.glowUuid);
        drop.glowUuid = null;
    }

    /** Sends each dimension's drops to every player when they change, and again now and then for late joiners. */
    private static void broadcast(MinecraftServer server) {
        Map<ResourceKey<Level>, List<HunterWildcardPackets.SupplyDrop>> now = new HashMap<>();
        int tick = server.getTickCount();
        for (Announced announced : ANNOUNCED) {
            int eta = Math.max(0, (announced.releaseTick() - tick + 19) / 20);
            now.computeIfAbsent(announced.worldKey(), k -> new ArrayList<>())
                    .add(new HunterWildcardPackets.SupplyDrop(announced.point().landingPos(), 0, eta, SupplyLoot.highlights(announced.point().loot())));
        }
        for (ActiveDrop drop : ACTIVE_DROPS) {
            if (drop.chestPos == null) {
                now.computeIfAbsent(drop.worldKey, k -> new ArrayList<>())
                        .add(new HunterWildcardPackets.SupplyDrop(drop.landingPos, 1, 0, SupplyLoot.highlights(drop.loot)));
            } else if (drop.beamActive) {
                now.computeIfAbsent(drop.worldKey, k -> new ArrayList<>())
                        .add(new HunterWildcardPackets.SupplyDrop(drop.chestPos, 2, 0, SupplyLoot.highlights(drop.loot)));
            }
        }
        Set<ResourceKey<Level>> dimensions = new HashSet<>(SHOWN_DIMENSIONS);
        dimensions.addAll(now.keySet());
        boolean resend = tick % RESEND_INTERVAL_TICKS == 0;
        for (ResourceKey<Level> dimension : dimensions) {
            List<HunterWildcardPackets.SupplyDrop> drops = now.getOrDefault(dimension, List.of());
            if (!resend && sameDrops(LAST_SENT.get(dimension), drops)) {
                continue;
            }
            String id = dimension.identifier().toString();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                HunterWildcardPackets.sendSupplyDrops(player, id, drops);
            }
            if (drops.isEmpty()) {
                SHOWN_DIMENSIONS.remove(dimension);
                LAST_SENT.remove(dimension);
            } else {
                SHOWN_DIMENSIONS.add(dimension);
                LAST_SENT.put(dimension, drops);
            }
        }
    }

    /** Same positions, phases and countdowns; the items of a drop never change once rolled. */
    private static boolean sameDrops(List<HunterWildcardPackets.SupplyDrop> a, List<HunterWildcardPackets.SupplyDrop> b) {
        if (a == null || a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            var x = a.get(i);
            var y = b.get(i);
            if (!x.pos().equals(y.pos()) || x.phase() != y.phase() || x.etaSeconds() != y.etaSeconds()) {
                return false;
            }
        }
        return true;
    }

    private static void fillChest(ChestBlockEntity chest, List<ItemStack> loot, Random random) {
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            chest.setItem(slot, ItemStack.EMPTY);
        }
        for (ItemStack stack : loot) {
            int slot = randomEmptySlot(chest, random);
            if (slot < 0) {
                break;
            }
            chest.setItem(slot, stack.copy());
        }
        chest.setChanged();
    }

    private static int randomEmptySlot(ChestBlockEntity chest, Random random) {
        int start = random.nextInt(chest.getContainerSize());
        for (int offset = 0; offset < chest.getContainerSize(); offset++) {
            int slot = (start + offset) % chest.getContainerSize();
            if (chest.getItem(slot).isEmpty()) {
                return slot;
            }
        }
        return -1;
    }

    private static void playDropStartEffects(ServerLevel world, BlockPos pos) {
        world.playSound(null, pos, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 1.7F, 0.7F);
        world.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.2F, 1.45F);
        double x = pos.getX() + 0.5;
        double z = pos.getZ() + 0.5;
        for (ServerPlayer viewer : markerViewers(world, x, z)) {
            world.sendParticles(viewer, ParticleTypes.FIREWORK, false, false, x, pos.getY() + 1.6, z, 48, 0.75, 1.0, 0.75, 0.08);
            world.sendParticles(viewer, ParticleTypes.GLOW, false, false, x, pos.getY() + 1.1, z, 30, 0.65, 0.7, 0.65, 0.05);
        }
        spawnGroundMarker(world, pos);
    }

    private static void playLandingEffects(ServerLevel world, BlockPos pos) {
        world.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.75F, 1.8F);
        world.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.9F, 1.2F);
        world.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 1.7F);
        world.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, 35, 0.45, 0.15, 0.45, 0.04);
        world.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 38, 0.45, 0.65, 0.45, 0.025);
    }

    private static void spawnFallingTrail(ServerLevel world, Entity entity, ActiveDrop drop) {
        world.sendParticles(ParticleTypes.CLOUD, entity.getX(), entity.getY() + 0.35, entity.getZ(), 8, 0.22, 0.16, 0.22, 0.02);
        world.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + 0.35, entity.getZ(), 5, 0.18, 0.14, 0.18, 0.015);
        world.sendParticles(ParticleTypes.GLOW, entity.getX(), entity.getY() + 0.35, entity.getZ(), 6, 0.22, 0.18, 0.22, 0.02);
        if (drop.age % 4 == 0) {
            world.sendParticles(ParticleTypes.FIREWORK, entity.getX(), entity.getY() + 0.4, entity.getZ(), 3, 0.16, 0.16, 0.16, 0.04);
        }
        if (drop.age % 6 == 0) {
            spawnGroundMarker(world, drop.landingPos);
        }
    }

    private static void spawnGroundMarker(ServerLevel world, BlockPos pos) {
        double x = pos.getX() + 0.5;
        double z = pos.getZ() + 0.5;
        for (ServerPlayer viewer : markerViewers(world, x, z)) {
            world.sendParticles(viewer, ParticleTypes.END_ROD, false, false, x, pos.getY() + 0.15, z, 14, 0.65, 0.05, 0.65, 0.0);
            world.sendParticles(viewer, ParticleTypes.ELECTRIC_SPARK, false, false, x, pos.getY() + 1.0, z, 16, 0.75, 0.65, 0.75, 0.04);
            world.sendParticles(viewer, ParticleTypes.GLOW, false, false, x, pos.getY() + 1.0, z, 10, 0.8, 0.45, 0.8, 0.02);
        }
    }

    /**
     * Players shown the particles of a drop's spot. Those standing in it are left out, as the caller of a Supply Flare
     * is: the particles would fill their camera, and the beam and the drop alert already show them the spot.
     */
    private static List<ServerPlayer> markerViewers(ServerLevel world, double x, double z) {
        List<ServerPlayer> viewers = new ArrayList<>();
        for (ServerPlayer player : world.players()) {
            double dx = player.getX() - x;
            double dz = player.getZ() - z;
            if (dx * dx + dz * dz >= MARKER_CLEARANCE * MARKER_CLEARANCE) {
                viewers.add(player);
            }
        }
        return viewers;
    }

    private static void playBeamStopEffects(ServerLevel world, BlockPos pos, boolean opened) {
        world.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, opened ? 10 : 16, 0.25, 0.25, 0.25, 0.02);
        world.playSound(null, pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.55F, opened ? 1.65F : 1.25F);
    }

    private static void removeUnopenedChest(ServerLevel world, ActiveDrop drop) {
        world.sendParticles(ParticleTypes.CLOUD, drop.chestPos.getX() + 0.5, drop.chestPos.getY() + 0.9, drop.chestPos.getZ() + 0.5, 28, 0.35, 0.3, 0.35, 0.03);
        world.sendParticles(ParticleTypes.END_ROD, drop.chestPos.getX() + 0.5, drop.chestPos.getY() + 1.1, drop.chestPos.getZ() + 0.5, 16, 0.25, 0.4, 0.25, 0.02);
        world.playSound(null, drop.chestPos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.8F, 0.9F);
        if (world.getBlockEntity(drop.chestPos) instanceof ChestBlockEntity chest) {
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                chest.setItem(slot, ItemStack.EMPTY);
            }
            chest.setChanged();
        }
        world.removeBlock(drop.chestPos, false);
        removeGlow(world.getServer(), drop);
    }

    private record DropPoint(BlockPos landingPos, BlockPos spawnPos, List<ItemStack> loot) {
    }

    private record CalledDrop(ScheduledDrop drop, int releaseTick) {
    }

    private record ScheduledDrop(int id, ResourceKey<Level> worldKey, List<DropPoint> points, int spawnTick) {
    }

    /** An announced chest, shown on the HUD and as a beam until it is released. */
    private record Announced(ScheduledDrop owner, ResourceKey<Level> worldKey, DropPoint point, int releaseTick) {
    }

    private static class ActiveDrop {
        private final int dropId;
        private final ResourceKey<Level> worldKey;
        private final BlockPos landingPos;
        private final UUID fallingEntityUuid;
        private final List<ItemStack> loot;
        private BlockPos lastFallPos;
        private BlockPos chestPos;
        private UUID glowUuid;
        private int age;
        private boolean beamActive;
        private int beamExpireAge;
        private boolean opened;
        private int openedAge;

        private ActiveDrop(int dropId, ResourceKey<Level> worldKey, BlockPos landingPos, BlockPos spawnPos,
                UUID fallingEntityUuid, List<ItemStack> loot) {
            this.dropId = dropId;
            this.worldKey = worldKey;
            this.landingPos = landingPos;
            this.fallingEntityUuid = fallingEntityUuid;
            this.loot = loot;
            this.lastFallPos = spawnPos;
        }
    }
}
