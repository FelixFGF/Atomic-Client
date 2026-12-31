package dev.fgf.hud;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Draw;
import dev.fgf.ui.OverlayScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/** Chat look and comfort: moving lines, own field, player list, copying, marked mentions, repeats as (x3). Only shows what arrived. */
public final class Chat extends Module implements OverlayScreen.Custom {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm ");
	private static final GuiMessageTag MENTION = new GuiMessageTag(0xFFC447, null, null, "Mention");
	public static Chat self;
	public final Setting.Choice style = choice("style", "Background", 1, "Classic", "Atomic", "None");
	private final Setting.Num solid = num("solid", "Background strength", 45, 0, 100, 5, "%");
	private final Setting.Choice arrive = choice("arrive", "New messages", 0, "Slide in from the left", "Rise from below", "Fade in", "Just appear");
	private final Setting.Num speed = num("speed", "Length of the animation", 220, 60, 800, 20, " ms");
	private final Setting.Num lift = num("lift", "Height above the hotbar", 10, 0, 200, 2, "");
	public final Setting.Bool bars = bool("bars", "Grey marks at the left edge", false);
	private final Setting.Bool mention = bool("mention", "Mark messages with my name", true);
	private final Setting.Bool ping = bool("mention_sound", "Sound when my name appears", false);
	private final Setting.Bool heads = bool("heads", "Head of the writer in front of messages", true);
	private final Setting.Bool replies = bool("replies", "Replies with \"Go to message\"", true), replySound = bool("reply_sound", "Sound when somebody replies to you", true);
	private final Setting.Bool stamps = bool("timestamps", "Time in front of messages", true);
	private final Setting.Bool stack = bool("stack", "Count repeated messages", true);
	private final Setting.Bool copy = bool("copy", "Right click copies a message", true);
	private final Setting.Bool draft = bool("draft", "Keep typed text when the chat closes", true);
	public final Setting.Bool players = bool("players", "Player list at the bottom right", true);
	public final Setting.Num history = num("history", "Kept messages", 1000, 100, 5000, 100, "");
	/** The size settings of the game itself, shown here because nobody finds them there. */
	private final Setting.Num width = new Setting.Num("w", "Width", 100, 0, 100, 1, "%"), size = new Setting.Num("s", "Text size", 100, 10, 100, 1, "%"),
			tall = new Setting.Num("h", "Height while playing", 50, 0, 100, 1, "%"), open = new Setting.Num("o", "Height while writing", 100, 0, 100, 1, "%"), gap = new Setting.Num("g", "Line spacing", 0, 0, 100, 5, "%");
	private static final Map<FormattedCharSequence, Long> BORN = new WeakHashMap<>();
	private static final Draw DRAW = new Draw();
	private static String lastText = "";
	private static int repeats;
	private static long opened, moved;
	private static float push;

	public Chat() {
		super("chat", "Better chat", Category.HUD, Cost.NONE, Risk.SAFE, true, "Look, size and motion of the chat. With player list, copying, marked mentions and counted repeats.");
		self = this;
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			if (System.nanoTime() - opened > 1_000_000_000L) opened = System.nanoTime();
			ScreenEvents.remove(screen).register(s -> opened = 0);
			if (!on()) return;
			if (players.v && !FabricLoader.getInstance().isModLoaded("tabshift")) ChatPlayers.attach((ChatScreen) screen, w, h);
			if (copy.v) ChatMenu.attach((ChatScreen) screen, h);
		});
	}

	/** Added to the chat of the game. */
	public interface Lines {
		/** Whole message below the pointer or null. */
		String fgf$at(double x, double y);

		/** Scrolls to the newest message of that player with these words and points at it. */
		boolean fgf$jump(String who, String words);
	}

	/** Colour of a line background. Keeps the fade of vanilla. */
	public static int line(int vanilla) {
		if (self == null || !self.on() || self.style.v == 0) return vanilla;
		if (self.style.v == 2) return 0;
		return Theme.alpha(Theme.WINDOW | 0xFF000000, Math.min(1, (vanilla >>> 24) / 127f) * self.solid.f() / 100);
	}

	public static int lift() {
		return self != null && self.on() ? self.lift.i() : 0;
	}

	/** A new message was split into lines. */
	public static void arrived(FormattedCharSequence line, int height) {
		if (self == null || !self.on() || self.arrive.v == 3 || !Anim.enabled) return;
		push = shift() + height;
		moved = System.nanoTime();
		BORN.put(line, moved);
	}

	private static float left(long since) {
		return 1 - Anim.outCubic(Anim.clamp01((System.nanoTime() - since) / 1e6f / self.speed.f()));
	}

	/** How far the whole chat still has to rise. */
	public static float shift() {
		return self == null || !self.on() || push == 0 ? 0 : push * left(moved);
	}

	/** 1 = just arrived, 0 = in place. */
	public static float fresh(FormattedCharSequence line) {
		if (BORN.isEmpty()) return 0;
		Long t = BORN.get(line);
		if (t == null) return 0;
		float f = left(t);
		if (f <= 0) BORN.remove(line);
		return f;
	}

	public static float slide(float fresh) {
		return self.arrive.v == 0 ? -46 * fresh : 0;
	}

	/** Field for writing. Returns how far it still is below its place. */
	public static float field(GuiGraphics g, int x0, int y0, int x1, int y1) {
		DRAW.begin(g);
		DRAW.glass(x0, y0, x1 - x0, y1 - y0, 3, Theme.glass(0xB0));
		DRAW.rect(x0, y0, 1.6f, y1 - y0, 0.8f, Theme.accent);
		DRAW.flush();
		return 0;
	}

	public static float opening() {
		return opened == 0 || self == null || !self.on() || !Anim.enabled ? 0 : 1 - Anim.outCubic(Anim.clamp01((System.nanoTime() - opened) / 1.8e8f));
	}

	public static GuiMessageTag tag(Component c, GuiMessageTag old) {
		var mc = Minecraft.getInstance();
		if (self == null || !self.on() || mc.player == null) return old;
		if (self.replies.v && repliesTo(c.getString(), mc.player.getGameProfile().name())) {
			if (self.replySound.v) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.4f, 0.6f));
			return MENTION;
		}
		if (!(self.mention.v || self.ping.v)) return old;
		if (!mentions(c.getString(), mc.player.getGameProfile().name())) return old;
		if (self.ping.v) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.4f, 0.4f));
		return self.mention.v ? MENTION : old;
	}

	public static boolean marked(GuiMessageTag t) {
		return t == MENTION;
	}

	private static final Pattern FROM = Pattern.compile("^(?:\\d\\d:\\d\\d )?(?:⚛ )?(?:<([^>]{1,40})>|((?:\\[[^\\]]{1,24}\\] ?){0,3}\\w{2,16})(?: \\[[^\\]]{1,24}\\])? ?[:»]) ?(.*)$", Pattern.DOTALL);

	/** How a head of a player reads as text. */
	private static final Pattern HEAD = Pattern.compile("\\[(?:\\w{1,16}|unknown player) head\\] ?|\uFFFC ?");
	/** A reply as the menu of a message writes it, so that it also reads well without Atomic. */
	private static final Pattern REPLY = Pattern.compile("@(\\w{2,16}) \\(\"(.{1,34}?)\"\\) ?");
	/** The same reply as it stands in the chat: arrow, name, quote and button. */
	private static final Pattern SHOWN = Pattern.compile("\u21aa \\w{2,16} \".{1,34}?\" \\[[^\\]]*\\] ?");
	private static final String GO = "|atomic-go:";

	static String clean(String line) {
		return HEAD.matcher(line).replaceAll("");
	}

	/** The words of a line without time and writer. */
	static String body(String line) {
		var m = FROM.matcher(clean(line));
		return m.matches() ? m.group(3) : clean(line);
	}

	/** What a reply quotes: the words alone, without the quote and button of an earlier reply. */
	static String quote(String line) {
		String said = SHOWN.matcher(body(line)).replaceFirst("");
		return REPLY.matcher(said).replaceFirst("").replace('"', '\'').strip();
	}

	/** True if somebody else answers to something this player wrote. */
	static boolean repliesTo(String line, String me) {
		var r = REPLY.matcher(body(line));
		return r.find() && r.group(1).equalsIgnoreCase(me) && !me.equalsIgnoreCase(sender(line));
	}

	/** "@Anna ("see you there")" becomes a short quote with a button that jumps to the message. */
	private static Component reply(Component c) {
		String text = c.getString();
		var r = REPLY.matcher(text);
		if (!r.find()) return c;
		String who = r.group(1), said = r.group(2), find = said.endsWith("...") ? said.substring(0, said.length() - 3) : said;
		var out = Component.empty();
		int[] at = {0};
		boolean[] done = {false};
		c.visit((style, part) -> {
			int from = at[0], to = from + part.length();
			at[0] = to;
			if (from < r.start()) out.append(Component.literal(part.substring(0, Math.min(part.length(), r.start() - from))).withStyle(style));
			if (!done[0] && to > r.start()) {
				done[0] = true;
				out.append(Component.literal("\u21aa " + who + " ").withStyle(s -> s.withColor(0xFFC447).withBold(true)));
				out.append(Component.literal("\"" + said + "\" ").withStyle(ChatFormatting.GRAY));
				out.append(Component.literal("[" + dev.fgf.core.T.t("Go to message") + "] ").withStyle(s -> s.withColor(0xFFD75E).withClickEvent(
						new net.minecraft.network.chat.ClickEvent.OpenFile(GO + who + "\t" + find))));
			}
			if (to > r.end()) out.append(Component.literal(part.substring(Math.max(0, r.end() - from))).withStyle(style));
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		return out;
	}

	/** A click on "Go to message". False = not ours. */
	public static boolean goClick(net.minecraft.network.chat.ClickEvent e) {
		if (!(e instanceof net.minecraft.network.chat.ClickEvent.OpenFile f) || !f.path().startsWith(GO)) return false;
		String[] a = f.path().substring(GO.length()).split("\t", 2);
		if (a.length == 2 && !((Lines) Minecraft.getInstance().gui.getChat()).fgf$jump(a[0], a[1])) dev.fgf.ui.Toasts.info(dev.fgf.core.T.t("That message is no longer in the chat"));
		return true;
	}

	/** True if this line was written by that player and holds these words. */
	public static boolean written(String line, String who, String words) {
		return who.equalsIgnoreCase(sender(line)) && body(line).replace('"', '\'').contains(words);
	}

	/** Lets a line slide in once more, so the eye finds it. */
	public static void point(FormattedCharSequence line) {
		BORN.put(line, System.nanoTime());
	}

	/** Name of who wrote this line, null for messages of the server. */
	static String sender(String line) {
		var m = FROM.matcher(clean(line));
		if (!m.matches()) return null;
		var n = Pattern.compile("(\\w{2,16})\\W*$").matcher(m.group(1) != null ? m.group(1) : m.group(2));
		return n.find() ? n.group(1) : null;
	}

	/** The writer uses Atomic too: they see replies and marks. */
	private static boolean atomic(String line) {
		var mc = Minecraft.getInstance();
		String name = sender(line);
		if (name == null || mc.getConnection() == null) return false;
		var p = mc.getConnection().getPlayerInfo(name);
		if (p == null) return false;
		var id = p.getProfile().id();
		return dev.fgf.look.Wear.OTHERS.containsKey(id) || dev.fgf.social.Relay.FRIENDS.containsKey(id) || mc.player != null && id.equals(mc.player.getUUID()) && dev.fgf.social.Relay.connected();
	}

	/** My name as a whole word in the text of someone else: "<Anna> hi Felix", "[VIP] Anna: Felix". */
	static boolean mentions(String line, String me) {
		var m = FROM.matcher(clean(line));
		if (!m.matches()) return false;
		String from = m.group(1) != null ? m.group(1) : m.group(2);
		var name = Pattern.compile("(?<!\\w)" + Pattern.quote(me) + "(?!\\w)", Pattern.CASE_INSENSITIVE);
		return !name.matcher(from).find() && name.matcher(m.group(3)).find();
	}

	/** Called for every new message. Returns what is shown. removeLast is run if the previous line is replaced. */
	public static Component decorate(Component c, Runnable removeLast) {
		if (self == null || !self.on()) return c;
		String text = c.getString();
		var out = Component.empty();
		if (self.stamps.v) out.append(Component.literal(LocalTime.now().format(TIME)).withStyle(ChatFormatting.GRAY));
		var mc = Minecraft.getInstance();
		String writer = sender(text);
		var info = self.heads.v && writer != null && mc.getConnection() != null && !FabricLoader.getInstance().isModLoaded("chat_heads") ? mc.getConnection().getPlayerInfo(writer) : null;
		if (info != null) out.append(Component.object(new net.minecraft.network.chat.contents.objects.PlayerSprite(net.minecraft.world.item.component.ResolvableProfile.createResolved(info.getProfile()), true))).append(" ");
		boolean uses = atomic(text);
		if (uses) out.append(Component.literal("⚛ ").withStyle(s -> s.withColor(dev.fgf.ui.Theme.accent & 0xFFFFFF)));
		Component said = self.replies.v ? reply(c) : c;
		out.append(said);
		if (self.stack.v && text.equals(lastText) && !text.isBlank()) {
			repeats++;
			removeLast.run();
			out.append(Component.literal(" (x" + repeats + ")").withStyle(ChatFormatting.GRAY));
		} else repeats = 1;
		lastText = text;
		return uses || self.stamps.v || repeats > 1 || info != null || said != c ? out : c;
	}

	@Override
	public void tick() {
		keepDraft();
	}

	/** The game can keep the text itself, it is only switched off there. */
	private void keepDraft() {
		var option = net.minecraft.client.Minecraft.getInstance().options.saveChatDrafts();
		if (option.get() != draft.v) option.set(draft.v);
	}

	@Override
	public float inspect(Ui u, float x, float y, float w) {
		var o = Minecraft.getInstance().options;
		float y0 = y;
		// a small chat that shows the chosen look, a message arrives every two seconds
		u.gradV(x, y + 4, w, 78, Theme.R, 0xFF6D8FB8, 0xFF5B7A4A);
		String[] lines = {"Anna: gg", "Ben: " + T.t("One more round?"), "Anna: " + T.t("Yes, start it")};
		float beat = u.time % 2, f = arrive.v == 3 || !Anim.enabled ? 0 : 1 - Anim.outCubic(Anim.clamp01(beat * 1000 / speed.f()));
		u.scissor(x, y + 4, w, 78);
		for (int i = 0; i < 4; i++) {
			float ly = y + 62 - i * 14 + 14 * f, before = u.alpha;
			boolean fresh = i == 0;
			if (style.v != 2) u.rect(x + 8, ly, w * 0.72f, 14, 0, Theme.alpha(style.v == 0 ? 0xFF000000 : Theme.WINDOW | 0xFF000000, style.v == 0 ? 0.5f : solid.f() / 100));
			u.alpha = before * (fresh ? 1 - f : 1);
			u.text(SdfFont.TEXT, lines[Math.floorMod((int) (u.time / 2) - i, 3)], x + 13 + (fresh && arrive.v == 0 ? -46 * f : 0), ly + 2.5f, 8, 0xFFFFFFFF);
			u.alpha = before;
		}
		u.endScissor();
		y += 92;
		Setting.Num[] nums = {width, size, tall, open, gap};
		List<OptionInstance<Double>> real = List.of(o.chatWidth(), o.chatScale(), o.chatHeightUnfocused(), o.chatHeightFocused(), o.chatLineSpacing());
		for (int i = 0; i < nums.length; i++) {
			nums[i].set(real.get(i).get() * 100);
			u.text(SdfFont.TEXT, T.t(nums[i].name), x, y, 9, Theme.TEXT);
			u.right(SdfFont.TEXT, nums[i].text(), x + w, y, 9, Theme.MUTED);
			if (u.slider(Ui.id("chat-size", i), nums[i], x, y + 16, w)) {
				real.get(i).set(nums[i].v / 100);
				Minecraft.getInstance().gui.getChat().rescaleChat();
			}
			y += 32;
		}
		if (u.button("chat-save", T.t("Keep these sizes"), x, y, w, 20, false)) o.save();
		return y + 28 - y0;
	}
}
