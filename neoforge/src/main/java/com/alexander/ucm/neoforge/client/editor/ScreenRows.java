package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.neoforge.client.PostEffects;
import com.alexander.ucm.neoforge.client.ScreenEffects;
import com.alexander.ucm.script.IdKind;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

class ScreenRows {
	private static final List<String> LOOKS = Stream.of(EffectFile.Screen.Look.values()).map(look -> look.name().toLowerCase(Locale.ROOT)).toList();

	static void add(EffectForm form, UIElement column, int i, JsonObject layer) {
		String look = layer.get("look") instanceof JsonPrimitive p ? p.getAsString() : "";
		EffectFile.Screen.Look kind = LOOKS.contains(look) ? EffectFile.Screen.Look.values()[LOOKS.indexOf(look)] : EffectFile.Screen.Look.TINT;
		boolean bars = kind == EffectFile.Screen.Look.BARS, post = kind.post(), shader = kind == EffectFile.Screen.Look.SHADER;
		String color = bars || kind == EffectFile.Screen.Look.VIGNETTE ? "#000000" : "#ffffff";
		column.addChild(Header.row("effects", "time", form.number(i, layer, "time", "0")));
		row(column, "look", look(form, i, layer.get("look")));
		// a hand written one the look can't take stays visible so it can be cleared
		if (!post || layer.has("color")) row(column, "color", form.color(i, "color", layer.get("color"), Component.literal(color)));
		row(column, "strength", form.formula("effects.screen", i, layer, "strength", "1"));
		row(column, "fade_in", form.number(i, layer, "fade_in", "0"));
		row(column, "length", form.number(i, layer, "length", "0"));
		row(column, "fade_out", form.number(i, layer, "fade_out", "0.3"));
		if (!bars && !post || layer.has("blend")) row(column, "blend", form.option(i, "blend", layer.get("blend"),
			kind == EffectFile.Screen.Look.FLASH ? EffectForm.BLENDS : EffectForm.BLENDS.reversed(), "ucm.editor.effects.blend."));
		if (kind == EffectFile.Screen.Look.TEXTURE || layer.has("texture")) row(column, "texture", texture(form, i, layer.get("texture")));
		if (kind.maxSize() > 0 || layer.has("size")) {
			// every post look means something else by it
			String folder = bars || kind.maxSize() == 0 ? "effects.screen" : "effects." + look;
			column.addChild(Header.row(folder, "size", form.number(i, layer, "size", String.valueOf(kind.defaultSize()))));
		}
		if (kind == EffectFile.Screen.Look.RADIAL_BLUR || layer.has("center")) {
			form.boxes(column, "layers[" + i + "].center", Header.name("effects.screen", "center"), layer.get("center"),
				EffectForm.XYZ.subList(0, 2), "0.5", written -> form.set(i, "center", written));
		}
		if (kind == EffectFile.Screen.Look.DISTORT || layer.has("speed")) row(column, "speed", form.number(i, layer, "speed", "1"));
		if (shader || layer.has("shader")) row(column, "shader", shader(form, i, layer.get("shader")));
		if (shader || layer.has("inputs")) row(column, "inputs", inputs(form, i, layer.get("inputs")));
		column.addChild(Header.row("effects", "who", form.option(i, "who", layer.get("who"), EffectForm.WHO, "ucm.editor.effects.who.")));
	}

	// same keys as other layers but they mean something else here
	private static void row(UIElement column, String key, UIElement input) {
		column.addChild(Header.row("effects.screen", key, input));
	}

	private static UIElement look(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].look";
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (value != null && !LOOKS.contains(current)) return form.raw(path, value);
		Selector<String> selector = new Header(form.view).picker(LOOKS, current, "ucm.editor.effects.look.", picked -> pickLook(form, i, picked));
		form.view.fields.put(path, selector);
		return selector;
	}

	// keys the new look doesn't take are load errors, one write so undo takes back all of it
	private static void pickLook(EffectForm form, int i, String look) {
		JsonArray layers = form.layers();
		JsonObject layer = layers.get(i).getAsJsonObject();
		EffectFile.Screen.Look kind = EffectFile.Screen.Look.values()[LOOKS.indexOf(look)];
		layer.addProperty("look", look);
		// each look has its own range
		layer.remove("size");
		if (kind != EffectFile.Screen.Look.TEXTURE) layer.remove("texture");
		if (kind != EffectFile.Screen.Look.RADIAL_BLUR) layer.remove("center");
		if (kind != EffectFile.Screen.Look.DISTORT) layer.remove("speed");
		if (kind != EffectFile.Screen.Look.SHADER) {
			layer.remove("shader");
			layer.remove("inputs");
		} else if (!layer.has("shader")) {
			PostEffects.shaders().stream().findFirst().ifPresent(id -> layer.addProperty("shader", id.toString()));
		}
		if (kind.post()) layer.remove("color");
		String blend = kind == EffectFile.Screen.Look.FLASH ? "add" : "normal";
		if (kind.post() || kind == EffectFile.Screen.Look.BARS
			|| layer.get("blend") instanceof JsonPrimitive p && p.getAsString().equals(blend)) layer.remove("blend");
		form.write(layers);
	}

	private static UIElement texture(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].texture";
		if (value != null && !(value instanceof JsonPrimitive)) return form.raw(path, value);
		Map<String, Component> known = new LinkedHashMap<>();
		ScreenEffects.textures().forEach(id -> known.put(id.toString(), Component.literal(id.toString())));
		return form.picker(path, IdKind.PARTICLE_SPRITE, known, value, picked -> form.set(i, "texture", picked));
	}

	private static UIElement shader(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].shader";
		if (value != null && !(value instanceof JsonPrimitive)) return form.raw(path, value);
		List<ResourceLocation> found = PostEffects.shaders();
		Map<String, Component> known = new LinkedHashMap<>();
		// the field loses its placeholder when the theme applies, so an empty one picks it
		if (value == null) known.put("", Component.translatable("ucm.editor.id.pick"));
		found.forEach(id -> known.put(id.toString(), Component.literal(id.toString())));
		IdSearch search = form.picker(path, IdKind.PARTICLE_SPRITE, known, value, picked -> form.set(i, "shader", picked));
		if (value == null) search.setSelected("", false);
		if (!found.isEmpty()) return search;
		return new UIElement().layout(l -> l.gapAll(2))
			.addChildren(search, TagForm.note(Component.translatable("ucm.editor.effects.screen.no_shaders")));
	}

	private static UIElement inputs(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].inputs";
		if (value != null && !(value instanceof JsonObject object && object.asMap().values().stream().allMatch(JsonElement::isJsonPrimitive))) {
			return form.raw(path, value);
		}
		UIElement column = new UIElement().layout(l -> l.gapAll(3));
		JsonObject inputs = value == null ? new JsonObject() : value.getAsJsonObject();
		int at = 0;
		for (String name : inputs.keySet()) column.addChild(input(form, i, at++, name, inputs.get(name)));
		if (form.view.editable() && inputs.size() < EffectFile.Screen.MAX_INPUTS) {
			column.addChild(form.view.button(Themes.ADD, "ucm.editor.effects.screen.add_input", () -> addInput(form, i)).setId(path + ".add"));
		}
		form.view.fields.put(path, column);
		return column;
	}

	private static UIElement input(EffectForm form, int i, int at, String name, JsonElement formula) {
		String path = "layers[" + i + "].inputs." + name;
		TextField field = new TextField();
		field.layout(l -> l.width(64).flexShrink(1).minWidth(24));
		form.view.commitOn(field, name, typed -> typed.trim().matches("\\w+"), typed -> rename(form, i, at, field, typed.trim()));
		form.view.fields.put(path + ".name", field);

		TextField box = form.box(path, formula, "0", typed -> {
			JsonObject inputs = inputs(form, i);
			inputs.add(nameAt(inputs, at), BlockView.number(typed.isEmpty() ? "0" : typed));
			form.set(i, "inputs", inputs);
		});
		box.layout(l -> l.width(40).flexGrow(1).flexShrink(1).minWidth(24));

		UIElement row = new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
		row.addChildren(field, BlockView.plain(Component.translatable("ucm.editor.effects.screen.formula")), box,
			form.blocks(box, path, Component.literal(name), "0"));
		if (form.view.editable()) {
			row.addChild(form.view.button(Themes.REMOVE, "ucm.editor.effects.screen.remove_input", () -> removeInput(form, i, at)).setId(path + ".remove"));
		}
		return row;
	}

	private static JsonObject inputs(EffectForm form, int i) {
		return form.layers().get(i).getAsJsonObject().get("inputs") instanceof JsonObject object ? object : new JsonObject();
	}

	private static String nameAt(JsonObject inputs, int at) {
		return List.copyOf(inputs.keySet()).get(at);
	}

	private static void rename(EffectForm form, int i, int at, TextField field, String next) {
		JsonObject before = inputs(form, i), after = new JsonObject();
		String old = nameAt(before, at);
		if (next.equals(old)) return;
		if (!next.matches("\\w+") || before.has(next)) {
			form.view.say(Component.translatable("ucm.editor.effects.screen." + (before.has(next) ? "input_taken" : "input_name"), next));
			field.setText(old, true);
			return;
		}
		before.entrySet().forEach(entry -> after.add(entry.getKey().equals(old) ? next : entry.getKey(), entry.getValue()));
		form.set(i, "inputs", after);
		// no rebuild, it would eat the click that blurred the field
		String path = "layers[" + i + "].inputs.";
		form.view.renamed(path + old, path + next);
		form.view.renamed(path + old + ".name", path + next + ".name");
	}

	private static void addInput(EffectForm form, int i) {
		JsonObject inputs = inputs(form, i);
		String name = "Value";
		for (int n = 2; inputs.has(name); n++) name = "Value_" + n;
		inputs.addProperty(name, 1);
		form.set(i, "inputs", inputs);
		form.view.edited(true);
		String path = "layers[" + i + "].inputs." + name + ".name";
		BlockView.later(() -> {
			TextField added = (TextField) form.view.fields.get(path);
			added.focus();
			added.setSelection(0, added.getRawText().length());
		});
	}

	private static void removeInput(EffectForm form, int i, int at) {
		JsonObject inputs = inputs(form, i);
		inputs.remove(nameAt(inputs, at));
		form.set(i, "inputs", inputs.isEmpty() ? null : inputs);
		form.view.edited(true);
	}
}
