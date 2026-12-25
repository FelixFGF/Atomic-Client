package dev.fgf.look;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

class EyesTest {
	private static final int SKIN = 0xFFC69680, HAIR = 0xFF3A2514, WHITE = 0xFFFFFFFF, IRIS = 0xFF3355AA;

	/** Face with hair in the top rows and eyes at the given row; white outside, iris inside. */
	private static IntBinaryOperator face(int row, int tall, int from, boolean overlay) {
		return (x, y) -> {
			boolean over = x >= 40;
			int fx = x - (over ? 40 : 8), fy = y - 8, i = fx < 4 ? 3 - fx : fx - 4;
			boolean eye = fy >= row && fy < row + tall && i >= from && i < from + 2;
			if (over) return overlay && eye ? (i == from ? IRIS : WHITE) : 0;
			return fy < 2 ? HAIR : eye && !overlay ? (i == from ? IRIS : WHITE) : SKIN;
		};
	}

	@Test
	void findsEyesWhereTheSkinHasThem() {
		assertEquals(new Eyes(4, 1, 1, 3), Eyes.find(face(4, 1, 1, false)));
		assertEquals(new Eyes(3, 2, 1, 3), Eyes.find(face(3, 2, 1, false)));
		assertEquals(new Eyes(5, 1, 1, 3), Eyes.find(face(5, 1, 1, true)));
		assertEquals(new Eyes(4, 1, 2, 4), Eyes.find(face(4, 1, 2, false)));
	}

	@Test
	void plainFaceKeepsTheUsualPlace() {
		assertEquals(Eyes.USUAL, Eyes.find((x, y) -> SKIN));
	}

	/** All skins that come with the game have two pixels per eye, white outside and iris inside, in row 4. */
	@Test
	void gameSkins() throws Exception {
		for (String n : new String[]{"alex", "ari", "efe", "kai", "makena", "noor", "steve", "sunny", "zuri"}) for (String m : new String[]{"wide", "slim"}) {
			try (var in = getClass().getResourceAsStream("/assets/minecraft/textures/entity/player/" + m + "/" + n + ".png")) {
				if (in == null) continue;
				var img = javax.imageio.ImageIO.read(in);
				assertEquals(new Eyes(4, 1, 1, 3), Eyes.find(img::getRGB), m + " " + n);
			}
		}
	}
}
