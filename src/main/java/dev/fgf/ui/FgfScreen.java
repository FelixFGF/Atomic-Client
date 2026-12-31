package dev.fgf.ui;

import dev.fgf.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Base of all own screens: 540 units high regardless of the game's GUI scale, with open and close animation. */
public abstract class FgfScreen extends Screen {
	/** User factor for own screens. */
	public static float scaleFactor = 1;

	/** Screen units to GUI units of the screen that draws now. */
	public static float unit = 1;

	protected final Ui ui = new Ui();
	protected final Screen parent;
	protected float vw, vh, k = 1;
	/** 0 closed, 1 open, overshoots a little. */
	protected final Spring open = new Spring(0, 300, 27);
	private boolean closing;
	private Runnable afterClose;
	private long last;
	/** Something was pressed: look for a change once it is through. */
	private boolean touched = true;

	protected FgfScreen(String title, Screen parent) {
		super(Component.literal(title));
		this.parent = parent;
	}

	protected abstract void draw(float in);

	@Override
	public final void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		dev.fgf.menu.Scenes.motion();
		long now = Anim.now();
		float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		k = height / 540f * scaleFactor;
		unit = k;
		vw = width / k;
		vh = height / k;
		var win = minecraft.getWindow();
		ui.mx = (float) (minecraft.mouseHandler.xpos() * width / Math.max(1, win.getScreenWidth())) / k;
		ui.my = (float) (minecraft.mouseHandler.ypos() * height / Math.max(1, win.getScreenHeight())) / k;
		if (dev.fgf.menu.Change.running() && !closing) open.snap(1); // the passage brings the page, a second fade would only make it late
		float in = open.to(closing ? 0 : 1, dt);
		if (minecraft.level == null) dev.fgf.menu.Scenes.show(this instanceof dev.fgf.menu.MenuScreen m ? m.zoom : 1.25f);
		g.pose().pushMatrix();
		g.pose().scale(k, k);
		ui.begin(g);
		ui.stepped = Theme.stepped;
		ui.rollFocus();
		ui.frame(dt);
		if (minecraft.level == null) dev.fgf.menu.Scenes.fallback(ui, vw, vh);
		try {
			draw(in);
		} catch (RuntimeException | LinkageError e) {
			dev.fgf.core.Safe.failed(getTitle().getString(), e);
			Toasts.bad(dev.fgf.core.T.t("This page had an error and was closed, details are in the log"));
			minecraft.execute(() -> minecraft.setScreen(parent)); // no parent: back to the game or to the title screen
		}
		if (touched && !ui.down && !busy()) {
			touched = false;
			dev.fgf.core.Undo.note();
		}
		ui.alpha = 1;
		ui.end(vw, vh);
		Toasts.draw(ui, vw, 10);
		ui.flush();
		g.pose().popMatrix();
		dev.fgf.media.Clips.mark(g);
		dev.fgf.menu.Scenes.curtain(g);
		if (closing && in < 0.03f) {
			Runnable r = afterClose;
			closing = false;
			if (r != null) r.run();
			else minecraft.setScreen(parent);
		}
	}

	/** Ctrl (or the Windows/Command key), as the event names it or as it is held. */
	protected static boolean control(KeyEvent e) {
		return (e.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0
				|| com.mojang.blaze3d.platform.InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), GLFW.GLFW_KEY_LEFT_CONTROL);
	}

	/** True while one change is still being made, so undo takes it as one step. */
	protected boolean busy() {
		return false;
	}

	/** Own screens bring their own background. */
	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
	}

	@Override
	public void onClose() {
		leave(null);
	}

	/** Plays the closing animation, then runs the action or returns to the parent. */
	protected void leave(Runnable then) {
		if (closing) return;
		Config.save();
		if (minecraft.level == null && dev.fgf.menu.Change.active()) { // the passage is the way out
			if (then != null) then.run();
			else minecraft.setScreen(parent);
			return;
		}
		afterClose = then;
		closing = true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		if (e.button() == 0 && Toasts.click(ui.mx, ui.my)) return true;
		if (!closing) ui.press(e.button());
		ui.doubled |= doubled && e.button() == 0;
		touched = true;
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		ui.release(e.button());
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		ui.scroll += (float) dy;
		touched = true;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.key() == GLFW.GLFW_KEY_ESCAPE && !ui.typing()) {
			if (ui.popupOpen()) ui.closePopup();
			else if (shouldCloseOnEsc()) onClose();
			return true;
		}
		if (e.key() == GLFW.GLFW_KEY_ESCAPE) ui.blur();
		if (!ui.typing() && control(e)) {
			String letter = GLFW.glfwGetKeyName(e.key(), e.scancode()); // the letter of the user's layout, not the place of the key
			boolean shift = (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
			if ("z".equals(letter) && !shift) {
				dev.fgf.core.Undo.back();
				return true;
			}
			if ("y".equals(letter) || "z".equals(letter)) {
				dev.fgf.core.Undo.forward();
				return true;
			}
		}
		touched = true;
		ui.key(e);
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (e.isAllowedChatCharacter()) ui.type(e.codepointAsString());
		return true;
	}

	@Override
	public void removed() {
		ui.drop();
		Config.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	protected static Minecraft mc() {
		return Minecraft.getInstance();
	}
}
