package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.Landings;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntPredicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * The parachute Supply Drop hands out while a drop is announced. Using it moves the player {@link #HEIGHT} blocks
 * above the nearest landing spot of that drop (lower when something overhangs the spot) with Slow Falling, which is
 * taken away again once the player lands.
 *
 * <p>A parachute is a card item ({@link CardItems}) that also names its drop, so it only ever leads to that drop. The
 * drop's owner removes it from every player once the drop is opened, gone, or the card ends.</p>
 */
public final class SupplyParachute {
    public static final String CARD_ID = WildcardIds.SUPPLY_DROP;
    /** Blocks above the landing spot the parachute starts from. */
    public static final int HEIGHT = 30;
    private static final String DROP_KEY = "hunterwildcard_parachute_drop";
    /** Long enough for any fall from {@link #HEIGHT}; landing ends it earlier. */
    private static final int GLIDE_TICKS = 20 * 60;
    /** Ticks after the jump before landing is checked, so the ground state from before the teleport is not read. */
    private static final int LANDING_GRACE_TICKS = 10;
    /** Players still gliding, with the ticks since they jumped. */
    private static final Map<UUID, Integer> GLIDING = new HashMap<>();

    private SupplyParachute() {
    }

    public static ItemStack create(int dropId) {
        ItemStack stack = new ItemStack(Items.FEATHER);
        stack.set(DataComponents.ITEM_NAME, HunterWildcardText.translatable("item.supply_parachute").withStyle(ChatFormatting.GOLD));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        CardItems.tag(stack, CARD_ID);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, nbt -> nbt.putInt(DROP_KEY, dropId));
        return stack;
    }

    /** The drop this parachute leads to, or -1 when the stack is not a parachute. */
    public static int dropOf(ItemStack stack) {
        if (!CardItems.isCardItem(stack, CARD_ID)) {
            return -1;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? -1 : data.copyTag().getIntOr(DROP_KEY, -1);
    }

    /** Gives one parachute for the drop to every player in the field in the drop's dimension. */
    static void hand(GameContext context, ServerLevel world, int dropId) {
        for (ServerPlayer player : context.getParticipants()) {
            if (GameContext.isInField(player) && player.level() == world) {
                player.getInventory().placeItemBackInInventory(create(dropId));
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.supply_drop.parachute_granted",
                        HEIGHT).withStyle(ChatFormatting.GOLD), false);
            }
        }
    }

    /** Removes, from every online player, the parachutes whose drop {@code live} no longer accepts. */
    static void reclaim(MinecraftServer server, IntPredicate live) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            reclaim(player.getInventory(), live);
            reclaim(player.getEnderChestInventory(), live);
            int carried = dropOf(player.containerMenu.getCarried());
            if (carried >= 0 && !live.test(carried)) {
                player.containerMenu.setCarried(ItemStack.EMPTY);
            }
        }
    }

    private static void reclaim(Container container, IntPredicate live) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            int dropId = dropOf(container.getItem(slot));
            if (dropId >= 0 && !live.test(dropId)) {
                container.setItem(slot, ItemStack.EMPTY);
            }
        }
    }

    /** Moves the player above {@code landing} with Slow Falling until they land. */
    static void jump(ServerPlayer player, ServerLevel world, BlockPos landing) {
        Landings.teleport(player, world, startAbove(world, landing));
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, GLIDE_TICKS, 0, false, false, true));
        GLIDING.put(player.getUUID(), 0);
        world.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.5, player.getZ(), 24, 0.6, 0.4, 0.6, 0.02);
    }

    /**
     * The highest spot at most {@link #HEIGHT} blocks above {@code landing} that is reached through open air, so the
     * fall down to the landing spot is never blocked. The landing spot itself may already hold the chest.
     */
    public static BlockPos startAbove(ServerLevel world, BlockPos landing) {
        BlockPos base = open(world, landing) ? landing : landing.above();
        BlockPos feet = base;
        for (int dy = 1; dy <= HEIGHT - (base.getY() - landing.getY()); dy++) {
            BlockPos next = base.above(dy);
            if (world.isOutsideBuildHeight(next.above()) || !open(world, next) || !open(world, next.above())) {
                break;
            }
            feet = next;
        }
        return feet;
    }

    private static boolean open(ServerLevel world, BlockPos pos) {
        var state = world.getBlockState(pos);
        return state.getCollisionShape(world, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    /** Ends Slow Falling for gliders who have landed; runs every server tick. */
    static void tick(MinecraftServer server) {
        for (Iterator<Map.Entry<UUID, Integer>> it = GLIDING.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Integer> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            int age = entry.getValue() + 1;
            entry.setValue(age);
            if (player == null || !player.isAlive() || age > GLIDE_TICKS) {
                it.remove();
                continue;
            }
            if (age > LANDING_GRACE_TICKS && (player.onGround() || player.isInWater() || player.isPassenger())) {
                player.removeEffect(MobEffects.SLOW_FALLING);
                it.remove();
            }
        }
    }

    public static boolean isGliding(UUID player) {
        return GLIDING.containsKey(player);
    }

    static void clear() {
        GLIDING.clear();
    }
}
