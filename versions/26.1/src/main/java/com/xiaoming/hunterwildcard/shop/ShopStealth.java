package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.fx.FxMarks;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.ShopPayloads;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/**
 * The offers about being found (server side): the runners' Decoy and Cloak, and the hunters' Pulse.
 *
 * <ul>
 *   <li>Decoy: for {@link #DECOY_TICKS} every hunter's compass, compass rail and distance treat the spot where it was
 *       placed as the runner's position; the hunters are not told. It ends early when a hunter comes within
 *       {@link #DECOY_BREAK_DISTANCE} blocks of it, and a new Decoy of the same runner replaces the old one.</li>
 *   <li>Cloak: the runner is invisible for {@link #CLOAK_TICKS}, armour and held items included (the clients of the
 *       other players do not draw them), and neither compasses nor the Pulse find them. Attacking anyone ends it, and
 *       so does a card in effect that shows the runner (see {@link ShopEffects#cardAgainstCloak}).</li>
 *   <li>Pulse: every runner who is not cloaked glows for {@link #PULSE_GLOW_TICKS} and every hunter gets their
 *       coordinates; the hunters can use the next Pulse after {@link #PULSE_COOLDOWN_TICKS}.</li>
 * </ul>
 */
final class ShopStealth {
    static final int DECOY_TICKS = 3 * 60 * 20;
    static final double DECOY_BREAK_DISTANCE = 10.0;
    static final int CLOAK_TICKS = 3 * 60 * 20;
    static final int PULSE_GLOW_TICKS = 30 * 20;
    static final int PULSE_COOLDOWN_TICKS = 3 * 60 * 20;

    private record Decoy(GlobalPos pos, int startTick, int endTick) {
    }

    private final Map<UUID, Decoy> decoys = new HashMap<>();
    /** Runner -> tick the Cloak runs out. */
    private final Map<UUID, Integer> cloaks = new HashMap<>();
    private int pulseGlowStart;
    private int pulseGlowEnd;
    private int pulseCooldownEnd;

    void reset() {
        decoys.clear();
        cloaks.clear();
        pulseGlowStart = pulseGlowEnd = pulseCooldownEnd = 0;
    }

    /** Where the compasses place {@code runner}: their Decoy while it stands, otherwise null (their own position). */
    GlobalPos decoyOf(UUID runner) {
        Decoy decoy = decoys.get(runner);
        return decoy == null ? null : decoy.pos();
    }

    boolean cloaked(UUID runner) {
        return cloaks.containsKey(runner);
    }

    List<UUID> cloakedRunners() {
        return List.copyOf(cloaks.keySet());
    }

    // ---------------------------------------------------------------- Decoy

    ShopEffects.Use placeDecoy(GameContext context, ServerPlayer runner) {
        int now = context.getServer().getTickCount();
        decoys.put(runner.getUUID(), new Decoy(GlobalPos.of(runner.level().dimension(), runner.blockPosition()), now, now + DECOY_TICKS));
        ServerLevel level = runner.level();
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, runner.getX(), runner.getY() + 0.3, runner.getZ(), 24, 0.4, 0.2, 0.4, 0.05);
        ShopEffects.play(runner, SoundEvents.BEACON_POWER_SELECT, 1.6F);
        for (ServerPlayer teammate : context.getRunners()) {
            HunterWildcardPackets.sendHudFeedback(teammate, HunterWildcardText.spec("shop.notice.decoy.title"),
                    HunterWildcardText.spec("shop.notice.decoy.line", PlayerUtil.displayNameSpec(runner), DECOY_TICKS / 20 / 60), "", "runner");
        }
        return ShopEffects.Use.DONE;
    }

    /** Ends Decoys that ran out, whose runner left the field, or that a hunter came close to; true when one ended. */
    private boolean tickDecoys(GameContext context, int now) {
        boolean changed = false;
        Iterator<Map.Entry<UUID, Decoy>> it = decoys.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Decoy> entry = it.next();
            Decoy decoy = entry.getValue();
            ServerPlayer owner = context.getServer().getPlayerList().getPlayer(entry.getKey());
            String reason = null;
            if (owner == null || !GameContext.isInField(owner)) {
                reason = "shop.notice.decoy.lost";
            } else if (now >= decoy.endTick()) {
                reason = "shop.notice.decoy.expired";
            } else if (hunterNear(context, decoy.pos())) {
                reason = "shop.notice.decoy.found";
            }
            if (reason != null) {
                it.remove();
                changed = true;
                if (owner != null) {
                    owner.sendSystemMessage(HunterWildcardText.translatable(reason).withStyle(ChatFormatting.YELLOW), true);
                }
            }
        }
        return changed;
    }

    /** Once a second: a column of sparks over every Decoy, drawn for the runners only. */
    void showDecoys(GameContext context) {
        for (Decoy decoy : decoys.values()) {
            ServerLevel level = context.getServer().getLevel(decoy.pos().dimension());
            if (level == null) {
                continue;
            }
            double x = decoy.pos().pos().getX() + 0.5;
            double y = decoy.pos().pos().getY() + 0.2;
            double z = decoy.pos().pos().getZ() + 0.5;
            for (ServerPlayer runner : context.getRunners()) {
                if (runner.level() == level) {
                    level.sendParticles(runner, ParticleTypes.ELECTRIC_SPARK, true, false, x, y + 1.0, z, 12, 0.1, 1.0, 0.1, 0.02);
                    level.sendParticles(runner, ParticleTypes.END_ROD, true, false, x, y, z, 2, 0.2, 0.0, 0.2, 0.01);
                }
            }
        }
    }

    private static boolean hunterNear(GameContext context, GlobalPos pos) {
        double limit = DECOY_BREAK_DISTANCE * DECOY_BREAK_DISTANCE;
        for (ServerPlayer hunter : context.getActiveParticipants()) {
            if (context.getTeamManager().isHunter(hunter) && hunter.level().dimension().equals(pos.dimension())
                    && hunter.distanceToSqr(Vec3.atCenterOf(pos.pos())) <= limit) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- Cloak

    ShopEffects.Use cloak(GameContext context, ServerPlayer runner) {
        int now = context.getServer().getTickCount();
        cloaks.put(runner.getUUID(), now + CLOAK_TICKS);
        runner.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, CLOAK_TICKS, 0, false, false, true));
        runner.removeEffect(MobEffects.GLOWING);
        ShopEffects.smoke(runner, 30);
        ShopEffects.play(runner, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.0F);
        HunterWildcardPackets.sendHudFeedback(runner, HunterWildcardText.spec("shop.notice.cloak.title"),
                HunterWildcardText.spec("shop.notice.cloak.line", CLOAK_TICKS / 20 / 60), "", "runner");
        return ShopEffects.Use.DONE;
    }

    /** The cloaked runner attacked someone: the Cloak ends at once. */
    boolean reveal(ServerPlayer runner) {
        if (cloaks.remove(runner.getUUID()) == null) {
            return false;
        }
        runner.removeEffect(MobEffects.INVISIBILITY);
        runner.sendSystemMessage(HunterWildcardText.translatable("shop.notice.cloak.revealed").withStyle(ChatFormatting.YELLOW), true);
        return true;
    }

    /** Ends Cloaks that ran out, whose runner left the field, or that a card in effect against the runner cancels. */
    private boolean tickCloaks(GameContext context, int now, Function<ServerPlayer, String> cardAgainst) {
        boolean changed = false;
        Iterator<Map.Entry<UUID, Integer>> it = cloaks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            ServerPlayer runner = context.getServer().getPlayerList().getPlayer(entry.getKey());
            boolean gone = runner == null || !GameContext.isInField(runner);
            String card = gone ? null : cardAgainst.apply(runner);
            if (gone || now >= entry.getValue() || card != null) {
                it.remove();
                changed = true;
                if (gone) {
                    continue;
                }
                runner.removeEffect(MobEffects.INVISIBILITY);
                if (card == null) {
                    runner.sendSystemMessage(HunterWildcardText.translatable("shop.notice.cloak.expired").withStyle(ChatFormatting.YELLOW), true);
                } else {
                    // The card's own notice takes the action bar as it starts, so this one goes to the HUD.
                    ShopEffects.smoke(runner, 20);
                    HunterWildcardPackets.sendHudFeedback(runner, HunterWildcardText.spec("shop.notice.cloak.title"),
                            HunterWildcardText.spec("shop.notice.cloak.ended_" + card), "", "hunter");
                }
            } else if (runner.hasEffect(MobEffects.GLOWING)) {
                // Nothing finds a cloaked runner, a glow from elsewhere included.
                runner.removeEffect(MobEffects.GLOWING);
            }
        }
        return changed;
    }

    // ---------------------------------------------------------------- Pulse

    ShopEffects.Use pulse(GameContext context, ServerPlayer hunter) {
        int now = context.getServer().getTickCount();
        if (now < pulseCooldownEnd) {
            return ShopEffects.Use.fail("shop.error.pulse_cooldown", (pulseCooldownEnd - now + 19) / 20);
        }
        List<ServerPlayer> found = new ArrayList<>();
        for (ServerPlayer runner : context.getActiveRunners()) {
            if (!cloaked(runner.getUUID())) {
                found.add(runner);
            }
        }
        if (found.isEmpty()) {
            return ShopEffects.Use.fail("shop.error.no_runner_found");
        }
        pulseGlowStart = now;
        pulseGlowEnd = now + PULSE_GLOW_TICKS;
        pulseCooldownEnd = now + PULSE_COOLDOWN_TICKS;
        List<Component> lines = new ArrayList<>();
        for (ServerPlayer runner : found) {
            runner.addEffect(new MobEffectInstance(MobEffects.GLOWING, PULSE_GLOW_TICKS, 0, false, false, true));
            FxMarks.tag(runner, HunterWildcardText.key("hud.glow.pulse"), PULSE_GLOW_TICKS);
            HunterWildcardPackets.sendHudFeedback(runner, HunterWildcardText.spec("shop.notice.pulse.runner_title"),
                    HunterWildcardText.spec("shop.notice.pulse.runner", PULSE_GLOW_TICKS / 20), "", "hunter");
            ShopEffects.play(runner, SoundEvents.BELL_RESONATE, 1.4F);
            lines.add(HunterWildcardText.translatable("shop.notice.pulse.position", PlayerUtil.displayNameText(runner),
                    HunterWildcardText.translatable("console.dimension." + runner.level().dimension().identifier().getPath()),
                    runner.getBlockX(), runner.getBlockY(), runner.getBlockZ()));
        }
        for (ServerPlayer other : context.getHunters()) {
            HunterWildcardPackets.sendHudFeedback(other, HunterWildcardText.spec("shop.notice.pulse.title"),
                    HunterWildcardText.spec("shop.notice.pulse.line", PlayerUtil.displayNameSpec(hunter), found.size()), "", "hunter");
            other.sendSystemMessage(HunterWildcardText.prefixed(HunterWildcardText.translatable("shop.notice.pulse.chat",
                    PlayerUtil.displayNameText(hunter)).withStyle(ChatFormatting.AQUA)), false);
            for (Component line : lines) {
                other.sendSystemMessage(line.copy().withStyle(ChatFormatting.AQUA), false);
            }
        }
        ShopEffects.play(hunter, SoundEvents.BEACON_ACTIVATE, 1.5F);
        return ShopEffects.Use.DONE;
    }

    /** Ticks of the Pulse cooldown left; 0 when the hunters can use one. */
    int pulseCooldownLeft(int now) {
        return Math.max(0, pulseCooldownEnd - now);
    }

    /**
     * True when something the compasses depend on changed this tick. {@code cardAgainstCloak} names the card in effect
     * that ends a runner's Cloak, or gives null.
     */
    boolean tick(GameContext context, Function<ServerPlayer, String> cardAgainstCloak) {
        int now = context.getServer().getTickCount();
        boolean decoysChanged = tickDecoys(context, now);
        boolean cloaksChanged = tickCloaks(context, now, cardAgainstCloak);
        return decoysChanged || cloaksChanged;
    }

    /** This player's HUD rows of these offers. */
    void bars(GameContext context, ServerPlayer player, int now, List<ShopPayloads.Bar> out) {
        boolean runner = context.getTeamManager().isRunner(player);
        if (runner) {
            Integer cloakEnd = cloaks.get(player.getUUID());
            if (cloakEnd != null) {
                out.add(new ShopPayloads.Bar("cloak", ShopPayloads.State.TIMER, cloakEnd - now, CLOAK_TICKS, ""));
            }
            for (Map.Entry<UUID, Decoy> entry : decoys.entrySet()) {
                ServerPlayer owner = context.getServer().getPlayerList().getPlayer(entry.getKey());
                Decoy decoy = entry.getValue();
                String label = owner == null || owner == player ? "" : PlayerUtil.displayNameSpec(owner);
                out.add(new ShopPayloads.Bar("decoy", ShopPayloads.State.TIMER, decoy.endTick() - now,
                        decoy.endTick() - decoy.startTick(), label));
            }
        } else if (context.getTeamManager().isHunter(player)) {
            if (now < pulseGlowEnd) {
                out.add(new ShopPayloads.Bar("pulse", ShopPayloads.State.TIMER, pulseGlowEnd - now, pulseGlowEnd - pulseGlowStart, ""));
            } else if (now < pulseCooldownEnd) {
                out.add(new ShopPayloads.Bar("pulse", ShopPayloads.State.COOLDOWN, pulseCooldownEnd - now, PULSE_COOLDOWN_TICKS, ""));
            }
        }
    }
}
