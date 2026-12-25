package dev.fgf.setup;

import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Own small process, see {@link Again}. Uses nothing of the game, because the game is closed while it runs. */
final class Curtain extends JPanel {
	private static volatile String text;
	private static volatile float out;
	private final BufferedImage picture;
	private final Color accent;
	private final long since = System.nanoTime();

	private Curtain(BufferedImage picture, int accent) {
		this.picture = picture;
		this.accent = new Color(accent & 0xFFFFFF);
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0;
		int w = getWidth(), h = getHeight();
		float t = (System.nanoTime() - since) / 1e9f, in = Math.min(1, t * 2.2f), s = h / 540f;
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.drawImage(picture, 0, 0, w, h, null);
		g.setColor(new Color(12, 11, 20, (int) (205 * in)));
		g.fillRect(0, 0, w, h);
		g.setComposite(AlphaComposite.SrcOver.derive(in));
		float r = 24 * s, cx = w / 2f, cy = h / 2f - 16 * s;
		var home = g.getTransform();
		for (int i = 0; i < 3; i++) { // the emblem: three paths and a core
			g.setTransform(home);
			g.translate(cx, cy);
			g.rotate(Math.PI / 3 * i);
			g.setColor(accent);
			g.setStroke(new BasicStroke(1.7f * s));
			g.draw(new java.awt.geom.Ellipse2D.Float(-r, -r * 0.38f, 2 * r, r * 0.76f));
			double a = t * (2.6 + i * 0.5) + i * 2;
			float ex = (float) Math.cos(a) * r, ey = (float) Math.sin(a) * r * 0.38f, e = 3.2f * s;
			g.setColor(Color.WHITE);
			g.fill(new java.awt.geom.Ellipse2D.Float(ex - e, ey - e, 2 * e, 2 * e));
		}
		g.setTransform(home);
		float c = (5.5f + (float) Math.sin(t * 3)) * s;
		g.fill(new java.awt.geom.Ellipse2D.Float(cx - c, cy - c, 2 * c, 2 * c));
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(13 * s)));
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(new Color(243, 241, 251));
		g.drawString(text, cx - g.getFontMetrics().stringWidth(text) / 2f, cy + r + 30 * s);
	}

	public static void main(String[] args) throws Exception {
		var in = new DataInputStream(System.in);
		long pid = in.readLong();
		Path shot = Path.of(in.readUTF()), ready = Path.of(in.readUTF());
		int x = in.readInt(), y = in.readInt(), w = in.readInt(), h = in.readInt(), accent = in.readInt();
		String wait = in.readUTF(), taken = in.readUTF(), failed = in.readUTF();
		List<Path> moves = new ArrayList<>(), fresh = new ArrayList<>();
		for (int n = in.readInt() * 2; n > 0; n--) moves.add(Path.of(in.readUTF()));
		for (int n = in.readInt(); n > 0; n--) fresh.add(Path.of(in.readUTF()));
		String classes = in.readUTF(), folder = in.readUTF();
		List<String> cmd = new ArrayList<>();
		for (int n = in.readInt(); n > 0; n--) cmd.add(in.readUTF());
		text = wait;
		BufferedImage picture = ImageIO.read(shot.toFile());
		Files.deleteIfExists(shot);
		JFrame[] frame = new JFrame[1];
		SwingUtilities.invokeAndWait(() -> {
			JFrame f = frame[0] = new JFrame("Atomic Client");
			f.setUndecorated(true);
			f.setAlwaysOnTop(true);
			f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
			f.setContentPane(new Curtain(picture, accent));
			f.setBounds(x, y, w, h);
			f.setVisible(true);
			new Timer(16, e -> {
				if (out > 0) f.setOpacity(Math.max(0, 1 - out));
				f.repaint();
			}).start();
		});
		Thread.sleep(500);
		System.out.write('k');
		System.out.flush();
		var game = ProcessHandle.of(pid);
		if (game.isPresent()) try {
			game.get().onExit().get(60, TimeUnit.SECONDS);
		} catch (java.util.concurrent.TimeoutException e) {
			System.exit(1); // the old game still runs, so nothing is touched
		}
		for (int i = 0; i < moves.size(); i += 2) Swap.patient(moves.get(i), moves.get(i + 1));
		if (!run(cmd, classes, folder, ready)) {
			for (Path f : fresh) Swap.patient(f, f.resolveSibling(".atomic-old").resolve(f.getFileName()));
			text = fresh.isEmpty() ? failed : taken;
			if (fresh.isEmpty() || !run(cmd, classes, folder, ready)) {
				text = failed;
				Thread.sleep(7000);
				System.exit(1);
			}
		}
		for (int i = 1; i <= 20; i++) {
			out = i / 20f;
			Thread.sleep(16);
		}
		System.exit(0);
	}

	/** True when the new game stands behind the curtain, false when it ended before. */
	private static boolean run(List<String> cmd, String classes, String folder, Path ready) throws IOException, InterruptedException {
		Files.deleteIfExists(ready);
		var b = new ProcessBuilder(cmd).directory(new File(folder)).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
		b.environment().put("CLASSPATH", classes); // too long for the command line of Windows
		Process p = b.start();
		for (int i = 0; i < 3000; i++) { // 5 minutes, large packs are slow
			if (Files.exists(ready)) {
				Files.deleteIfExists(ready);
				return true;
			}
			if (!p.isAlive()) return false;
			Thread.sleep(100);
		}
		return true; // slow but alive: show it
	}
}
