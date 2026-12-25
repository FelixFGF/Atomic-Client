package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.fgf.FgfClient;
import dev.fgf.look.Model3d;
import dev.fgf.render.Fx;
import dev.fgf.ui.Theme;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EndCrystalRenderer;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Other model for end crystals at the same place. */
@Mixin(EndCrystalRenderer.class)
public abstract class EndCrystalRendererMixin {
	@Unique
	private static final Identifier FRAME = FgfClient.id("textures/entity/crystal_frame.png"), GLASS = FgfClient.id("textures/entity/crystal_glass.png");

	@WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
	private void fgf$look(SubmitNodeCollector out, Model<Object> model, Object state, PoseStack pose, RenderType type, int light, int overlay, int outline, ModelFeatureRenderer.CrumblingOverlay crumbling, Operation<Void> original) {
		Fx.Crystals c = Fx.Crystals.self;
		if (c == null || !c.on()) {
			original.call(out, model, state, pose, type, light, overlay, outline, crumbling);
			return;
		}
		if (c.kind.v >= Fx.Crystals.GLASS) {
			boolean frame = c.kind.v == Fx.Crystals.FRAME;
			((EndCrystalRenderState) state).showsBottom &= c.base.v;
			RenderType look = frame ? RenderTypes.eyes(FRAME) : RenderTypes.entityTranslucent(GLASS);
			int color = frame ? c.color.v | 0xFF000000 : Theme.alpha(c.color.v | 0xFF000000, c.clear.f() / 100);
			out.submitModel(model, state, pose, look, LightTexture.FULL_BRIGHT, overlay, color, null, outline, crumbling);
			return;
		}
		float t = ((EndCrystalRenderState) state).ageInTicks / 20, k = c.size.f() * 0.5f;
		pose.pushPose();
		pose.translate(0, 1.0f + (c.bob.v ? 0.12f * Mth.sin(t * 2.4f) : 0), 0);
		pose.mulPose(Axis.YP.rotation(t * 1.6f * c.spin.f()));
		pose.scale(k, k, k);
		Model3d.get(Fx.Crystals.FILES[c.kind.v]).submit(pose, out, light, 0, null);
		pose.popPose();
	}
}
