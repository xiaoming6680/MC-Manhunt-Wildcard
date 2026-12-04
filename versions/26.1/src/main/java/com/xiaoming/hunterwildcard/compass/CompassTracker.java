package com.xiaoming.hunterwildcard.compass;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.CompassTargetEntry;
import com.xiaoming.hunterwildcard.shop.ShopEffects;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The hunters' tracking compass. Each hunter either follows the nearest runner (default) or a runner
 * they picked: sneak + right-click cycles through nearest / each runner, plain right-click opens a
 * selection menu. The item name always shows the current target and distance.
 *
 * <p>Blackout: while the 「静默」 card runs, every tracking compass spins with no target and the menu is unavailable
 * ({@link #blackout}); a runner's Decoy changes nothing then. Otherwise the shop's offers apply: a runner's Decoy stands
 * in for where that runner is ({@link #signalOf}), a cloaked runner cannot be found at all, and once the hunters bought
 * the Rift Tracker a runner who is in another dimension shows at the spot where that runner left the hunter's
 * dimension (usually the portal they took). The 「暴露」 card marks the runners' real positions on the rail itself and
 * reads nothing from here.</p>
 */
public class CompassTracker {
    private static final String LEGACY_TRACKING_COMPASS_NAME = "追猎指南针";
    private static final String LEGACY_COMPASS_NAME = "猎人指南针";
    private static final String COMPASS_DATA_KEY = "hunterwildcard_compass";

    /** How far a compass given back on the ground may be from its hunter before a new one replaces it. */
    private static final double DROPPED_NEAR_SQR = 16.0 * 16.0;
    /** Length the menu's direction offsets are scaled to; it carries no distance. */
    private static final double DIRECTION_SCALE = 100.0;

    /** hunter -> chosen runner; absent means "nearest runner". */
    private final Map<UUID, UUID> selectedTargets = new HashMap<>();
    /** Each runner's position on the previous tick, to notice a change of dimension. */
    private final Map<UUID, GlobalPos> lastSeen = new HashMap<>();
    /** runner -> dimension -> last position there before the runner left it. */
    private final Map<UUID, Map<ResourceKey<Level>, BlockPos>> exits = new HashMap<>();
    /** Set in the late game. */
    private boolean everySecond;
    /** hunter -> the compass given back at their feet while their backpack was full; at most one each. */
    private final Map<UUID, ItemEntity> droppedCompasses = new HashMap<>();
    private ShopEffects shopEffects = new ShopEffects();
    /** Server tick until which the 「静默」 card blacks the compasses out; 0 while it does not run. */
    private int silenceUntilTick;
    private int updateTicks;
    /** Hunters whose compass showed, at its last update, a target in another dimension without its exit. */
    private final java.util.Set<UUID> elsewhere = new java.util.HashSet<>();
    /** Hunters whose compass found no one to track at its last update. */
    private final java.util.Set<UUID> nothing = new java.util.HashSet<>();

    public void setShopEffects(ShopEffects shopEffects) {
        this.shopEffects = shopEffects;
    }

    public void reset() {
        updateTicks = 0;
        silenceUntilTick = 0;
        discardDroppedCompasses();
        selectedTargets.clear();
        lastSeen.clear();
        exits.clear();
        elsewhere.clear();
        nothing.clear();
        everySecond = false;
    }

    /** True when the hunter's compass points at a runner in another dimension without knowing where they left (shop hints). */
    public boolean tracksElsewhere(ServerPlayer hunter) {
        return elsewhere.contains(hunter.getUUID());
    }

    /** True when the hunter's compass finds no one to track (shop hints). */
    public boolean tracksNothing(ServerPlayer hunter) {
        return nothing.contains(hunter.getUUID());
    }

    /** Updates the compasses on the next tick, e.g. after a Decoy was placed or a tracker was bought. */
    public void refreshSoon() {
        updateTicks = Math.min(updateTicks, 1);
    }

    /**
     * The 「静默」 card runs for {@code ticks} more ticks; it renews this every tick, so the blackout ends with the card
     * even when the card is stopped early.
     */
    public void silence(MinecraftServer server, int ticks) {
        boolean starting = !silenced(server);
        silenceUntilTick = server.getTickCount() + Math.max(1, ticks);
        if (starting) {
            refreshSoon();
        }
    }

    /** The 「静默」 card ended: the compasses point at the runners again on the next tick. */
    public void endSilence() {
        silenceUntilTick = 0;
        refreshSoon();
    }

    public boolean silenced(MinecraftServer server) {
        return server != null && server.getTickCount() < silenceUntilTick;
    }

    /** True while every tracking compass spins with no target: while the 「静默」 card runs. */
    public boolean blackout(MinecraftServer server) {
        return silenced(server);
    }

    /** Seconds the blackout still lasts; 0 while it does not run. */
    public int blackoutSeconds(MinecraftServer server) {
        return silenced(server) ? (silenceUntilTick - server.getTickCount() + 19) / 20 : 0;
    }

    public void tick(GameContext context) {
        recordExits(context);
        if (blackout(context.getServer())) {
            // The countdown in the compass name changes every second.
            updateTicks = Math.min(updateTicks, 20);
        }
        updateTicks--;
        if (updateTicks > 0) {
            return;
        }

        updateTicks = context.getConfig().getCompassUpdateTicks();
        if (everySecond) {
            updateTicks = Math.min(updateTicks, 20);
        }
        updateHunterCompasses(context);
    }

    /** The late game began: every hunter's compass updates every second from now on. */
    public void updateEverySecond() {
        everySecond = true;
        refreshSoon();
    }

    /** True from the late game on; for tests. */
    public boolean updatesEverySecond() {
        return everySecond;
    }

    public void onConfigChanged(ModConfig config) {
        if (updateTicks > config.getCompassUpdateTicks()) {
            updateTicks = config.getCompassUpdateTicks();
        }
    }

    public void giveCompasses(GameContext context) {
        for (ServerPlayer hunter : context.getHunters()) {
            giveCompass(hunter);
        }
    }

    /**
     * Gives a hunter without a tracking compass a new one. With a full backpack it lands at the hunter's feet, once: while
     * that compass still lies near the hunter no other is dropped, so compasses do not pile up one per update. A hunter
     * who moved away or changed dimension gets a new one at their feet and the old one is removed, as it is once the
     * hunter holds a compass again.
     */
    public void giveCompass(ServerPlayer hunter) {
        if (ensureSingleHunterCompass(hunter)) {
            discardDroppedCompass(hunter);
            return;
        }

        ItemStack stack = createCompass();
        if (hunter.getInventory().add(stack)) {
            discardDroppedCompass(hunter);
            return;
        }
        ItemEntity dropped = droppedCompasses.get(hunter.getUUID());
        if (dropped != null && dropped.isAlive() && dropped.level() == hunter.level()
                && dropped.distanceToSqr(hunter) <= DROPPED_NEAR_SQR) {
            return;
        }
        discardDroppedCompass(hunter);
        droppedCompasses.put(hunter.getUUID(), hunter.drop(stack, false));
    }

    private void discardDroppedCompass(ServerPlayer hunter) {
        ItemEntity dropped = droppedCompasses.remove(hunter.getUUID());
        if (dropped != null && dropped.isAlive()) {
            dropped.discard();
        }
    }

    private void discardDroppedCompasses() {
        for (ItemEntity dropped : droppedCompasses.values()) {
            if (dropped != null && dropped.isAlive()) {
                dropped.discard();
            }
        }
        droppedCompasses.clear();
    }

    public void clear(GameContext context) {
        for (ServerPlayer player : context.getParticipants()) {
            removeCompass(player);
        }
        discardDroppedCompasses();
        selectedTargets.clear();
    }

    public void removeCompass(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (isHunterCompass(stack)) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
            }
        }
    }

    public void removeRunnerCompasses(GameContext context) {
        for (ServerPlayer runner : context.getRunners()) {
            removeCompass(runner);
        }
    }

    public boolean normalizeHunterCompasses(ServerPlayer hunter) {
        return ensureSingleHunterCompass(hunter);
    }

    public boolean isHunterCompass(ItemStack stack) {
        if (!stack.is(Items.COMPASS)) {
            return false;
        }

        return isTaggedHunterCompass(stack) || isLegacyHunterCompass(stack);
    }

    /** Sneak + right-click: nearest -> runner 1 -> runner 2 -> ... -> nearest. */
    public void cycleTarget(GameContext context, ServerPlayer hunter) {
        List<ServerPlayer> runners = trackableRunners(context);
        UUID current = selectedTargets.get(hunter.getUUID());
        int index = -1;
        for (int i = 0; i < runners.size(); i++) {
            if (runners.get(i).getUUID().equals(current)) {
                index = i;
                break;
            }
        }
        int next = index + 1;
        if (next >= runners.size()) {
            selectedTargets.remove(hunter.getUUID());
        } else {
            selectedTargets.put(hunter.getUUID(), runners.get(next).getUUID());
        }
        announceTarget(context, hunter);
        updateTicks = Math.min(updateTicks, 1);
    }

    /**
     * Remembers where each runner was last seen in every dimension they left. A runner waiting to respawn is a
     * spectator and is skipped, so a death followed by a respawn elsewhere is not taken for a portal.
     */
    private void recordExits(GameContext context) {
        for (ServerPlayer runner : context.getRunners()) {
            if (runner.isSpectator()) {
                lastSeen.remove(runner.getUUID());
                continue;
            }
            GlobalPos now = GlobalPos.of(runner.level().dimension(), runner.blockPosition());
            GlobalPos before = lastSeen.put(runner.getUUID(), now);
            if (before != null && !before.dimension().equals(now.dimension())) {
                exits.computeIfAbsent(runner.getUUID(), id -> new HashMap<>()).put(before.dimension(), before.pos());
            }
        }
    }

    /** Where {@code runner} left {@code dimension}, or null when they were never seen leaving it. */
    public BlockPos exitOf(UUID runner, ResourceKey<Level> dimension) {
        Map<ResourceKey<Level>, BlockPos> byDimension = exits.get(runner);
        return byDimension == null ? null : byDimension.get(dimension);
    }

    /** Right-click: opens the client-side selection menu. */
    public void openMenu(GameContext context, ServerPlayer hunter) {
        if (blackout(context.getServer())) {
            hunter.sendSystemMessage(HunterWildcardText.translatable("msg.compass.silenced").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return;
        }
        UUID selected = selectedTargets.get(hunter.getUUID());
        List<ServerPlayer> runners = trackableRunners(context);
        // Like the compass itself, the menu gives directions only: runners whose signal is in the hunter's dimension are
        // ranked by distance (1 = nearest, for the "nearest" lock) and their offset is cut to a unit direction. A Decoy
        // stands in for its runner, as on the compass.
        List<ServerPlayer> sameDimension = new ArrayList<>();
        for (ServerPlayer runner : runners) {
            if (signalOf(runner).dimension().equals(hunter.level().dimension())) {
                sameDimension.add(runner);
            }
        }
        sameDimension.sort(java.util.Comparator.comparingDouble(runner -> signalDistanceSqr(hunter, runner)));
        List<CompassTargetEntry> entries = new ArrayList<>();
        for (ServerPlayer runner : runners) {
            GlobalPos signal = signalOf(runner);
            int rank = sameDimension.indexOf(runner) + 1;
            boolean here = rank > 0;
            Vec3 at = Vec3.atBottomCenterOf(signal.pos());
            double dx = at.x - hunter.getX();
            double dz = at.z - hunter.getZ();
            double length = Math.max(1.0E-6, Math.hypot(dx, dz));
            entries.add(new CompassTargetEntry(runner.getUUID(), PlayerUtil.displayNameSpec(runner), here ? rank : -1, here,
                    runner.getUUID().equals(selected), here ? (int) Math.round(dx / length * DIRECTION_SCALE) : 0,
                    here ? (int) Math.round(dz / length * DIRECTION_SCALE) : 0, signal.dimension().identifier().toString()));
        }
        HunterWildcardPackets.sendCompassMenu(hunter, entries, selected == null);
    }

    /** Menu choice; null means nearest. */
    public void selectTarget(GameContext context, ServerPlayer hunter, UUID target) {
        if (target == null) {
            selectedTargets.remove(hunter.getUUID());
        } else {
            selectedTargets.put(hunter.getUUID(), target);
        }
        announceTarget(context, hunter);
        updateTicks = Math.min(updateTicks, 1);
    }

    private void announceTarget(GameContext context, ServerPlayer hunter) {
        ServerPlayer target = resolveTarget(context, hunter, trackableRunners(context));
        Component name = target == null
                ? HunterWildcardText.translatable("common.none")
                : PlayerUtil.displayNameText(target);
        Component message = selectedTargets.containsKey(hunter.getUUID())
                ? HunterWildcardText.translatable("msg.compass.target_selected", name)
                : HunterWildcardText.translatable("msg.compass.target_nearest", name);
        hunter.sendSystemMessage(message.copy().withStyle(ChatFormatting.AQUA), true);
    }

    /** Runners a compass can find: in the field and not cloaked by the shop's Cloak. */
    private List<ServerPlayer> trackableRunners(GameContext context) {
        List<ServerPlayer> runners = new ArrayList<>();
        for (ServerPlayer runner : context.getRunners()) {
            if (!runner.isSpectator() && !shopEffects.cloaked(runner.getUUID())) {
                runners.add(runner);
            }
        }
        return runners;
    }

    /** Where the compasses place a runner: the shop's Decoy while it stands, otherwise where the runner is. */
    private GlobalPos signalOf(ServerPlayer runner) {
        GlobalPos decoy = shopEffects.decoyOf(runner.getUUID());
        return decoy != null ? decoy : GlobalPos.of(runner.level().dimension(), runner.blockPosition());
    }

    /** Squared distance from the hunter to the runner's signal; far beyond any real distance in another dimension. */
    private double signalDistanceSqr(ServerPlayer hunter, ServerPlayer runner) {
        GlobalPos signal = signalOf(runner);
        return signal.dimension().equals(hunter.level().dimension())
                ? hunter.distanceToSqr(Vec3.atBottomCenterOf(signal.pos())) : Double.MAX_VALUE / 4.0;
    }

    private ServerPlayer resolveTarget(GameContext context, ServerPlayer hunter, List<ServerPlayer> runners) {
        UUID selected = selectedTargets.get(hunter.getUUID());
        if (selected != null) {
            for (ServerPlayer runner : runners) {
                if (runner.getUUID().equals(selected)) {
                    return runner;
                }
            }
        }
        ServerPlayer nearest = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer runner : runners) {
            double distance = signalDistanceSqr(hunter, runner);
            if (distance < best) {
                best = distance;
                nearest = runner;
            }
        }
        return nearest;
    }

    private void updateHunterCompasses(GameContext context) {
        List<ServerPlayer> runners = trackableRunners(context);
        elsewhere.clear();
        nothing.clear();
        MinecraftServer server = context.getServer();
        boolean blackout = blackout(server);
        boolean riftTracker = shopEffects.riftTrackerActive();
        for (ServerPlayer hunter : context.getHunters()) {
            if (hunter.isSpectator()) {
                continue;
            }
            giveCompass(hunter);
            if (blackout) {
                // A tracker without a target makes the vanilla compass spin; a Decoy has nothing to stand in for.
                updateCompassStacks(hunter, new LodestoneTracker(Optional.empty(), false),
                        HunterWildcardText.translatable("item.tracking_compass.silenced", blackoutSeconds(server)));
                continue;
            }
            ServerPlayer runner = resolveTarget(context, hunter, runners);
            if (runner == null) {
                // No runner to track (all waiting to respawn or cloaked): forget the last target, so the compass spins
                // instead of pointing at where a runner was.
                nothing.add(hunter.getUUID());
                updateCompassStacks(hunter, new LodestoneTracker(Optional.empty(), false),
                        HunterWildcardText.translatable("item.tracking_compass.no_target"));
                continue;
            }

            GlobalPos signal = signalOf(runner);
            boolean decoy = shopEffects.decoyOf(runner.getUUID()) != null;
            boolean sameDimension = signal.dimension().equals(hunter.level().dimension());
            // The hunters' Rift Tracker points across dimensions: to where the runner left the hunter's dimension. A
            // Decoy stands in for the runner, so it has no exit.
            BlockPos exit = sameDimension || decoy || !riftTracker ? null : exitOf(runner.getUUID(), hunter.level().dimension());
            GlobalPos globalPos;
            Component name;
            if (sameDimension) {
                globalPos = signal;
                name = HunterWildcardText.translatable("item.tracking_compass.targeting", PlayerUtil.displayNameText(runner));
            } else if (exit != null) {
                globalPos = GlobalPos.of(hunter.level().dimension(), exit);
                name = HunterWildcardText.translatable(riftTracker ? "item.tracking_compass.targeting_portal" : "item.tracking_compass.targeting_exit",
                        PlayerUtil.displayNameText(runner));
            } else {
                elsewhere.add(hunter.getUUID());
                globalPos = signal;
                name = HunterWildcardText.translatable("item.tracking_compass.targeting_other_dimension", PlayerUtil.displayNameText(runner));
            }
            updateCompassStacks(hunter, new LodestoneTracker(Optional.of(globalPos), false), name);
        }
    }

    private void updateCompassStacks(ServerPlayer hunter, LodestoneTracker tracker, Component targetLine) {
        boolean updated = false;
        for (int slot = 0; slot < hunter.getInventory().getContainerSize(); slot++) {
            ItemStack stack = hunter.getInventory().getItem(slot);
            if (isHunterCompass(stack)) {
                if (updated) {
                    hunter.getInventory().setItem(slot, ItemStack.EMPTY);
                    continue;
                }

                markHunterCompass(stack);
                stack.set(DataComponents.LODESTONE_TRACKER, tracker);
                MutableComponent name = HunterWildcardText.translatable("item.tracking_compass").withStyle(ChatFormatting.AQUA)
                        .append(Component.literal(" ").withStyle(ChatFormatting.GRAY))
                        .append(targetLine.copy().withStyle(ChatFormatting.YELLOW));
                stack.set(DataComponents.ITEM_NAME, name);
                updated = true;
            }
        }
    }

    private boolean ensureSingleHunterCompass(ServerPlayer hunter) {
        boolean found = false;
        for (int slot = 0; slot < hunter.getInventory().getContainerSize(); slot++) {
            ItemStack stack = hunter.getInventory().getItem(slot);
            if (isHunterCompass(stack)) {
                if (found) {
                    hunter.getInventory().setItem(slot, ItemStack.EMPTY);
                    continue;
                }

                markHunterCompass(stack);
                found = true;
            }
        }

        return found;
    }

    private boolean isTaggedHunterCompass(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return false;
        }

        return data.copyTag().getBooleanOr(COMPASS_DATA_KEY, false);
    }

    private boolean isLegacyHunterCompass(ItemStack stack) {
        String name = stack.getHoverName().getString();
        return (name.equals(LEGACY_TRACKING_COMPASS_NAME) || name.equals(LEGACY_COMPASS_NAME))
                && Boolean.TRUE.equals(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
    }

    private ItemStack createCompass() {
        ItemStack stack = new ItemStack(Items.COMPASS);
        markHunterCompass(stack);
        stack.set(DataComponents.ITEM_NAME, HunterWildcardText.translatable("item.tracking_compass").withStyle(ChatFormatting.AQUA));
        return stack;
    }

    private void markHunterCompass(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, nbt -> nbt.putBoolean(COMPASS_DATA_KEY, true));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                HunterWildcardText.translatable("item.tracking_compass.lore_cycle").withStyle(ChatFormatting.GRAY),
                HunterWildcardText.translatable("item.tracking_compass.lore_menu").withStyle(ChatFormatting.GRAY)
        )));
    }
}
