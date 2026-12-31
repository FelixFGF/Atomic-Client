package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import dev.fgf.FgfClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.IntSupplier;

/** Start of the game and loading of resource packs. Own shaders do not exist yet at this point, so only plain pictures and bars are used. */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	@Unique
	private static final Identifier SPLASH = FgfClient.id("splash");
	@Unique
	private static int fgf$state; // 0 not tried, 1 loaded, -1 failed
	@Shadow
	private float currentProgress;
	@Shadow
	private long fadeOutStart;
	@Shadow
	@org.spongepowered.asm.mixin.Final
	private boolean fadeIn;
	@Unique
	private boolean fgf$jumped;

	/** The first start: the game is ready, so the menu does not wait behind a black picture for a second, it shows at once and the logo goes out over it. */
	@Inject(method = "render", at = @At("HEAD"), require = 1)
	private void fgf$soon(GuiGraphics g, int x, int y, float partial, CallbackInfo ci) {
		if (fadeOutStart < 0) fgf$jumped = false;
		else if (!fgf$jumped && !fadeIn && System.currentTimeMillis() > 0 && Minecraft.getInstance().screen instanceof dev.fgf.menu.MenuScreen) {
			fgf$jumped = true;
			fadeOutStart = net.minecraft.util.Util.getMillis() - 1550;
		}
	}

	@Unique
	private static boolean fgf$ready() {
		if (fgf$state == 0) try (var in = LoadingOverlay.class.getResourceAsStream("/assets/atomic-client/splash.png")) {
			Minecraft.getInstance().getTextureManager().register(SPLASH, new DynamicTexture(() -> "atomic splash", NativeImage.read(in)));
			fgf$state = 1;
		} catch (Exception e) {
			fgf$state = -1;
			FgfClient.LOG.warn("Start picture not loaded", e);
		}
		return fgf$state == 1;
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"))
	private int fgf$dark(IntSupplier brand, Operation<Integer> original) {
		return 0xFF0C0D13;
	}

	/** The logo comes in two halves, ours is drawn with the first one. */
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V"))
	private void fgf$logo(GuiGraphics g, RenderPipeline pipe, Identifier logo, int x, int y, float u, float v, int w, int h, int rw, int rh, int tw, int th, int color, Operation<Void> original) {
		if (!fgf$ready()) {
			original.call(g, pipe, logo, x, y, u, v, w, h, rw, rh, tw, th, color);
			return;
		}
		if (u > 0) return;
		int sw = Math.round(g.guiHeight() * 0.62f), sh = sw / 2;
		g.blit(RenderPipelines.GUI_TEXTURED, SPLASH, (g.guiWidth() - sw) / 2, Math.round(g.guiHeight() * 0.44f) - sh / 2, 0, 0, sw, sh, 1024, 512, 1024, 512, color);
	}

	@Unique
	private static final Identifier LIGHT = FgfClient.id("splash_light");
	@Unique
	private static boolean fgf$light;

	/** A soft round spot, made once. */
	@Unique
	private static void fgf$glow(GuiGraphics g, int x, int y, int r, float alpha) {
		if (!fgf$light) {
			NativeImage spot = new NativeImage(64, 64, false);
			for (int py = 0; py < 64; py++) for (int px = 0; px < 64; px++) {
				float d = Mth.clamp(1 - Mth.sqrt((px - 31.5f) * (px - 31.5f) + (py - 31.5f) * (py - 31.5f)) / 32, 0, 1);
				spot.setPixel(px, py, ARGB.color(d * d, 0xFFFFFF));
			}
			Minecraft.getInstance().getTextureManager().register(LIGHT, new DynamicTexture(() -> "atomic light", spot));
			fgf$light = true;
		}
		g.blit(RenderPipelines.GUI_TEXTURED, LIGHT, x - r, y - r, 0, 0, r * 2, r * 2, 64, 64, 64, 64, ARGB.color(alpha, 0x8FE3FF));
	}

	/** One column of a bar with round ends, the edge pixels only partly. */
	@Unique
	private static void fgf$column(GuiGraphics g, int x, int y, int i, int length, int h, int color, float alpha) {
		float r = h / 2f, side = Math.min(i + 0.5f, length - i - 0.5f), dx = Math.max(0, r - side);
		float half = Mth.sqrt(Math.max(0, r * r - dx * dx));
		int solid = Mth.floor(half), mid = y + h / 2;
		g.fill(x + i, mid - solid, x + i + 1, mid + solid, ARGB.color(alpha, color));
		g.fill(x + i, mid - solid - 1, x + i + 1, mid - solid, ARGB.color(alpha * (half - solid), color));
		g.fill(x + i, mid + solid, x + i + 1, mid + solid + 1, ARGB.color(alpha * (half - solid), color));
	}

	/** Drawn in real screen pixels, so it stays smooth at every GUI scale. */
	@Inject(method = "drawProgressBar", at = @At("HEAD"), cancellable = true)
	private void fgf$bar(GuiGraphics g, int l, int t, int r, int b, float alpha, CallbackInfo ci) {
		float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
		int sw = Math.round(g.guiWidth() * scale), sh = Math.round(g.guiHeight() * scale);
		int w = Math.round(sh * 0.4f), h = Math.max(4, Math.round(sh / 180f) * 2), x = (sw - w) / 2, y = Math.round(sh * 0.76f);
		int done = Math.round(w * Mth.clamp(this.currentProgress, 0, 1));
		float sheen = (System.currentTimeMillis() % 1800) / 1800f * (w + h * 20) - h * 10;
		var pose = g.pose();
		pose.pushMatrix();
		pose.scale(1 / scale);
		for (int i = 0; i < w; i++) fgf$column(g, x, y, i, w, h, 0x37343F, alpha);
		if (done >= h) {
			fgf$glow(g, x + done - h / 2, y + h / 2, h * 4, alpha * 0.55f);
			for (int i = 0; i < done; i++) {
				float shine = Math.max(0, 1 - Math.abs(i - sheen) / (h * 8));
				int color = ARGB.srgbLerp(shine * 0.45f, ARGB.srgbLerp(i / (float) w, 0xFF0091C2, 0xFF8FE3FF), 0xFFFFFFFF);
				fgf$column(g, x, y, i, done, h, color & 0xFFFFFF, alpha);
			}
		}
		pose.popMatrix();
		ci.cancel();
	}
}
