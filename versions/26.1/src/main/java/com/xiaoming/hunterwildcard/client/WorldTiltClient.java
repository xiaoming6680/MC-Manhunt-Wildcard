package com.xiaoming.hunterwildcard.client;

import com.xiaoming.hunterwildcard.wildcard.rules.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Camera and mouse use the same exact frame as server collision and aiming.
 *
 * <p>The local yaw is not stored anywhere: client and server both read it back from the synced world look
 * direction. Looking exactly along the frame's up or down axis leaves no yaw in that direction, so the view
 * snapped round and WASD pointed somewhere else, and the server worked out a different heading than the
 * client and pulled the player back. Local pitch therefore stops short of the poles ({@link #PITCH_LIMIT}).</p>
 *
 * <p>A change of gravity is instant for physics, but the camera turns into the new frame over a few frames
 * (fast then slow) instead of flipping 90 degrees in one frame.</p>
 */
public final class WorldTiltClient {
    /** Degrees; far enough from 90 that a float world look still carries the local yaw exactly. */
    public static final float PITCH_LIMIT = 89.5F;
    private static final long TURN_MS = 300L;
    private static Direction shownDirection = Direction.DOWN;
    private static final Quaternionf turnFrom = new Quaternionf();
    private static long turnStart = Long.MIN_VALUE;
    private WorldTiltClient() {}
    public static void register() { ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->reset()); }
    public static void set(boolean active,int transitionTicks,double x,double z) {
        var player=Minecraft.getInstance().player;
        if(player==null)return;
        // Position and rotation are authoritative teleport data; metadata also updates remote players.
        ((TiltTrackedGravity)player).hunterwildcard$gravity(active?Direction.getApproximateNearest(x,0,z):Direction.DOWN);
        player.setBoundingBox(TiltFrame.box(player,player.getDimensions(player.getPose()),player.position()));
    }
    public static void reset() {
        shownDirection=Direction.DOWN;turnStart=Long.MIN_VALUE;
        var player=Minecraft.getInstance().player;
        if(player!=null) {
            ((TiltTrackedGravity)player).hunterwildcard$gravity(Direction.DOWN);
            player.setBoundingBox(TiltFrame.box(player,player.getDimensions(player.getPose()),player.position()));
        }
    }
    public static boolean isLocalPlayer(Entity entity) { return entity!=null&&entity==Minecraft.getInstance().player; }
    public static boolean isFrameActive() { var player=Minecraft.getInstance().player;return player!=null&&TiltFrame.active(player); }
    public static float currentBlend() { return isFrameActive()?1:0; }
    public static Vec3 currentGravity() { var player=Minecraft.getInstance().player;return player==null?new Vec3(0,-1,0):TiltFrame.down(player); }
    public static Quaternionf frame() { var player=Minecraft.getInstance().player;return player==null?new Quaternionf():TiltFrame.rotation(player); }
    public static float localYaw() { return TiltFrame.localAngles(Minecraft.getInstance().player)[0]; }
    public static float localPitch() { return TiltFrame.localAngles(Minecraft.getInstance().player)[1]; }
    public static void handleMouse(Entity player,double dx,double dy) {
        float[] angles=TiltFrame.localAngles(player);
        // Same 0.15 scale as Entity.turn; sensitivity and invert-Y were already applied by MouseHandler.
        TiltFrame.look(player,angles[0]+(float)dx*.15F,Mth.clamp(angles[1]+(float)dy*.15F,-PITCH_LIMIT,PITCH_LIMIT));
        if(player instanceof LocalPlayer local) {
            // Crossing the world's vertical axis flips world yaw by 180 degrees; without this the
            // first-person hand lags behind that jump and swings across the screen.
            local.yBob=local.yBobO=local.getYRot();
            local.xBob=local.xBobO=local.getXRot();
        }
    }
    /**
     * Frame the camera is built in for {@code entity}: the gravity frame, eased in from the previous one for
     * the local player after a change. Null when neither a frame nor a turn back to upright is showing.
     */
    public static Quaternionf displayFrame(Entity entity) {
        if(!isLocalPlayer(entity)) return TiltFrame.active(entity)?TiltFrame.rotation(entity):null;
        Direction direction=TiltFrame.direction(entity);
        long now=net.minecraft.util.Util.getMillis();
        Quaternionf target=TiltFrame.rotation(entity);
        if(direction!=shownDirection) {
            turnFrom.set(currentTurn(now,new Quaternionf().set(TiltFrame.rotation(shownDirection))));
            turnStart=now;
            shownDirection=direction;
        }
        long elapsed=now-turnStart;
        if(elapsed>=TURN_MS||elapsed<0) return direction==Direction.DOWN?null:target;
        // Fast then slow: the remaining angle shrinks by 0.72 every 1/60 s.
        float t=(float)(1.0-Math.pow(0.72,elapsed/(1000.0/60.0)));
        return new Quaternionf(turnFrom).slerp(target,t);
    }
    private static Quaternionf currentTurn(long now,Quaternionf settled) {
        long elapsed=now-turnStart;
        if(elapsed<0||elapsed>=TURN_MS) return settled;
        float t=(float)(1.0-Math.pow(0.72,elapsed/(1000.0/60.0)));
        return new Quaternionf(turnFrom).slerp(settled,t);
    }
    public static Quaternionf cameraRotation(boolean inverse) {
        float yaw=localYaw()+(inverse?180:0),pitch=localPitch()*(inverse?-1:1);
        return frame().rotateYXZ((float)Math.PI-yaw*((float)Math.PI/180),-pitch*((float)Math.PI/180),0);
    }
    public static Vec3 toWorld(Vec3 local) { return TiltFrame.world(TiltFrame.direction(Minecraft.getInstance().player),local); }
}
