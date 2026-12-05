package com.xiaoming.hunterwildcard.game;

import com.xiaoming.hunterwildcard.backrooms.BackroomsDimension;
import com.xiaoming.hunterwildcard.duel.Arena;
import com.xiaoming.hunterwildcard.wildcard.Landings;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;

/**
 * The start point of a round. When the preparation begins every participant is moved onto it, facing the same way, and
 * loses their items; the hunters' preparation fence ({@link com.xiaoming.hunterwildcard.prepare.HunterBoundaryManager})
 * is centred on it.
 *
 * <p>The start point is where the initiator stands: the lobby host when the lobby's countdown runs out, the player who
 * ran {@code /hw start} otherwise. Their exact spot and view are used while they stand on the ground, out of lava and
 * powder snow and not inside a block. In the air (flying, falling, gliding, riding), in lava or powder snow, inside a
 * block or as a spectator, the nearest safe ground in their column is used instead, with their view:
 * {@link SafeSpots#landing}, else the surface of that column ({@link Landings#groundIn}).</p>
 *
 * <p>The ground at the Overworld's world spawn, facing the spawn's way, is the start point when no player started the
 * round (the server console, a command block, a lobby whose host is gone), when the initiator is in the Backrooms or
 * the duel arena (dimensions no round is played in), and when their column has no safe ground.</p>
 */
public record StartOrigin(ServerLevel level, Vec3 position, float yaw, float pitch, boolean atSpawn) {

    /** The start point for a round started by {@code source}. */
    static StartOrigin of(CommandSourceStack source) {
        ServerPlayer initiator = source.getPlayer();
        if (initiator == null || initiator.isRemoved() || !initiator.isAlive()) {
            return worldSpawn(source.getServer());
        }
        ServerLevel level = initiator.level();
        if (BackroomsDimension.isBackrooms(level) || Arena.isArenaLevel(level)) {
            return worldSpawn(source.getServer());
        }
        if (standsSafely(initiator)) {
            return new StartOrigin(level, initiator.position(), initiator.getYRot(), initiator.getXRot(), false);
        }
        BlockPos feet = SafeSpots.landing(level, initiator.position());
        if (feet == null) {
            feet = Landings.groundIn(level, initiator.blockPosition());
        }
        if (feet == null) {
            return worldSpawn(source.getServer());
        }
        return new StartOrigin(level, Vec3.atBottomCenterOf(feet), initiator.getYRot(), initiator.getXRot(), false);
    }

    /** On the ground where the others can stand too; the spot of a player who is not is searched for ground instead. */
    private static boolean standsSafely(ServerPlayer player) {
        return !player.isSpectator() && player.onGround() && !player.isPassenger() && !player.isInLava()
                && !player.isInPowderSnow && !player.isInWall();
    }

    /**
     * The world spawn's ground: the surface of its column, else the nearest safe spot within 8 blocks up or down, else
     * the spawn block itself.
     */
    static StartOrigin worldSpawn(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        var spawn = overworld.getRespawnData();
        BlockPos feet = Landings.groundIn(overworld, spawn.pos());
        if (feet == null) {
            feet = SafeSpots.nearestInColumn(overworld, spawn.pos(), 8);
        }
        if (feet == null) {
            feet = spawn.pos();
        }
        return new StartOrigin(overworld, Vec3.atBottomCenterOf(feet), spawn.yaw(), spawn.pitch(), true);
    }

    /**
     * Moves every participant onto the start point, facing the start point's way, clears their items and gives them a
     * new player's hunger bar.
     */
    void gather(List<ServerPlayer> participants) {
        for (ServerPlayer player : participants) {
            moveHere(player);
            clearItems(player);
            freshHunger(player);
        }
    }

    /**
     * Food and saturation as a new player has them, so nobody starts with what they ate before the round. The game has
     * no way to set exhaustion; what is left of it is below one point of saturation.
     */
    static void freshHunger(ServerPlayer player) {
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5.0F);
    }

    private void moveHere(ServerPlayer player) {
        player.stopRiding();
        if (player.isFallFlying()) {
            player.stopFallFlying();
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.teleportTo(level, position.x, position.y, position.z, Set.<Relative>of(), yaw, pitch, true);
        player.resetFallDistance();
    }

    /**
     * Empties what a player carries: the backpack and hotbar, the armour slots, the offhand, the 2 by 2 crafting grid and
     * the item on the cursor. The ender chest is left alone. A container the player has open (a crafting table, an anvil)
     * hands its inputs back into the backpack as it closes, so the backpack is cleared before and after closing it; a
     * player without one open keeps their screen.
     */
    static void clearItems(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) {
            wipe(player);
            player.closeContainer();
        }
        wipe(player);
        player.containerMenu.broadcastChanges();
        player.inventoryMenu.slotsChanged(player.getInventory());
    }

    /** As {@code /clear} does: backpack, equipment, the crafting grid and the cursor of the open menu. */
    private static void wipe(ServerPlayer player) {
        player.getInventory().clearOrCountMatchingItems(stack -> true, -1, player.inventoryMenu.getCraftSlots());
    }
}
