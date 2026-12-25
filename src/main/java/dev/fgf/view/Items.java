package dev.fgf.view;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.fgf.FgfClient;
import dev.fgf.audio.Beat;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.look.Model3d;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Size and place of every item in your hand and on the ground: one entry for all, one per group, one per single item. The most exact one wins. */
public final class Items extends Module {
	public static final RenderStateDataKey<ItemStack> STACK = RenderStateDataKey.create(() -> FgfClient.ID + ":stack");
	public static Items module;
	public final Setting.Choice ground = choice("ground", "Dropped items", 0, "Vanilla", "Lie flat", "Float without bobbing", "Bounce on the beat");
	public final Setting.Num spin = num("spin", "Turning speed on the ground", 1, 0, 4, 0.1, "x");
	public final Setting.Choice blade = choice("blade", "Sword model", 0, "Vanilla", "Frost dagger", "Candy cane", "By season");
	private static final String[] GROUPS = {"#all", "#sword", "#shield", "#totem", "#tool", "#bow", "#food", "#block"};
	private static final String[] GROUP_NAMES = {"All items", "Swords", "Shields", "Totems", "Tools", "Bows and crossbows", "Food", "Blocks"};
	private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
	private static final Map<Item, Entry> CACHE = new IdentityHashMap<>();
	private static final Entry PLAIN = new Entry();

	/** Settings of one entry, the same widgets as everywhere else. */
	static final class Entry {
		final Setting.Num size = new Setting.Num("size", "Size in your hand", 1, 0.1, 3, 0.05, "x"), x = new Setting.Num("x", "Sideways", 0, -1, 1, 0.02, ""), y = new Setting.Num("y", "Height", 0, -1, 1, 0.02, ""),
				z = new Setting.Num("z", "Depth", 0, -1, 1, 0.02, ""), rx = new Setting.Num("rx", "Tilt", 0, -180, 180, 5, "°"), ry = new Setting.Num("ry", "Turn", 0, -180, 180, 5, "°"), rz = new Setting.Num("rz", "Roll", 0, -180, 180, 5, "°"),
				third = new Setting.Num("third", "Size on players", 1, 0.1, 3, 0.05, "x"), drop = new Setting.Num("drop", "Size on the ground", 1, 0.2, 4, 0.1, "x");
		final Setting.Num[] all = {size, x, y, z, rx, ry, rz, third, drop};

		boolean plain() {
			for (Setting.Num n : all) if (n.v != n.def) return false;
			return true;
		}
	}

	public Items() {
		super("items", "Item sizes", Category.HUD, Cost.NONE, Risk.SAFE, true, "Size and place of items in your hand, on players and on the ground. Every single item can have its own values on the page Items.");
		module = this;
	}

	// ---- store ----

	private static JsonObject store() {
		if (!Config.global.has("items") || !Config.global.get("items").isJsonObject()) Config.global.add("items", new JsonObject());
		return Config.global.getAsJsonObject("items");
	}

	private static Entry entry(String key) {
		return ENTRIES.computeIfAbsent(key, k -> {
			Entry e = new Entry();
			if (store().has(k) && store().get(k).isJsonObject()) {
				JsonObject o = store().getAsJsonObject(k);
				for (Setting.Num n : e.all) if (o.has(n.id) && o.get(n.id).isJsonPrimitive()) n.load(o.get(n.id));
			}
			return e;
		});
	}

	public static void reload() {
		ENTRIES.clear();
		CACHE.clear();
	}

	private static void changed(String key) {
		CACHE.clear();
		Entry e = entry(key);
		if (e.plain()) {
			store().remove(key);
			return;
		}
		JsonObject o = new JsonObject();
		for (Setting.Num n : e.all) if (n.v != n.def) o.add(n.id, n.save());
		store().add(key, o);
	}

	private static String group(ItemStack s) {
		Item i = s.getItem();
		if (s.is(ItemTags.SWORDS)) return "#sword";
		if (i == net.minecraft.world.item.Items.SHIELD) return "#shield";
		if (i == net.minecraft.world.item.Items.TOTEM_OF_UNDYING) return "#totem";
		if (s.is(ItemTags.AXES) || s.is(ItemTags.PICKAXES) || s.is(ItemTags.SHOVELS) || s.is(ItemTags.HOES)) return "#tool";
		if (i instanceof BowItem || i instanceof CrossbowItem) return "#bow";
		if (s.has(DataComponents.FOOD)) return "#food";
		return i instanceof BlockItem ? "#block" : "#all";
	}

	private static Entry of(ItemStack s) {
		if (module == null || !module.on() || s == null || s.isEmpty()) return PLAIN;
		Entry e = CACHE.get(s.getItem());
		if (e != null) return e;
		String own = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
		e = store().has(own) ? entry(own) : store().has(group(s)) ? entry(group(s)) : entry("#all");
		CACHE.put(s.getItem(), e);
		return e;
	}

	// ---- used by the mixins ----

	/** First person. */
	public static void hand(PoseStack p, ItemStack s, boolean left) {
		Entry e = of(s);
		if (e == PLAIN) return;
		int side = left ? -1 : 1;
		p.translate(side * e.x.f(), e.y.f(), e.z.f());
		if (e.rx.v != 0) p.mulPose(Axis.XP.rotationDegrees(e.rx.f()));
		if (e.ry.v != 0) p.mulPose(Axis.YP.rotationDegrees(side * e.ry.f()));
		if (e.rz.v != 0) p.mulPose(Axis.ZP.rotationDegrees(side * e.rz.f()));
		p.scale(e.size.f(), e.size.f(), e.size.f());
	}

	public static void third(PoseStack p, ItemStack s) {
		float k = of(s).third.f();
		if (k != 1) p.scale(k, k, k);
	}

	public static float drop(ItemStack s) {
		return of(s).drop.f();
	}

	/** Own sword models. Returns true if vanilla must not draw its own. */
	public static boolean blade(PoseStack p, SubmitNodeCollector out, ItemStack s, ItemDisplayContext c, int light) {
		if (module == null || !module.on() || module.blade.v == 0 || !s.is(ItemTags.SWORDS)) return false;
		boolean first = c.firstPerson(), left = c.leftHand();
		if (!first && c != ItemDisplayContext.THIRD_PERSON_LEFT_HAND && c != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) return false;
		int side = left ? -1 : 1;
		p.pushPose();
		if (first) {
			p.translate(side * 0.07f, 0.12f, 0.07f);
			p.mulPose(Axis.YP.rotationDegrees(side * -8));
			p.mulPose(Axis.XP.rotationDegrees(-18));
			p.mulPose(Axis.ZP.rotationDegrees(side * 8));
			p.scale(0.72f, 0.72f, 0.72f);
		} else {
			p.translate(0, 0.02f, 0.03f);
			p.mulPose(Axis.XP.rotationDegrees(35));
			p.mulPose(Axis.YP.rotationDegrees(90));
			p.scale(0.95f, 0.95f, 0.95f);
		}
		boolean candy = module.blade.v == 2 || module.blade.v == 3 && dev.fgf.ui.Season.date();
		Model3d.get(candy ? "blade_candy" : "blade_frost").submit(p, out, light, 0, null);
		p.popPose();
		return true;
	}

	public static float bounce() {
		return Beat.steady() ? (float) (4 * Beat.phase() * (1 - Beat.phase())) : 0;
	}

	// ---- page ----

	public static final class Editor implements Page {
		private final StringBuilder search = new StringBuilder();
		private String open = "#all";
		private List<Item> found = List.of();
		private String last;

		@Override
		public String title() {
			return "Items";
		}

		@Override
		public String words() {
			return "sword totem shield hand item size schwert schild gegenstand hand";
		}

		private void find() {
			String q = search.toString().toLowerCase(Locale.ROOT).strip();
			if (q.equals(last)) return;
			last = q;
			found = new ArrayList<>();
			for (Item i : BuiltInRegistries.ITEM) {
				String id = BuiltInRegistries.ITEM.getKey(i).toString();
				if (i == net.minecraft.world.item.Items.AIR) continue;
				if (q.isEmpty() ? store().has(id) : id.contains(q.replace(' ', '_')) || i.getDefaultInstance().getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) found.add(i);
				if (found.size() >= 60) break;
			}
		}

		private static Item item(String key) {
			return BuiltInRegistries.ITEM.getValue(Identifier.parse(key));
		}

		@Override
		public void opened() {
			last = null;
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			var mc = Minecraft.getInstance();
			float lw = Math.min(210, w * 0.42f), rx = x + lw + 18, rw = w - lw - 24;
			u.field(Ui.id("item-search", 0), search, T.t("Search an item"), x, y, lw, 24, false);
			find();
			ItemStack held = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
			float top = y + 32;
			if (!held.isEmpty()) {
				if (u.button("item-held", T.t("Held item") + ": " + held.getHoverName().getString(), x, top, lw, 24, false)) {
					open = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
				}
				top += 32;
			}
			boolean groups = search.isEmpty();
			int rows = (groups ? GROUPS.length : 0) + found.size();
			float off = u.scroll(Ui.id("item-list", 0), x, top, lw, y + h - top, rows * 25);
			u.scissor(x, top, lw, y + h - top);
			for (int i = 0; i < rows; i++) {
				boolean g = groups && i < GROUPS.length;
				String key = g ? GROUPS[i] : BuiltInRegistries.ITEM.getKey(found.get(i - (groups ? GROUPS.length : 0))).toString(), name = g ? T.t(GROUP_NAMES[i]) : item(key).getDefaultInstance().getHoverName().getString();
				float ry = top + i * 25 - off;
				if (ry < top - 25 || ry > y + h) continue;
				boolean sel = key.equals(open);
				if (sel || u.over(x, ry, lw - 5, 23)) u.rect(x, ry, lw - 5, 23, Theme.R, sel ? Theme.wash(0x34) : Theme.wash(0x18));
				u.text(g ? SdfFont.BOLD : SdfFont.TEXT, u.fit(SdfFont.TEXT, name, 9.5f, lw - 40), x + 9, ry + 6, 9.5f, sel ? Theme.TEXT : Theme.MUTED);
				if (store().has(key)) u.circle(x + lw - 16, ry + 11.5f, 2.6f, Theme.accent);
				if (u.hot(Ui.id("item-row" + key, 0), x, ry, lw - 5, 23)) open = key;
			}
			u.endScissor();
			Entry e = entry(open);
			String title = open.startsWith("#") ? T.t(GROUP_NAMES[java.util.Arrays.asList(GROUPS).indexOf(open)]) : item(open).getDefaultInstance().getHoverName().getString();
			u.text(SdfFont.BOLD, title, rx, y + 3, 13, Theme.TEXT);
			if (!e.plain() && u.button("item-reset", T.t("Reset"), rx + rw - 70, y, 70, 22, false)) {
				for (Setting.Num n : e.all) n.reset();
				changed(open);
			}
			float cy = y + 34;
			for (int i = 0; i < e.all.length; i++) {
				double before = e.all[i].v;
				cy += u.setting(e.all[i], Ui.id("item-set" + open, i), rx, cy, rw);
				if (e.all[i].v != before) changed(open);
			}
		}
	}
}
