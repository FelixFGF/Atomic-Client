package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.fgf.look.Finale;
import dev.fgf.view.View;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook turns only the camera, the player keeps the direction the server knows. */
@Mixin(Camera.class)
public abstract class CameraMixin implements dev.fgf.cars.Mirror.Turned {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(Vec3 to);

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Shadow
	public abstract Quaternionf rotation();

	@Override
	public void fgf$turn(float yaw, float pitch, boolean detached) {
		setRotation(yaw, pitch);
		this.detached = detached;
	}

	/** The cutscene places the camera itself. Only the picture, the player does not turn. */
	@Inject(method = "setup", at = @At("TAIL"))
	private void fgf$film(Level level, Entity entity, boolean detached, boolean mirrored, float partial, CallbackInfo ci) {
		if (!Finale.filming()) {
			float[] a = dev.fgf.cars.Cars.view(entity, partial);
			if (a == null) a = dev.fgf.look.Crown.view(entity, partial);
			if (a == null) a = dev.fgf.view.Arrival.view(entity, partial);
			if (a == null) return;
			setRotation(a[3], a[4]);
			setPosition(entity.getEyePosition(partial).add(a[0], a[1], a[2]));
			this.detached = a[5] > 0;
			return;
		}
		if (entity != Minecraft.getInstance().player) return;
		float[] v = Finale.view(partial);
		setRotation(v[3], v[4]);
		setPosition(entity.getPosition(partial).add(v[0], v[1], v[2]));
		rotation().rotateZ(v[5] * Mth.DEG_TO_RAD);
	}

	@WrapOperation(method = "setup", at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0),
			@At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 1)})
	private void fgf$look(Camera self, float yaw, float pitch, Operation<Void> original) {
		if (View.freelook.active()) original.call(self, View.freelook.yaw(), View.freelook.pitch());
		else original.call(self, yaw, pitch);
	}

	@WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
	private float fgf$distance(Camera self, float distance, Operation<Float> original) {
		return original.call(self, distance * dev.fgf.look.Emotes.camera());
	}
}
