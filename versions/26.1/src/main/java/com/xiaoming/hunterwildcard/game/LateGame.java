package com.xiaoming.hunterwildcard.game;

import com.xiaoming.hunterwildcard.config.ModConfig;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Late game: {@link ModConfig#lateGameMinutes} into the running round, the round is pushed towards its end. Blazes
 * and endermen killed by runners always drop at least one blaze rod or ender pearl, every hunter's tracking compass
 * updates every second, and wildcards come twice as often. It lasts until the round ends.
 */
public final class LateGame {
    private boolean on;

    public boolean on() {
        return on;
    }

    public void reset() {
        on = false;
    }

    /** True on the running tick the late game begins. */
    public boolean begins(ModConfig config, int runningTicks) {
        if (on || config.lateGameMinutes <= 0 || runningTicks < config.lateGameMinutes * 60 * 20) {
            return false;
        }
        on = true;
        return true;
    }

    /** Adds the guaranteed rod or pearl to the drops of a blaze or an enderman a runner killed in the late game. */
    public static void guaranteeDrops(LivingEntity victim, DamageSource source, List<ItemStack> drops) {
        GameManager manager = GameManager.getInstance();
        if (!manager.isLateGame() || !(source.getEntity() instanceof ServerPlayer killer) || !manager.getTeamManager().isRunner(killer)) {
            return;
        }
        var item = victim instanceof Blaze ? Items.BLAZE_ROD : victim instanceof EnderMan ? Items.ENDER_PEARL : null;
        if (item != null && drops.stream().noneMatch(stack -> stack.is(item) && !stack.isEmpty())) {
            drops.add(new ItemStack(item));
        }
    }
}
