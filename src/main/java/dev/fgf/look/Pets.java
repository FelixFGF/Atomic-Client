package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/** All pets around: who plays with whom, and drawing them in the world. They are drawn on their own, so a pet stays when its owner is out of the picture. */
public final class Pets {
	private static final int MOST = 64, FAR = 64;
	private static final Player[] OWNERS = new Player[MOST];
	private static final Pet[] ALL = new Pet[MOST];
	private static final Outfit[] LOOKS = new Outfit[MOST];
	private static final double[] AT = new double[MOST * 2];
	private static final long[] SEEDS = new long[MOST];
	private static final int[] WITH = new int[MOST];
	private static int count;
	/** Nanoseconds of the last tick and the last frame, for the test of the cost. */
	public static long tickCost, drawCost;

	private Pets() {
	}

	private static net.minecraft.client.KeyMapping stroke;
	private static boolean used;

	static void register() {
		stroke = dev.fgf.FgfClient.key("pet_stroke", org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN); // unbound: V belongs to voice chat mods, the empty hand does it too
		WorldRenderEvents.BEFORE_ENTITIES.register(ctx -> dev.fgf.core.Safe.run("pets", () -> draw(ctx.commandQueue())));
	}

	/** Where the pet of a player is, for tests. */
	public static net.minecraft.world.phys.Vec3 place(Player p) {
		Pet a = Wear.of(p).motion.pet;
		return new net.minecraft.world.phys.Vec3(a.x, a.y, a.z);
	}

	/** Once per tick, only near you. */
	static void tick() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			clear();
			return;
		}
		if (mc.isPaused()) return;
		long start = System.nanoTime();
		clear();
		for (var p : mc.level.players()) {
			if (p.getId() == Wear.puppet) continue; // shares the outfit with you
			Outfit o = Wear.of(p);
			if (o == null) continue;
			Pet pet = o.motion.pet;
			pet.look(p);
			// no pet beside somebody who cannot be seen: it would give them away
			if (o.pet == 0 || p.isInvisible() || p.isSpectator() || count == MOST || p.distanceToSqr(mc.player) > FAR * FAR) {
				pet.placed = false;
				continue;
			}
			OWNERS[count] = p;
			ALL[count] = pet;
			LOOKS[count] = o;
			AT[count * 2] = p.getX();
			AT[count * 2 + 1] = p.getZ();
			SEEDS[count++] = Pet.seed(p.getUUID());
		}
		Pet.pairs(AT, SEEDS, count, WITH);
		for (int i = 0; i < count; i++) {
			int j = WITH[i];
			boolean two = j >= 0 && Math.abs(OWNERS[i].getY() - OWNERS[j].getY()) < 2;
			ALL[i].ahead = LOOKS[i] == Wear.own && Wear.pet.firstPerson.v && mc.options.getCameraType().isFirstPerson();
			ALL[i].tick(OWNERS[i], LOOKS[i].pet, two ? OWNERS[j] : null, two ? ALL[j] : null);
		}
		boolean press = mc.options.keyUse.isDown() && mc.player.getMainHandItem().isEmpty(), now = false;
		while (stroke.consumeClick()) now = true;
		if (mc.screen == null && (now || press && !used)) stroke(mc.player);
		used = press;
		tickCost = System.nanoTime() - start;
	}

	/** The pet in front of the eyes, within reach. Returns whether one was there. */
	public static boolean stroke(Player by) {
		var eye = by.getEyePosition();
		var look = by.getViewVector(1);
		for (int i = 0; i < count; i++) {
			Pet a = ALL[i];
			if (!a.placed) continue;
			var to = new net.minecraft.world.phys.Vec3(a.x, a.y + 0.35, a.z).subtract(eye);
			double far = to.length();
			// a small thing near the ground: generous aim
			if (far > 3.6 || to.scale(1 / far).dot(look) < Math.cos(Math.min(0.5, 0.6 / far))) continue;
			a.stroke(by.level());
			by.swing(net.minecraft.world.InteractionHand.MAIN_HAND, false); // only the picture, no packet
			return true;
		}
		return false;
	}

	private static void clear() {
		java.util.Arrays.fill(OWNERS, 0, count, null);
		java.util.Arrays.fill(ALL, 0, count, null);
		java.util.Arrays.fill(LOOKS, 0, count, null);
		count = 0;
	}

	private static void draw(SubmitNodeCollector out) {
		if (count == 0 || Finale.active()) return;
		long start = System.nanoTime();
		var mc = Minecraft.getInstance();
		if (mc.level == null) return;
		var cam = mc.gameRenderer.getMainCamera();
		var at = cam.position();
		var ahead = cam.forwardVector();
		float now = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), age = (mc.level.getGameTime() % 72000 + now) / 20;
		PoseStack p = new PoseStack();
		try {
			for (int i = 0; i < count; i++) {
				Pet a = ALL[i];
				Outfit o = LOOKS[i];
				if (!a.placed || o.pet == 0) continue;
				boolean own = o == Wear.own;
				if (own && !Wear.pet.firstPerson.v && mc.options.getCameraType().isFirstPerson()) continue;
				if (own && a.act == Pet.Act.PERCH && mc.options.getCameraType().isFirstPerson() && a.y - OWNERS[i].getY() > 1) continue; // it would sit in front of your eyes
				double x = Mth.lerp(now, a.xo, a.x), y = Mth.lerp(now, a.yo, a.y), z = Mth.lerp(now, a.zo, a.z);
				float dx = (float) (x - at.x), dy = (float) (y - at.y), dz = (float) (z - at.z);
				if (dx * ahead.x() + dy * ahead.y() + dz * ahead.z() < -1.5f) continue; // behind you
				int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(x, y + 0.3, z));
				Model3d.style = own ? Emotes.pixel() : Emotes.pixel(o.pixel);
				p.pushPose();
				p.translate(dx, dy, dz);
				if (a.toy != 0) toy(p, out, light, a, now, x, y, z, age);
				p.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(now, a.yawo, a.yaw)));
				figure(p, out, light, o.pet, own ? Wear.pet.scale() : 1, a, now, age);
				p.popPose();
			}
		} finally {
			Model3d.style = null;
		}
		drawCost = System.nanoTime() - start;
	}

	/** One pet at its place, a = null: a quiet one for menus. */
	static void figure(PoseStack p, SubmitNodeCollector out, int light, int kind, float k, Pet a, float now, float age) {
		var body = Pet.body(kind);
		boolean flies = body == Pet.Body.HOVER || body == Pet.Body.BIRD, four = body == Pet.Body.FOUR;
		float step = a == null ? 0 : Mth.lerp(now, a.strideo, a.stride), pace = a == null ? 0 : Mth.lerp(now, a.paceo, a.pace);
		boolean still = a != null && body == Pet.Body.BIRD && switch (a.act) { // landed
			case SIT, GROOM, SLEEP, STRETCH, NEAR, NAP, SNIFF, PERCH -> pace < 0.3f;
			default -> false;
		};
		float hop = body == Pet.Body.HOP ? Math.abs(Mth.sin(step * 0.5f)) * 0.16f * pace : 0, sway = Mth.sin(step) * pace;
		if (!flies && (a == null || !a.swims && !a.flying)) PlayerLook.shadow(p, out, 0.24f * k, 0.35f);
		p.translate(0, (still ? 0 : flies ? 0.06f * Mth.sin(age * 1.9f) : hop) + k * at(a, now, Pet.LIFT), 0);
		if (flies && !still) p.mulPose(Axis.XP.rotationDegrees(-16 * pace));
		else if (body == Pet.Body.WADDLE) p.mulPose(Axis.ZP.rotationDegrees(9 * sway));
		else if (four) p.mulPose(Axis.ZP.rotationDegrees(2.5f * sway));
		p.mulPose(Axis.ZP.rotationDegrees(at(a, now, Pet.ROLL)));
		float squash = (body == Pet.Body.HOP ? 1 + 0.10f * pace * Mth.cos(step) : 1 + 0.012f * Mth.sin(age * 2.4f)) + at(a, now, Pet.SQUASH);
		p.scale(k * (2 - squash), k * squash, k * (2 - squash));
		float pitch = at(a, now, Pet.PITCH), hip = Pet.hip(kind), back = Pet.back(kind), tuck = at(a, now, Pet.TUCK), spread = at(a, now, Pet.SPREAD);
		Model3d.get(Wear.PET_FILES[kind]).bend(p, out, light, 0, (part, px, py, pz, q) -> {
			int side = part.endsWith("_r") ? 1 : -1;
			boolean leg = part.startsWith("leg"), arm = part.startsWith("arm");
			if (pitch != 0 && !(leg && four)) { // the body turns about its hips and takes everything along but the hind legs
				q.translate(-px, hip - py, back - pz);
				q.mulPose(Axis.XP.rotationDegrees(pitch));
				q.translate(px, py - hip, pz - back);
			}
			if (tuck > 0.01f && (leg || arm || part.equals("head"))) {
				q.translate(-px * 0.45f * tuck, 0.05f * tuck, -pz * 0.75f * tuck);
				q.scale(1 - 0.35f * tuck, 1 - 0.35f * tuck, 1 - 0.35f * tuck);
			}
			if (still && part.endsWith("_flap")) q.mulPose(Axis.YP.rotationDegrees((part.contains("_l") ? -1 : 1) * -6)); // folded
			else Idle.apply(part, q, flies && part.endsWith("_flap") ? age * (2.2f + 2 * pace) : age);
			if (part.equals("head")) {
				q.mulPose(Axis.YP.rotationDegrees(-at(a, now, Pet.HEAD_Y) + (a == null ? 14 * Mth.sin(age * 0.7f) : 0)));
				q.mulPose(Axis.XP.rotationDegrees(at(a, now, Pet.HEAD_X)));
				q.mulPose(Axis.ZP.rotationDegrees(at(a, now, Pet.HEAD_Z) + 3 * Mth.sin(age * 1.3f)));
			} else if (part.startsWith("rotor")) q.mulPose(Axis.YP.rotationDegrees(age * 1500 % 360));
			else if (part.startsWith("tail")) q.mulPose(Axis.YP.rotationDegrees(at(a, now, Pet.TAIL)));
			else if (four && arm) q.mulPose(Axis.XP.rotationDegrees(at(a, now, side > 0 ? Pet.ARM_R : Pet.ARM_L) - 34 * pace * Mth.sin(step) * side));
			else if (arm) q.mulPose(Axis.ZP.rotationDegrees(side * (8 + 8 * Mth.sin(age * 3) + 26 * pace + spread)));
			else if (leg) q.mulPose(Axis.XP.rotationDegrees(at(a, now, side > 0 ? Pet.LEG_R : Pet.LEG_L) + 34 * pace * Mth.sin(step) * side));
		});
	}

	private static float at(Pet a, float now, int i) {
		return a == null ? 0 : Mth.lerp(now, a.poseo[i], a.pose[i]);
	}

	/** The ball or the butterfly. */
	private static void toy(PoseStack p, SubmitNodeCollector out, int light, Pet a, float now, double x, double y, double z, float age) {
		p.pushPose();
		p.translate(Mth.lerp(now, a.toyXo, a.toyX) - x, Mth.lerp(now, a.toyYo, a.toyY) - y, Mth.lerp(now, a.toyZo, a.toyZ) - z);
		if (a.toy == 1) out.submitCustomGeometry(p, RenderTypes.entityCutoutNoCull(Model3d.WHITE), (m, v) -> {
			box(m, v, light, -0.075f, -0.05f, -0.05f, 0.075f, 0.05f, 0.05f, 0xFFE0453C);
			box(m, v, light, -0.05f, -0.075f, -0.05f, 0.05f, 0.075f, 0.05f, 0xFFE0453C);
			box(m, v, light, -0.05f, -0.05f, -0.075f, 0.05f, 0.05f, 0.075f, 0xFFFFF1DC);
		});
		else {
			float flap = 62 * Mth.sin(age * 21);
			p.mulPose(Axis.YP.rotationDegrees(age * 70 % 360));
			for (int s = -1; s <= 1; s += 2) {
				int side = s;
				p.pushPose();
				p.mulPose(Axis.ZP.rotationDegrees(side * flap));
				out.submitCustomGeometry(p, RenderTypes.entityCutoutNoCull(Model3d.WHITE), (m, v) -> {
					box(m, v, light, Math.min(0, side * 0.09f), 0, -0.09f, Math.max(0, side * 0.09f), 0.008f, 0, 0xFFFF9A2E);
					box(m, v, light, Math.min(0, side * 0.06f), 0, 0, Math.max(0, side * 0.06f), 0.008f, 0.06f, 0xFFFFD15A);
				});
				p.popPose();
			}
		}
		p.popPose();
	}

	private static void box(PoseStack.Pose m, com.mojang.blaze3d.vertex.VertexConsumer v, int light, float x0, float y0, float z0, float x1, float y1, float z1, int color) {
		for (int f = 0; f < 6; f++) {
			int axis = f >> 1, u = (axis + 1) % 3, w = (axis + 2) % 3;
			boolean high = (f & 1) == 1;
			for (int q = 0; q < 4; q++) {
				boolean a = high ? q == 1 || q == 2 : q >= 2, b = high ? q >= 2 : q == 1 || q == 2;
				boolean bx = axis == 0 ? high : u == 0 ? a : b, by = axis == 1 ? high : u == 1 ? a : b, bz = axis == 2 ? high : u == 2 ? a : b;
				v.addVertex(m, bx ? x1 : x0, by ? y1 : y0, bz ? z1 : z0).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
						.setNormal(m, axis == 0 ? high ? 1 : -1 : 0, axis == 1 ? high ? 1 : -1 : 0, axis == 2 ? high ? 1 : -1 : 0);
			}
		}
	}
}
