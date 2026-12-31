package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * Small idle motion of model parts, chosen by the last word of the part name (see tools/models/gear.py):
 * spinX/Y/Z[r][deg per second], bob, pulse, blink, sway, flap. Axes are those of the game: Y is up, Z is front to back.
 */
final class Idle {
	private Idle() {
	}

	static void apply(String part, PoseStack q, float age) {
		String tag = part.substring(part.lastIndexOf('_') + 1);
		if (tag.startsWith("spin") && tag.length() > 4) {
			String rest = tag.substring(5);
			boolean back = rest.startsWith("r");
			if (back) rest = rest.substring(1);
			float speed = rest.isEmpty() ? 60 : Integer.parseInt(rest);
			float deg = age * speed * (back ? -1 : 1) % 360;
			q.mulPose(switch (tag.charAt(4)) {
				case 'X' -> Axis.XP.rotationDegrees(deg);
				case 'Y' -> Axis.YP.rotationDegrees(deg);
				default -> Axis.ZP.rotationDegrees(deg);
			});
		} else switch (tag) {
			case "bob" -> q.translate(0, 0.035f * Mth.sin(age * 2.2f), 0);
			case "pulse" -> {
				float k = 1 + 0.09f * Mth.sin(age * 3.4f);
				q.scale(k, k, k);
			}
			case "blink" -> {
				float k = age * 1.6f % 1 < 0.72f ? 1 : 0.001f; // a light that goes out for a moment
				q.scale(k, k, k);
			}
			case "sway" -> q.mulPose(Axis.ZP.rotationDegrees(4 * Mth.sin(age * 1.6f)));
			case "flap" -> q.mulPose(Axis.YP.rotationDegrees((part.contains("_l") ? -1 : 1) * (9 + 11 * Mth.sin(age * 2.6f))));
			default -> {
			}
		}
	}
}
