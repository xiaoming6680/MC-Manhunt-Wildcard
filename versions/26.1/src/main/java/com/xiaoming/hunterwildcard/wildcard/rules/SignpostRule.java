package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.Landings;
import com.xiaoming.hunterwildcard.wildcard.RunProgress;
import com.xiaoming.hunterwildcard.wildcard.WildcardItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Signpost: every runner (outside the End and not yet at the stronghold) and every hunter receives one guiding eye.
 * A runner's eye lands them on safe ground near the next structure of their route ({@link RunProgress}): the Nether
 * fortress while they lack blaze rods (straight into the Nether from the Overworld), a bastion while they lack ender
 * pearls, the nearest Overworld stronghold once they are ready. A hunter's eye lands them 100 to 150 blocks from the
 * structure some runner is heading for. Hunters see those structures on their compass rail; a runner sees their own.
 *
 * <p>The eye is the mod's own item ({@link WildcardItems}) with no use of its own, so it is never thrown and never fits
 * an end portal frame; as a card item ({@link CardItems}) every copy is taken back when the card ends. Structure searches can generate chunks, so a runner's target is looked
 * up again only when their stage changes, and at most every {@link #RELOCATE_TICKS}.</p>
 */
public class SignpostRule implements WildcardRule {
    public static final String CARD_ID = "signpost";
    private static final int CHECK_TICKS = 40;
    private static final int RELOCATE_TICKS = 1200;
    private static final int LANDING_MIN = 6;
    private final Map<UUID, Route> routes = new HashMap<>();
    private int ticks;

    private record Route(RunProgress.Stage stage, RunProgress.Located located, int at) {
    }

    /** An eye whose tooltip says where it leads a runner, or a hunter with the landing ring of {@code config}. */
    public static ItemStack eye(boolean runner, ModConfig config) {
        ItemStack stack = WildcardItems.create(WildcardItems.SIGNPOST_EYE, runner
                ? HunterWildcardText.translatable("item.card.signpost_eye.runner.lore")
                : HunterWildcardText.translatable("item.card.signpost_eye.hunter.lore", config.signpostHunterMinBlocks,
                        config.signpostHunterMaxBlocks));
        return CardItems.tag(stack, CARD_ID);
    }

    /** True when this runner is still on the way to the stronghold, so an eye has somewhere to lead. */
    public static boolean runnerHasRoute(ServerPlayer runner, ModConfig config) {
        return RunProgress.targetFor(RunProgress.stage(runner, config)) != null;
    }

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        routes.clear();
        for (ServerPlayer runner : context.getActiveRunners()) {
            if (runnerHasRoute(runner, context.getConfig())) {
                give(runner, eye(true, context.getConfig()));
            }
        }
        for (ServerPlayer hunter : context.getActiveHunters()) {
            give(hunter, eye(false, context.getConfig()));
        }
        refreshRoutes(context, true);
        sendHints(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        if (ticks % CHECK_TICKS == 0) {
            refreshRoutes(context, false);
            sendHints(context);
        }
    }

    @Override
    public void onItemUse(GameContext context, ServerPlayer player, InteractionHand hand, ItemStack stack) {
        if (!CardItems.isCardItem(stack, CARD_ID)) {
            return;
        }
        ModConfig config = context.getConfig();
        BlockPos spot;
        ServerLevel world;
        if (context.getTeamManager().isRunner(player)) {
            Route route = routeFor(context, player);
            if (route == null || route.located() == null) {
                player.sendSystemMessage(HunterWildcardText.translatable(route == null
                        ? "msg.wildcard.signpost.no_route" : "msg.wildcard.signpost.not_found"), true);
                return;
            }
            world = context.getServer().getLevel(route.located().dimension());
            spot = world == null ? null : Landings.ring(world, Vec3.atCenterOf(route.located().center()), LANDING_MIN,
                    config.signpostRunnerRadius, context.getRandom());
        } else {
            RunProgress.Located target = hunterTarget(context);
            if (target == null) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.signpost.not_found"), true);
                return;
            }
            world = context.getServer().getLevel(target.dimension());
            spot = world == null ? null : Landings.ring(world, Vec3.atCenterOf(target.center()), config.signpostHunterMinBlocks,
                    config.signpostHunterMaxBlocks, context.getRandom());
        }
        if (spot == null) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.signpost.no_spot"), true);
            return;
        }
        stack.shrink(1);
        Landings.teleport(player, world, spot);
        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.signpost.arrived"), true);
    }

    @Override
    public void onItemDropped(GameContext context, ServerPlayer player, ItemEntity item) {
        if (CardItems.isCardItem(item.getItem(), CARD_ID)) {
            item.discard();
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardItems.removeAll(player, CARD_ID);
        routes.remove(player.getUUID());
        CardHintsPayload.clear(player);
    }

    @Override
    public void onStop(GameContext context) {
        routes.clear();
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardItems.removeAll(player, CARD_ID);
            CardHintsPayload.clear(player);
        }
    }

    /** The cached route of a runner, looked up now if missing or stale; null when the runner has no next structure. */
    private Route routeFor(GameContext context, ServerPlayer runner) {
        RunProgress.Stage stage = RunProgress.stage(runner, context.getConfig());
        RunProgress.Target target = RunProgress.targetFor(stage);
        if (target == null) {
            routes.remove(runner.getUUID());
            return null;
        }
        Route cached = routes.get(runner.getUUID());
        if (cached != null && RunProgress.targetFor(cached.stage()) == target && ticks - cached.at() < RELOCATE_TICKS
                && cached.located() != null) {
            return cached;
        }
        Route route = new Route(stage, RunProgress.locate(context.getServer(), target, runner), ticks);
        routes.put(runner.getUUID(), route);
        return route;
    }

    private void refreshRoutes(GameContext context, boolean force) {
        if (force) {
            routes.clear();
        }
        for (ServerPlayer runner : context.getActiveRunners()) {
            routeFor(context, runner);
        }
    }

    /** A structure some runner is heading for, picked at random among the known ones. */
    private RunProgress.Located hunterTarget(GameContext context) {
        List<RunProgress.Located> known = new ArrayList<>();
        for (ServerPlayer runner : context.getActiveRunners()) {
            Route route = routeFor(context, runner);
            if (route != null && route.located() != null) {
                known.add(route.located());
            }
        }
        return known.isEmpty() ? null : known.get(context.getRandom().nextInt(known.size()));
    }

    private void sendHints(GameContext context) {
        List<CardHintsPayload.Mark> forHunters = new ArrayList<>();
        for (ServerPlayer runner : context.getActiveRunners()) {
            Route route = routes.get(runner.getUUID());
            if (route != null && route.located() != null) {
                BlockPos c = route.located().center();
                forHunters.add(new CardHintsPayload.Mark(CardHintsPayload.ROUTE, route.located().dimension().identifier().toString(),
                        c.getX(), c.getZ(), runner.getName().getString()));
                CardHintsPayload.send(runner, List.of(new CardHintsPayload.Mark(CardHintsPayload.OWN_ROUTE,
                        route.located().dimension().identifier().toString(), c.getX(), c.getZ(), "")), "");
            } else {
                CardHintsPayload.send(runner, List.of(), "");
            }
        }
        for (ServerPlayer hunter : context.getActiveHunters()) {
            CardHintsPayload.send(hunter, forHunters, "");
        }
    }

    private static void give(ServerPlayer player, ItemStack eye) {
        player.getInventory().placeItemBackInInventory(eye);
        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.signpost.granted"), false);
    }
}
