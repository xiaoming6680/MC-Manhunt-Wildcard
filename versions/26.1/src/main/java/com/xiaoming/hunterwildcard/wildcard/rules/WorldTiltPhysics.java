package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/**
 * Who is tilted and who still has to be turned back upright. Physics and collision run in {@link TiltFrame}.
 *
 * <p>A player that cannot be turned upright (no room for the upright body) stays in {@link #RETURNING}
 * and is retried every {@link #RETRY_INTERVAL_TICKS} ticks with a hint in the action bar. Spectators and
 * dead players have no body to fit and are turned upright at once.</p>
 */
public final class WorldTiltPhysics {
    private static final int RETRY_INTERVAL_TICKS = 10;
    private static final Map<ServerPlayer,Direction> FRAMES=new IdentityHashMap<>();
    private static final Set<ServerPlayer> RETURNING=Collections.newSetFromMap(new IdentityHashMap<>());
    private static int ticks;
    private WorldTiltPhysics() {}

    /** @return true when the player is now in the requested frame (the client has been told) */
    public static boolean set(ServerPlayer player,boolean active,int transitionTicks,double x,double z) {
        Direction target=active?Direction.getApproximateNearest(x,0,z):Direction.DOWN;
        if(!TiltFrame.change(player,target)) {
            if(!active)RETURNING.add(player);
            return false;
        }
        if(active){FRAMES.put(player,target);RETURNING.remove(player);}
        else{FRAMES.remove(player);RETURNING.remove(player);}
        HunterWildcardPackets.sendWorldTilt(player,active,transitionTicks,x,z);
        return true;
    }
    public static Vec3 gravity(ServerPlayer player) { return TiltFrame.active(player)?TiltFrame.down(player):null; }

    /** Upright without looking for room; for players who have no body in the world or are leaving it. */
    public static void forceUpright(ServerPlayer player) {
        if(TiltFrame.active(player)) {
            ((TiltTrackedGravity)player).hunterwildcard$gravity(Direction.DOWN);
            player.setBoundingBox(TiltFrame.box(player,player.getDimensions(player.getPose()),player.position()));
            player.resetFallDistance();
            if(!player.isRemoved())HunterWildcardPackets.sendWorldTilt(player,false,1,0,0);
        }
        FRAMES.remove(player);RETURNING.remove(player);
    }
    public static void tick(MinecraftServer server) {
        ticks++;
        for(var player:List.copyOf(FRAMES.keySet()))
            if(player.isRemoved()||!player.isAlive()||player.isSpectator())forceUpright(player);
        if(ticks%RETRY_INTERVAL_TICKS!=0)return;
        for(var player:List.copyOf(RETURNING)) {
            if(player.isRemoved()){RETURNING.remove(player);continue;}
            if(!player.isAlive()||player.isSpectator()){forceUpright(player);continue;}
            if(!set(player,false,1,0,0))
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.world_tilt.no_room"),true);
        }
    }
    public static void stop(int ticks) {
        for(var player:List.copyOf(FRAMES.keySet())) {
            if(!set(player,false,ticks,0,0))
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.world_tilt.no_room"),true);
        }
    }
    public static void clear() {
        for(var player:List.copyOf(FRAMES.keySet()))forceUpright(player);
        for(var player:List.copyOf(RETURNING))forceUpright(player);
        FRAMES.clear();RETURNING.clear();
    }
}
