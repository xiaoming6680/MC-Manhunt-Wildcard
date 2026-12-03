package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * "Stay away!": every runner in the field holds exactly one Sharpness 255 golden sword.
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

    private static boolean active;

    public static boolean isActive() {
        return active;
    }

    public static boolean isStayAwaySword(ItemStack stack) {
        return !stack.isEmpty() && stack.is(Items.GOLDEN_SWORD) && CardItems.isCardItem(stack, CARD_ID);
    }

    @Override
    public void onStart(GameContext context) {
        active = true;
        for (ServerPlayer runner : context.getActiveRunners()) {
            ensureOneSword(context.getServer(), runner);
        }
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (remainingTicks % REFRESH_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayer runner : context.getActiveRunners()) {
            ensureOneSword(context.getServer(), runner);
        }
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
        MinecraftServer server = context.getServer();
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
    private static void ensureOneSword(MinecraftServer server, ServerPlayer runner) {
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
        inventory.add(createSword(server));
        runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.stay_away.received"), true);
    }

    private static ItemStack createSword(MinecraftServer server) {
        ItemStack stack = new ItemStack(Items.GOLDEN_SWORD);
        Registry<Enchantment> enchantments = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Holder<Enchantment> sharpness = enchantments.getOrThrow(Enchantments.SHARPNESS);
        stack.enchant(sharpness, SHARPNESS_LEVEL);
        stack.enchant(enchantments.getOrThrow(Enchantments.VANISHING_CURSE), 1);
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        stack.set(DataComponents.ITEM_NAME, HunterWildcardText.translatable("item.stay_away_sword").withStyle(ChatFormatting.GOLD));
        return CardItems.tag(stack, CARD_ID);
    }
}
