package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.RulesDraft;
import com.xiaoming.hunterwildcard.client.ui.ConfigDraft;
import com.xiaoming.hunterwildcard.wildcard.rules.*;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import net.minecraft.core.BlockPos;
import org.lwjgl.glfw.GLFW;
import net.minecraft.core.Direction;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Console time input through real key events, then rotated swimming compared against vanilla travel. */
final class WaterInputAssertions {
    static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    static void run(ClientGameTestContext c, TestSingleplayerContext world) {
        consoleTimeInput(c, world);
        world.getServer().runOnServer(server -> {
            var p=server.getPlayerList().getPlayers().getFirst();
            for(int x=-5;x<=5;x++)for(int y=195;y<=205;y++)for(int z=-5;z<=5;z++)
                p.level().setBlockAndUpdate(new BlockPos(x,y,z),Blocks.WATER.defaultBlockState());
        });
        c.waitTicks(10);
        c.runOnClient(client -> {
            var p=client.player;
            for(boolean sprint:new boolean[]{false,true})for(float pitch:new float[]{0,40,-40})
                for(int effects=0;effects<4;effects++) {
                    Vec3 vanilla=step(p,Direction.DOWN,sprint,pitch,effects);
                    for(Direction d:new Direction[]{Direction.EAST,Direction.WEST,Direction.NORTH,Direction.SOUTH}) {
                        Vec3 rotated=step(p,d,sprint,pitch,effects);
                        check(vanilla.distanceTo(rotated)<.00001,"Water matches vanilla in "+d+" sprint="+sprint+" pitch="+pitch+" effects="+effects+": "+vanilla+" vs "+rotated);
                    }
                }
            for(Direction d:new Direction[]{Direction.DOWN,Direction.EAST,Direction.WEST,Direction.NORTH,Direction.SOUTH}) {
                ((TiltTrackedGravity)p).hunterwildcard$gravity(d);p.setDeltaMovement(Vec3.ZERO);
                invoke(LivingEntity.class,"goDownInWater",p);
                check(TiltFrame.local(d,p.getDeltaMovement()).distanceTo(new Vec3(0,-.03999999910593033,0))<1e-9,"Dive follows gravity in "+d);
                try {var m=LivingEntity.class.getDeclaredMethod("jumpInLiquid",net.minecraft.tags.TagKey.class);m.setAccessible(true);m.invoke(p,FluidTags.WATER);}catch(Exception e){throw new AssertionError(e);}
                check(p.getDeltaMovement().length()<1e-9,"Jump cancels dive in "+d);
            }
            ((TiltTrackedGravity)p).hunterwildcard$gravity(Direction.DOWN);p.refreshDimensions();p.setDeltaMovement(Vec3.ZERO);p.removeAllEffects();
            p.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY).setBaseValue(0);
        });
    }
    private static Vec3 step(Player p,Direction d,boolean sprint,float pitch,int effects) {
        ((TiltTrackedGravity)p).hunterwildcard$gravity(d);p.setPos(.5,200,.5);p.setPose(Pose.STANDING);p.refreshDimensions();
        p.setOnGround(false);p.horizontalCollision=false;p.verticalCollision=false;p.setNoGravity(false);p.getAbilities().flying=false;
        p.removeAllEffects();p.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY).setBaseValue(effects==1?1:0);
        if(effects==2)p.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE,100));
        if(effects==3)p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,100));
        p.setSprinting(sprint);p.setSwimming(sprint);p.setJumping(false);TiltFrame.look(p,30,pitch);
        invoke(Entity.class,"updateFluidInteraction",p);check(p.isInWater(),"Fixture is in water");
        p.setDeltaMovement(TiltFrame.world(d,new Vec3(.03,-.02,.07)));
        p.travel(new Vec3(.2,0,.8));
        return TiltFrame.local(d,p.getDeltaMovement());
    }
    private static void invoke(Class<?> owner,String name,Object instance) {
        try {var m=owner.getDeclaredMethod(name);m.setAccessible(true);m.invoke(instance);}catch(Exception e){throw new AssertionError(e);}
    }

    /**
     * Time input of the console through real key events: m:ss, full-width digits and colon, and a trailing 秒 all
     * parse; an edit in progress survives a server sync.
     */
    private static void consoleTimeInput(ClientGameTestContext c, TestSingleplayerContext world) {
        var spec = new ConsoleScreen.NumSpec("preparing", true, null, 10, 600);
        c.runOnClient(client -> {client.options.guiScale().set(3); client.setScreen(ConsoleScreen.open());});
        c.waitTicks(15);
        c.runOnClient(client -> ((ConsoleScreen) client.screen).showTab("rules"));
        c.waitTicks(10);
        String[] values = {"1:31", "2:00", "1：45秒", "3:00", "５：００"};
        int[] seconds = {91, 120, 105, 180, 300};
        for (int i = 0; i < values.length; i++) {
            final int n = i;
            c.runOnClient(client -> ((ConsoleScreen) client.screen).beginEdit("test:preparing", spec, RulesDraft.d().preparingSeconds,
                    v -> RulesDraft.d().preparingSeconds = v));
            c.getInput().typeChars(values[n]);
            c.waitTicks(2);
            c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
            c.waitTicks(2);
            c.runOnClient(client -> RulesDraft.apply((ConsoleScreen) client.screen));
            c.waitTicks(12);
            world.getServer().runOnServer(server -> check(GameManager.getInstance().getConfig().preparingSeconds == seconds[n],
                    "Typed time saves: " + values[n] + " actual=" + GameManager.getInstance().getConfig().preparingSeconds));
        }
        c.runOnClient(client -> ((ConsoleScreen) client.screen).beginEdit("test:preparing", spec, RulesDraft.d().preparingSeconds,
                v -> RulesDraft.d().preparingSeconds = v));
        c.getInput().typeChars("2:0");
        world.getServer().runOnServer(HunterWildcardPackets::syncAll);
        c.waitTicks(5);
        c.getInput().typeChars("4");
        c.takeScreenshot("input-console-editing");
        c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        c.waitTicks(2);
        c.runOnClient(client -> check(RulesDraft.d().preparingSeconds == 124, "An edit in progress survives a server sync"));
        c.runOnClient(client -> {client.setScreen(null); RulesDraft.revert(); ConfigDraft.clear();});
        world.getServer().runOnServer(server -> {
            GameManager.getInstance().getConfig().preparingSeconds = 60;
            HunterWildcardPackets.syncAll(server);
        });
        c.waitTicks(5);
    }
}
