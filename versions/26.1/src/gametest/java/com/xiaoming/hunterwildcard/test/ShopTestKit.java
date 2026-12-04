package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.shop.ClientShop;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.shop.PointsManager;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.shop.ShopItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Shared parts of the shop's client tests ({@link ShopClientGameTest}, {@link ShopRoundTwo}). */
final class ShopTestKit {
    static final String COMPASS_TAG = "hunterwildcard_compass";
    /** Situation cards that change nothing about where players are, so Pick a Wildcard can be tested in peace. */
    static final List<String> SITUATION_CARDS = List.of(WildcardIds.HARVEST, WildcardIds.EXPOSURE);
    /** Enabled as well, to show that Pick a Wildcard never offers an encounter card. */
    static final String ENCOUNTER_CARD = WildcardIds.WEAPON_OVERHEAT;
    /** The test client's player; looked up by id because a respawn moves the player to the end of the list. */
    static UUID clientId;

    private ShopTestKit() {
    }

    static ModConfig testConfig() {
        ModConfig config = new ModConfig();
        config.preparingSeconds = 1;
        config.endingSeconds = 60;
        config.randomRespawnEnabled = false;
        config.hunterPrepareBoundaryEnabled = false;
        config.compassUpdateSeconds = 1;
        // One life, so the client is out after one death and can be recalled.
        config.runnerLives = 1;
        // Long enough that the quick purchase, not the countdown, brings a dead hunter back.
        config.hunterRespawnSeconds = 30;
        // No card comes by itself during the test; Pick a Wildcard brings one.
        config.wildcardPace = "CUSTOM";
        config.wildcardIntervalMode = "FIXED";
        config.wildcardIntervalSeconds = 3000;
        config.wildcardDurationMode = "FIXED";
        config.wildcardDurationSeconds = 600;
        WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, SITUATION_CARDS.contains(id) || ENCOUNTER_CARD.equals(id)));
        // The test's fights draw no encounter card: the shop's screens and effects are photographed undisturbed.
        config.encounterCards = false;
        return config;
    }

    static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayer(clientId);
    }

    static int points(ServerPlayer player) {
        return GameManager.getInstance().getPointsManager().points(player.getUUID());
    }

    /** Moves a player onto the ground above {@code at}; the chunk is loaded first so the ground is known. */
    static void place(ServerPlayer player, Vec3 at) {
        ServerLevel level = player.level();
        BlockPos column = BlockPos.containing(at);
        level.getChunkAt(column);
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        player.teleportTo(level, ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), false);
    }

    static double horizontal(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    /** True when a compass target lies within a block or two of {@code pos} (the compass rounds to block positions). */
    static boolean near(GlobalPos target, BlockPos pos) {
        return target != null && horizontal(Vec3.atBottomCenterOf(target.pos()), Vec3.atBottomCenterOf(pos)) <= 2.0;
    }

    static boolean hasBar(String offer, int kind) {
        return ClientShop.bars().stream().anyMatch(bar -> bar.offer().equals(offer) && bar.kind() == kind);
    }

    static List<String> ids(List<ShopCatalog.Offer> offers) {
        return offers.stream().map(ShopCatalog.Offer::id).toList();
    }

    static void bought(PointsManager.Purchase purchase, String id) {
        check(purchase.success(), "Buying " + id + " failed: " + purchase.message());
    }

    static void refused(PointsManager.Purchase purchase, String error, String what) {
        check(!purchase.success() && purchase.message().startsWith("hunterwildcard." + error),
                "Expected " + error + " for " + what + ", got " + purchase.success() + " " + purchase.message());
    }

    static ItemStack find(ServerPlayer player, Predicate<ItemStack> test) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (test.test(inventory.getItem(slot))) {
                return inventory.getItem(slot);
            }
        }
        throw new AssertionError(player.getName().getString() + " has no such item");
    }

    /** Moves the first stack of {@code item} into the main hand, as a player holding it would. */
    static ItemStack hold(ServerPlayer player, Item item) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                int selected = inventory.getSelectedSlot();
                inventory.setItem(slot, inventory.getItem(selected));
                inventory.setItem(selected, stack);
                return stack;
            }
        }
        throw new AssertionError(player.getName().getString() + " has no " + item);
    }

    /** Right-click with {@code item} on the server, through the item's own use. */
    static InteractionResult use(ServerPlayer player, Item item) {
        ItemStack stack = hold(player, item);
        return stack.use(player.level(), player, InteractionHand.MAIN_HAND);
    }

    /** {@code ItemStack.use} wraps a success with the stack left in the hand, so compare the kind, not the constant. */
    static boolean works(InteractionResult result) {
        return result instanceof InteractionResult.Success;
    }

    static int count(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    /** Stacks from the shop in the inventory: its own items and bought plain items alike. */
    static int countBought(ServerPlayer player) {
        int n = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (ShopItems.isShopItem(stack) || ShopItems.isBought(stack)) {
                n++;
            }
        }
        return n;
    }

    /** The Chase Swiftness potion: its own name, Speed III and Jump Boost II for two minutes. */
    static void checkChasePotion(ServerPlayer player) {
        ItemStack potion = find(player, stack -> stack.is(Items.POTION)
                && key(stack.get(DataComponents.ITEM_NAME)).equals("hunterwildcard.item.shop.chase_swiftness"));
        List<MobEffectInstance> effects = potion.get(DataComponents.POTION_CONTENTS).customEffects();
        check(effects.size() == 2, "Chase Swiftness has two effects: " + effects);
        MobEffectInstance speed = effects.get(0);
        MobEffectInstance jump = effects.get(1);
        check(speed.getEffect().equals(MobEffects.SPEED) && speed.getAmplifier() == 2 && speed.getDuration() == 2 * 60 * 20
                        && jump.getEffect().equals(MobEffects.JUMP_BOOST) && jump.getAmplifier() == 1 && jump.getDuration() == 2 * 60 * 20,
                "Chase Swiftness has the wrong effects: " + effects);
    }

    static String key(Component name) {
        return name != null && name.getContents() instanceof TranslatableContents t ? t.getKey() : String.valueOf(name);
    }

    /** The compass name is "Tracking Compass" followed by the target line; returns the target line's key. */
    static String targetKey(Component name) {
        return name == null || name.getSiblings().isEmpty() ? key(name) : key(name.getSiblings().getLast());
    }

    static boolean isTrackingCompass(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return stack.is(Items.COMPASS) && data != null && data.copyTag().getBooleanOr(COMPASS_TAG, false);
    }

    static ItemStack compass(ServerPlayer player) {
        return find(player, ShopTestKit::isTrackingCompass);
    }

    /** Where the tracking compass points; null when it has no target. */
    static GlobalPos trackerTarget(ServerPlayer player) {
        LodestoneTracker tracker = compass(player).get(DataComponents.LODESTONE_TRACKER);
        return tracker == null ? null : tracker.target().orElse(null);
    }

    static void setLanguage(ClientGameTestContext c, String code) {
        c.runOnClient(client -> {
            client.getLanguageManager().setSelected(code);
            client.options.languageCode = code;
            client.reloadResourcePacks();
        });
        c.waitFor(client -> client.getOverlay() == null, 1200);
        c.waitTicks(5);
    }

    /** Whether two layout boxes {x, y, w, h} share any pixel. */
    static boolean overlap(int[] a, int[] b) {
        return a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3];
    }

    static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
