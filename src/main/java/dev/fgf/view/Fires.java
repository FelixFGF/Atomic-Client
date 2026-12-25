package dev.fgf.view;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BaseFireBlock;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;

/** Lower flames on burning blocks. Works on the finished model, so it is the same with and without Sodium. */
final class Fires {
	private static volatile float height = 1;

	private Fires() {
	}

	static void register() {
		ModelLoadingPlugin.register(p -> p.modifyBlockModelAfterBake().register((model, context) -> context.state().getBlock() instanceof BaseFireBlock ? new Low(model) : model));
	}

	/** Chunks are drawn again only if the height really changed. */
	static void height(float h) {
		if (h == height) return;
		height = h;
		var mc = Minecraft.getInstance();
		if (mc.level != null) mc.levelRenderer.allChanged();
	}

	private static final class Low extends WrapperBlockStateModel {
		Low(BlockStateModel model) {
			super(model);
		}

		@Override
		public void collectParts(RandomSource random, List<BlockModelPart> out) {
			float h = height;
			if (h >= 1) {
				super.collectParts(random, out);
				return;
			}
			var parts = new ArrayList<BlockModelPart>();
			super.collectParts(random, parts);
			for (BlockModelPart p : parts) out.add(new Part(p, h));
		}

		@Override
		public void emitQuads(net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter emitter, net.minecraft.world.level.BlockAndTintGetter level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, RandomSource random, java.util.function.Predicate<Direction> cull) {
			float h = height;
			if (h < 1) emitter.pushTransform(q -> {
				for (int i = 0; i < 4; i++) q.pos(i, q.x(i), q.y(i) * h, q.z(i));
				return true;
			});
			super.emitQuads(emitter, level, pos, state, random, cull);
			if (h < 1) emitter.popTransform();
		}

		@Override
		public Object createGeometryKey(net.minecraft.world.level.BlockAndTintGetter level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, RandomSource random) {
			return null;
		}
	}

	private record Part(BlockModelPart of, float h) implements BlockModelPart {
		@Override
		public List<BakedQuad> getQuads(Direction side) {
			var out = new ArrayList<BakedQuad>();
			for (BakedQuad q : of.getQuads(side)) out.add(new BakedQuad(low(q.position0()), low(q.position1()), low(q.position2()), low(q.position3()), q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), q.tintIndex(), q.direction(), q.sprite(), q.shade(), q.lightEmission()));
			return out;
		}

		private Vector3f low(Vector3fc p) {
			return new Vector3f(p.x(), p.y() * h, p.z());
		}

		@Override
		public boolean useAmbientOcclusion() {
			return of.useAmbientOcclusion();
		}

		@Override
		public TextureAtlasSprite particleIcon() {
			return of.particleIcon();
		}
	}
}
