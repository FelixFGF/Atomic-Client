package dev.fgf.hud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.T;
import dev.fgf.ui.OverlayScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Locked items are not thrown by accident. Only this client holds the drop action back, the server hears nothing. */
public final class ItemLock extends Module implements OverlayScreen.Custom {
	private static final String KEY = "locked_items";
	private static final int SHOWN = 30;
	private static ItemLock module;
	private final StringBuilder search = new StringBuilder();
	private List<Item> found = List.of();
	private String last = "";
	private List<ClientLanguage> languages;

	public ItemLock() {
		super("item_lock", "Item lock", Category.HUD, Cost.NONE, Risk.SAFE, true,
				"Locked items are not thrown with the drop key while you walk around. To drop one, open the inventory, put the mouse over it and press the drop key.");
		module = this;
	}

	// ---- the rule ----

	/** Thrown from the hand or by dragging out of a window. Dropping from the inventory with the key never asks. */
	static boolean stops(Set<String> locked, String id, boolean on) {
		return on && locked.contains(id);
	}

	/** Words match the id or one of the names. */
	static boolean matches(String query, String... names) {
		String q = query.toLowerCase(Locale.ROOT).strip();
		for (String n : names) if (n.toLowerCase(Locale.ROOT).contains(q) || n.contains(q.replace(' ', '_'))) return true;
		return false;
	}

	/** Called by the mixins. True: do not send, and a short note says why. */
	public static boolean stop(ItemStack s) {
		if (module == null || s.isEmpty() || !stops(locked(), id(s.getItem()), module.on())) return false;
		var player = Minecraft.getInstance().player;
		if (player != null) player.displayClientMessage(Component.literal(T.t("Locked, not thrown") + ": " + s.getHoverName().getString()), true);
		return true;
	}

	// ---- the list ----

	private static String id(Item i) {
		return BuiltInRegistries.ITEM.getKey(i).toString();
	}

	public static Set<String> locked() {
		Set<String> out = new LinkedHashSet<>();
		if (Config.global.get(KEY) instanceof JsonArray a) for (JsonElement e : a) if (e.isJsonPrimitive()) out.add(e.getAsString());
		return out;
	}

	public static void lock(Item item, boolean yes) {
		Set<String> set = locked();
		if (yes) set.add(id(item));
		else set.remove(id(item));
		JsonArray a = new JsonArray();
		for (String s : set) a.add(new JsonPrimitive(s));
		Config.global.add(KEY, a);
	}

	private void find() {
		String q = search.toString().strip();
		if (q.equals(last)) return;
		last = q;
		found = new ArrayList<>();
		if (q.isEmpty()) return;
		if (languages == null) {
			var resources = Minecraft.getInstance().getResourceManager();
			languages = List.of(ClientLanguage.loadFrom(resources, List.of("en_us"), false), ClientLanguage.loadFrom(resources, List.of("de_de"), false));
		}
		for (Item i : BuiltInRegistries.ITEM) {
			if (i == Items.AIR) continue;
			String key = i.getDescriptionId();
			if (matches(q, id(i), new ItemStack(i).getHoverName().getString(), languages.get(0).getOrDefault(key), languages.get(1).getOrDefault(key))) found.add(i);
			if (found.size() >= SHOWN) break;
		}
	}

	@Override
	public float inspect(Ui u, float x, float y, float w) {
		float top = y;
		var player = Minecraft.getInstance().player;
		ItemStack held = player == null ? ItemStack.EMPTY : player.getMainHandItem();
		if (!held.isEmpty()) {
			if (u.button("lock-held", u.fit(SdfFont.TEXT, T.t("Lock the item in my hand") + ": " + held.getHoverName().getString(), 9, w - 20), x, y, w, 20, false)) lock(held.getItem(), true);
			y += 26;
		}
		u.field(Ui.id("lock-search", 0), search, T.t("Search an item"), x, y, w, 22, false);
		y += 28;
		find();
		List<Item> rows = found;
		if (last.isEmpty()) {
			rows = new ArrayList<>();
			for (String s : locked()) {
				var id = net.minecraft.resources.Identifier.tryParse(s);
				if (id != null && BuiltInRegistries.ITEM.containsKey(id)) rows.add(BuiltInRegistries.ITEM.getValue(id));
			}
			u.text(SdfFont.BOLD, rows.isEmpty() ? T.t("Nothing is locked yet") : T.t("Locked items"), x, y, 9, Theme.MUTED);
			y += 15;
		}
		Set<String> locked = locked();
		float ry = y;
		for (Item i : rows) {
			u.rect(x, ry, w, 21, Theme.R, Theme.wash(locked.contains(id(i)) ? 0x34 : 0x12));
			ry += 23;
		}
		u.flush();
		var pose = u.g.pose();
		ry = y;
		for (Item i : rows) {
			pose.pushMatrix();
			pose.translate(x + 3, ry + 2.5f);
			u.g.renderItem(new ItemStack(i), 0, 0);
			pose.popMatrix();
			ry += 23;
		}
		u.g.nextStratum();
		ry = y;
		for (Item i : rows) {
			boolean is = locked.contains(id(i));
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, new ItemStack(i).getHoverName().getString(), 9, w - 60), x + 24, ry + 6, 9, Theme.TEXT);
			if (u.toggle(Ui.id("lock-item" + id(i), 0), is, x + w - 29, ry + 4)) lock(i, !is);
			ry += 23;
		}
		return ry - top + 4;
	}

	public static void register() {
		Modules.add(new ItemLock());
	}
}
