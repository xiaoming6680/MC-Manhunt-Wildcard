package com.xiaoming.hunterwildcard.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Display entity setters are private; the supply drop uses a glowing chest display as its through-wall marker. */
@Mixin(Display.class)
public interface DisplayInvoker {
    @Invoker("setGlowColorOverride")
    void hunterwildcard$setGlowColorOverride(int color);

    @Invoker("setViewRange")
    void hunterwildcard$setViewRange(float range);

    @Invoker("setTransformation")
    void hunterwildcard$setTransformation(Transformation transformation);
}
