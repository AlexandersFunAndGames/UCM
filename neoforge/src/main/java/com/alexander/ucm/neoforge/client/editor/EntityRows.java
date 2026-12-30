package com.alexander.ucm.neoforge.client.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class EntityRows {
	private static final List<String> LOOKS = List.of("tint", "outline", "aura", "afterimage", "item_glow", "size");
	private static final List<String> SCROLL = List.of("ucm.editor.effects.entity.across", "ucm.editor.effects.entity.down");

	static void add(EffectForm form, UIElement column, int i, JsonObject layer) {
		String look = layer.get("look") instanceof JsonPrimitive p ? p.getAsString() : "";
		boolean aura = look.equals("aura"), afterimage = look.equals("afterimage"), glow = look.equals("item_glow"), grows = look.equals("size");
		row(column, "effects", "time", form.number(i, layer, "time", "0"));
		row(column, "look", look(form, i, layer.get("look")));
		// a hand written one the look can't take stays visible so it can be cleared
		if (!grows || layer.has("color")) row(column, "color", form.color(i, "color", layer.get("color"), Component.literal("#ffffff")));
		// same key on size but it is a scale there
		String strength = grows ? "effects.entity_size" : "effects.entity";
		row(column, strength, "strength", form.formula(strength, i, layer, "strength", "1"));
		row(column, "fade_in", form.number(i, layer, "fade_in", "0"));
		row(column, "length", form.number(i, layer, "length", "0"));
		row(column, "fade_out", form.number(i, layer, "fade_out", "0.3"));
		form.gated(column, i, layer, "pulse", "pulse_depth", form.number(i, layer, "pulse_depth", "0.5"));

		if (glow || layer.has("hand")) row(column, "hand", form.option(i, "hand", layer.get("hand"), EffectForm.HANDS, "ucm.editor.hand."));
		if (aura || layer.has("size")) row(column, "size", form.number(i, layer, "size", "1"));
		if (aura || glow || layer.has("texture")) {
			Component plain = Component.translatable(aura ? "ucm.editor.effects.entity.wisps" : "ucm.editor.effects.plain_color");
			Map<String, Component> found = new LinkedHashMap<>();
			textures().forEach(id -> found.put(id.toString(), Component.literal(id.toString())));
			row(column, "texture", form.texture(i, layer.get("texture"), plain, found));
		}
		// an item glow only moves once it has a picture
		if (aura || glow && layer.has("texture") || layer.has("scroll")) {
			String path = "layers[" + i + "].scroll";
			Label name = Header.name("effects.entity", "scroll");
			form.boxes(column, path, name, layer.get("scroll"), SCROLL, "0.2", written -> {
				JsonArray layers = form.layers();
				JsonObject changed = layers.get(i).getAsJsonObject();
				if (written == null) changed.remove("scroll");
				else changed.add("scroll", written);
				form.view.file.setHeader("layers", layers);
			});
		}
		if (aura || afterimage || layer.has("blend")) row(column, "blend", form.option(i, "blend", layer.get("blend"),
			aura ? EffectForm.BLENDS : EffectForm.BLENDS.reversed(), "ucm.editor.effects.blend."));
		if (afterimage || layer.has("every")) row(column, "every", form.number(i, layer, "every", "0.08"));
		if (afterimage || layer.has("linger")) row(column, "linger", form.number(i, layer, "linger", "0.3"));
		row(column, "who", form.option(i, "who", layer.get("who"), EffectForm.WHO, "ucm.editor.effects.who."));
	}

	// ids as effect files write them, not cached since world packs can bring new ones
	private static List<ResourceLocation> textures() {
		String prefix = "textures/auras";
		return Minecraft.getInstance().getResourceManager().listResources(prefix, file -> file.getPath().endsWith(".png")).keySet().stream()
			.map(file -> file.withPath(path -> path.substring(prefix.length() + 1, path.length() - ".png".length())))
			.sorted().toList();
	}

	private static void row(UIElement column, String key, UIElement input) {
		row(column, "effects.entity", key, input);
	}

	private static void row(UIElement column, String folder, String key, UIElement input) {
		column.addChild(Header.row(folder, key, input));
	}

	private static UIElement look(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].look";
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (value != null && !LOOKS.contains(current)) return form.raw(path, value);
		Selector<String> selector = new Header(form.view).picker(LOOKS, current, "ucm.editor.effects.entity.look.", picked -> pickLook(form, i, picked));
		form.view.fields.put(path, selector);
		return selector;
	}

	// keys the new look doesn't take are load errors, one write so undo takes back all of it
	private static void pickLook(EffectForm form, int i, String look) {
		JsonArray layers = form.layers();
		JsonObject layer = layers.get(i).getAsJsonObject();
		boolean grew = layer.get("look") instanceof JsonPrimitive p && p.getAsString().equals("size");
		boolean aura = look.equals("aura"), afterimage = look.equals("afterimage"), glow = look.equals("item_glow"), grows = look.equals("size");
		layer.addProperty("look", look);
		// strength is a scale on size, neither number makes sense on the other side
		if (grows != grew) layer.remove("strength");
		if (grows && !layer.has("strength")) layer.addProperty("strength", 1.3);
		if (grows) layer.remove("color");
		if (!aura) layer.remove("size");
		if (!aura && !glow) {
			layer.remove("texture");
			layer.remove("scroll");
		}
		if (!afterimage) {
			layer.remove("every");
			layer.remove("linger");
		}
		if (!glow) layer.remove("hand");
		String blend = aura ? "add" : "normal";
		if (!aura && !afterimage || layer.get("blend") instanceof JsonPrimitive p && p.getAsString().equals(blend)) layer.remove("blend");
		form.write(layers);
	}
}
