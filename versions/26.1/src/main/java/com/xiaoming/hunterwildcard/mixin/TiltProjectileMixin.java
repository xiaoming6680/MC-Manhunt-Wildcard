package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.wildcard.rules.TiltFrame;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Thrown and shot projectiles start at (x, eyeY - 0.1, z) of the shooter. For a sideways body that point is
 * the feet against the ground plane, so a pearl thrown "forward" hit the ground at once. Move the start to the
 * real eyes; the flight direction already comes from the world look angles.
 */
@Mixin(Projectile.class)
public abstract class TiltProjectileMixin {
    @Inject(method = "shootFromRotation", at = @At("HEAD"))
    private void hunterwildcard$fromEyes(Entity source, float xRot, float yRot, float yOffset, float power, float uncertainty, CallbackInfo ci) {
        if (source == null || !TiltFrame.active(source)) {
            return;
        }
        Projectile self = (Projectile) (Object) this;
        double below = source.getEyeY() - self.getY();
        boolean spawnedAtShooter = Math.abs(self.getX() - source.getX()) < 1.0E-4 && Math.abs(self.getZ() - source.getZ()) < 1.0E-4;
        if (!spawnedAtShooter || below < 0.0 || below > 0.5) {
            return;
        }
        Vec3 start = source.getEyePosition().add(TiltFrame.down(source).scale(below));
        self.setPos(start);
    }
}
