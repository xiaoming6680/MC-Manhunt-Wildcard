package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.fx.FxMarks;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * "Stay away!": every runner in the field holds exactly one Sharpness 255 golden sword, good for
 * {@link #STRIKES} melee hits on hunters. After the last one it turns into a plain golden sword. While a runner holds a
 * sharp one in the main hand they glow, so hunters can tell who to avoid. An unlimited sword kept every hunter away for
 * the whole card; now the runner has to choose when to strike. Each runner sees the strikes left under the wildcard
 * card (a card meter), sent when they change and once a second; a client without it is told in the action bar.
 *
 * <p>The Sharpness counts against players and mobs but not against the ender dragon (StayAwaySwordDragonMixin): there
 * the sword hits like a plain golden sword. Sharpness 255 deals about 130 damage a swing, so a runner who drew the card
 * in the End could otherwise kill the dragon in two hits. Only hits on hunters use up strikes.</p>
 *
 * <ul>
 *   <li>It is a card item (see {@link CardItems}): it cannot go into containers or bundles, and any copy left
 *       anywhere is deleted once the card is over. Earlier only the 41 inventory slots were checked, so a sword
 *       stashed in a chest was replaced by a new one every second.</li>
 *   <li>It cannot be dropped (PlayerDropItemMixin), hunters cannot pick it up (ItemEntityPickupMixin) and it
 *       vanishes on death; the runner gets a new one on returning to the field.</li>
 *   <li>A runner with a full inventory gets the sword as soon as a slot frees up; nothing they carry is replaced.</li>
 * </ul>
 */
public class StayAwayRule implements WildcardRule {
    private static final String CARD_ID = "stay_away";
    private static final int SHARPNESS_LEVEL = 255;
    private static final int REFRESH_INTERVAL_TICKS = 20;
    /** One-blow kills per runner; the meter under the wildcard card shows this many cells. */
    public static final int STRIKES = 5;
    /** Refreshed every second while the sharp sword is in the main hand. */
    private static final int GLOW_TICKS = 30;

    private static boolean active;
    /** Strikes each runner has left; the count survives death, so a new sword is plain once they are used up. */
    private final Map<UUID, Integer> strikesLeft = new HashMap<>();

    public static boolean isActive() {
        return active;
    }

    public static boolean isStayAwaySword(ItemStack stack) {
        return !stack.isEmpty() && stack.is(Items.GOLDEN_SWORD) && CardItems.isCardItem(stack, CARD_ID);
    }

    @Override
    public void onStart(GameContext context) {
        active = true;
        strikesLeft.clear();
        for (ServerPlayer runner : context.getActiveRunners()) {
            ensureOneSword(context.getServer(), runner);
            sync(runner);
        }
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (remainingTicks % REFRESH_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayer runner : context.getActiveRunners()) {
            ensureOneSword(context.getServer(), runner);
            if (isSharp(runner) && isStayAwaySword(runner.getMainHandItem())) {
                RuleEffects.refresh(runner, MobEffects.GLOWING, 0, GLOW_TICKS, false);
                FxMarks.tag(runner, HunterWildcardText.wildcardNameKey(WildcardIds.STAY_AWAY), GLOW_TICKS);
            }
        }
        for (ServerPlayer player : context.getParticipants()) {
            if (context.getTeamManager().isRunner(player)) {
                sync(player);
            }
        }
    }

    /** Counts a melee hit with the sharp sword on a hunter; the hit itself keeps its damage. */
    @Override
    public float modifyDamage(GameContext context, LivingEntity victim, DamageSource source, float amount) {
        if (!(source.getEntity() instanceof ServerPlayer runner) || source.getDirectEntity() != runner
                || !(victim instanceof ServerPlayer hunter) || !context.getTeamManager().isRunner(runner)
                || !context.getTeamManager().isHunter(hunter)
                || !isStayAwaySword(runner.getMainHandItem()) || !isSharp(runner)) {
            return amount;
        }
        int left = strikesLeft.getOrDefault(runner.getUUID(), STRIKES) - 1;
        strikesLeft.put(runner.getUUID(), left);
        if (left <= 0) {
            runner.setItemInHand(InteractionHand.MAIN_HAND, createSword(context.getServer(), false));
        }
        if (!sync(runner)) {
            runner.sendSystemMessage(left > 0
                    ? HunterWildcardText.translatable("msg.wildcard.stay_away.strike", left)
                    : HunterWildcardText.translatable("msg.wildcard.stay_away.spent"), true);
        }
        return amount;
    }

    /** Sends the runner's strikes left; false when their client cannot show them. */
    private boolean sync(ServerPlayer runner) {
        return HunterWildcardPackets.sendCardMeter(runner, WildcardIds.STAY_AWAY,
                strikesLeft.getOrDefault(runner.getUUID(), STRIKES), STRIKES, 0, 1, GameContext.isInField(runner));
    }

    private boolean isSharp(ServerPlayer runner) {
        return strikesLeft.getOrDefault(runner.getUUID(), STRIKES) > 0;
    }

    @Override
    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        if (context.getTeamManager().isRunner(player)) {
            ensureOneSword(context.getServer(), player);
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardItems.removeAll(player, CARD_ID);
    }

    @Override
    public void onStop(GameContext context) {
        active = false;
        strikesLeft.clear();
        MinecraftServer server = context.getServer();
        HunterWildcardPackets.clearCardMeter(server, WildcardIds.STAY_AWAY);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            CardItems.removeAll(player, CARD_ID);
        }
        for (ServerLevel world : server.getAllLevels()) {
            List<Entity> toDiscard = new ArrayList<>();
            for (Entity entity : world.getAllEntities()) {
                if (entity instanceof ItemEntity item && isStayAwaySword(item.getItem())) {
                    toDiscard.add(entity);
                }
            }
            toDiscard.forEach(Entity::discard);
        }
    }

    /** Keeps exactly one sword: extra copies are removed, a missing one is given when there is room. */
    private void ensureOneSword(MinecraftServer server, ServerPlayer runner) {
        Inventory inventory = runner.getInventory();
        boolean found = isStayAwaySword(runner.containerMenu.getCarried());
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (isStayAwaySword(inventory.getItem(slot))) {
                if (found) {
                    inventory.setItem(slot, ItemStack.EMPTY);
                }
                found = true;
            }
        }
        if (found) {
            return;
        }
        if (inventory.getFreeSlot() < 0) {
            runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.stay_away.inventory_full"), true);
            return;
        }
        inventory.add(createSword(server, isSharp(runner)));
        runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.stay_away.received"), true);
    }

    /** The sword; a plain one (no Sharpness, grey name) once the runner's strikes are used up. */
    private static ItemStack createSword(MinecraftServer server, boolean sharp) {
        ItemStack stack = new ItemStack(Items.GOLDEN_SWORD);
        Registry<Enchantment> enchantments = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        if (sharp) {
            Holder<Enchantment> sharpness = enchantments.getOrThrow(Enchantments.SHARPNESS);
            stack.enchant(sharpness, SHARPNESS_LEVEL);
        }
        stack.enchant(enchantments.getOrThrow(Enchantments.VANISHING_CURSE), 1);
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        stack.set(DataComponents.ITEM_NAME, sharp
                ? HunterWildcardText.translatable("item.stay_away_sword").withStyle(ChatFormatting.GOLD)
                : HunterWildcardText.translatable("item.stay_away_sword.spent").withStyle(ChatFormatting.GRAY));
        return CardItems.tag(stack, CARD_ID);
    }
}
