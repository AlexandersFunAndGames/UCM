package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.client.ClientParticles;
import com.alexander.ucm.neoforge.client.ScreenEffects;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

class EffectForm {
	private static final int MOST_LAYERS = 16;
	private static final String SOUND = "minecraft:ui.button.click", PARTICLE = "minecraft:flame";
	private static final List<String> TYPES = List.of("sound", "particle", "trail", "hitstop", "flash", "camera", "screen", "entity", "photon");
	private static final List<String> FILTERS = List.of("material", "except_material", "weapon", "except_weapon");
	static final List<String> WHO = List.of("self", "source", "both");
	private static final List<String> ANCHORS = List.of("entity", "hand", "blade_base", "blade_tip", "contact", "bone");
	private static final List<String> HELD = List.of("hand", "blade_base", "blade_tip");
	static final List<String> HANDS = List.of("main", "off");
	static final List<String> BLENDS = List.of("add", "normal");
	private static final List<String> EDGES = List.of("trailing", "middle");
	static final List<String> XYZ = List.of("ucm.editor.particles.part.x", "ucm.editor.particles.part.y", "ucm.editor.particles.part.z");
	private static final List<String> LOOKS = List.of("tint", "flash", "vignette", "texture", "bars");

	final BlockView view;
	private final UIElement form = new UIElement().layout(l -> l.gapAll(3).paddingVertical(2));

	EffectForm(BlockView view) {
		this.view = view;
	}

	UIElement form() {
		heading("values");
		form.addChild(TagForm.note(Component.translatable("ucm.editor.effects.reads")));
		form.addChild(new ParticleForm(view).declared(view.file.header().get("values")));

		heading("layers");
		JsonElement value = view.file.header().get("layers");
		if (value != null && !(value instanceof JsonArray list && list.asList().stream().allMatch(JsonElement::isJsonObject))) {
			form.addChild(view.raw("layers", value));
			return form;
		}
		JsonArray layers = value == null ? new JsonArray() : value.getAsJsonArray();
		UIElement column = new UIElement().layout(l -> l.gapAll(8));
		for (int i = 0; i < layers.size(); i++) column.addChild(layer(i, layers.size(), layers.get(i).getAsJsonObject()));
		view.fields.put("layers", column);
		form.addChild(column);

		if (view.editable() && layers.size() < MOST_LAYERS) {
			UIElement add = line();
			add.addChildren(adder("sound", SOUND), adder("particle", PARTICLE), adder("trail", null), adder("hitstop", null),
				adder("flash", null), adder("camera", null), adder("screen", null),
				adder("entity", null), adder("photon", null));
			form.addChild(add);
		}
		return form;
	}

	private Button adder(String type, @Nullable String picked) {
		Button button = new Button().setText("ucm.editor.effects.add_" + type).addPreIcon(Themes.ADD);
		button.setOnClick(e -> {
			view.flush();
			BlockView.later(() -> add(type, picked));
		});
		button.setId("add_" + type);
		return button;
	}

	private void heading(String key) {
		Label label = BlockView.plain(Component.translatable("ucm.editor.effects." + key));
		label.layout(l -> l.marginTop(6));
		form.addChild(label);
	}

	static UIElement line() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(4));
	}

	private UIElement layer(int i, int count, JsonObject layer) {
		String path = "layers[" + i + "]";
		String type = layer.get("type") instanceof JsonPrimitive p ? p.getAsString() : "";
		boolean known = TYPES.contains(type);
		UIElement column = new UIElement().layout(l -> l.gapAll(3));
		UIElement title = line();
		title.addChild(BlockView.plain(Component.translatable("ucm.editor.effects.layer", i + 1,
			known ? Component.translatable("ucm.editor.effects." + type) : Component.literal(type))));
		if (view.editable()) {
			if (i > 0) title.addChild(view.button(Themes.UP, "ucm.editor.effects.up", () -> move(i, i - 1)).setId(path + ".up"));
			if (i < count - 1) title.addChild(view.button(Themes.DOWN, "ucm.editor.effects.down", () -> move(i, i + 1)).setId(path + ".down"));
			if (count > 1) title.addChild(view.button(Themes.REMOVE, "ucm.editor.effects.remove", () -> remove(i)).setId(path + ".remove"));
		}
		column.addChild(title);
		view.fields.put(path, column);

		switch (type) {
			case "sound" -> sound(column, i, layer);
			case "particle" -> particle(column, i, layer);
			case "trail" -> trail(column, i, layer);
			case "hitstop" -> hitstop(column, i, layer);
			case "flash" -> flash(column, i, layer);
			case "camera" -> camera(column, i, layer);
			case "screen" -> screen(column, i, layer);
			case "entity" -> EntityRows.add(this, column, i, layer);
			case "photon" -> PhotonRows.add(this, column, i, layer);
			default -> column.addChild(BlockView.rawBox(layer));
		}
		if (known) filters(column, i, layer);
		return column;
	}

	private void sound(UIElement column, int i, JsonObject layer) {
		row(column, "time", number(i, layer, "time", "0"));
		row(column, "sound", sounds(i, layer.get("sound")));
		row(column, "volume", number(i, layer, "volume", "1"));
		row(column, "pitch", number(i, layer, "pitch", "1"));
		row(column, "pitch_spread", number(i, layer, "pitch_spread", "0"));
		row(column, "source", source(i, layer.get("source")));
		row(column, "follow", flag(i, layer, "follow", false));
		row(column, "loop", flag(i, layer, "loop", false));
		row(column, "fade_in", number(i, layer, "fade_in", "0"));
		row(column, "fade_out", number(i, layer, "fade_out", "0"));
	}

	private void particle(UIElement column, int i, JsonObject layer) {
		String name = layer.get("particle") instanceof JsonPrimitive p ? p.getAsString() : "";
		ParticleFile file = custom(name);
		row(column, "time", number(i, layer, "time", "0"));
		row(column, "particle", particles(i, layer.get("particle")));
		row(column, "count", number(i, layer, "count", "1"));
		anchor(column, i, layer, "anchor", "entity");
		row(column, "hand", option(i, "hand", layer.get("hand"), HANDS, "ucm.editor.hand."));
		three(column, i, layer, "offset");
		three(column, i, layer, "spread");
		three(column, i, layer, "motion");
		// vanilla particles can't follow
		if (file != null || layer.has("follow")) row(column, "follow", flag(i, layer, "follow", false));
		row(column, "every", number(i, layer, "every", "0"));
		row(column, "until", number(i, layer, "until", "0"));
		passed(column, i, layer.get("values"), file);
	}

	private void trail(UIElement column, int i, JsonObject layer) {
		row(column, "time", number(i, layer, "time", "0"));
		row(column, "length", number(i, layer, "length", "0"));
		anchor(column, i, layer, "from", "blade_base");
		anchor(column, i, layer, "to", "blade_tip");
		row(column, "hand", option(i, "hand", layer.get("hand"), HANDS, "ucm.editor.hand."));
		row(column, "edge", option(i, "edge", layer.get("edge"), EDGES, "ucm.editor.effects.edge."));
		row(column, "color", color(i, "color", layer.get("color"), Component.literal("#ffffff")));
		row(column, "end_color", color(i, "end_color", layer.get("end_color"), Component.translatable("ucm.editor.particles.same")));
		row(column, "alpha", number(i, layer, "alpha", "0.8"));
		row(column, "linger", number(i, layer, "linger", "0.2"));
		row(column, "width", number(i, layer, "width", "1"));
		row(column, "taper", number(i, layer, "taper", "0"));
		row(column, "texture", texture(i, layer.get("texture"), Component.translatable("ucm.editor.effects.plain_color"),
			IdSearch.known(IdKind.PARTICLE_SPRITE)));
		row(column, "blend", option(i, "blend", layer.get("blend"), BLENDS.reversed(), "ucm.editor.effects.blend."));
		row(column, "glow", flag(i, layer, "glow", true));
		row(column, "ramp", ramp(i, layer.get("ramp")));
		gated(column, i, layer, "rim", "rim_color", color(i, "rim_color", layer.get("rim_color"), Component.literal("#ffffff")));
		row(column, "solid", number(i, layer, "solid", "0"));
		gated(column, i, layer, "ragged", "grain", number(i, layer, "grain", "1"));
		row(column, "out", number(i, layer, "out", Component.translatable("ucm.editor.particles.same").getString()));
	}

	private UIElement ramp(int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].ramp";
		if (value != null && !(value instanceof JsonArray list && list.asList().stream().allMatch(JsonElement::isJsonPrimitive))) return raw(path, value);
		JsonArray colors = value == null ? new JsonArray() : value.getAsJsonArray();
		// not line(), its full width would push it under the label
		UIElement column = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(4));
		for (int j = 0; j < colors.size(); j++) {
			int at = j;
			TextField field = new TextField();
			field.layout(l -> l.width(52));
			view.commitOn(field, colors.get(j).getAsString(), EffectForm::hex, typed -> {
				JsonArray written = layer(i).getAsJsonArray("ramp");
				written.set(at, new JsonPrimitive(typed.trim()));
				set(i, "ramp", written);
			});
			view.fields.put(path + "[" + j + "]", field);
			UIElement entry = Header.together(2, field);
			if (view.editable()) entry.addChild(view.button(Themes.REMOVE, "ucm.editor.effects.remove_color", () -> removeColor(i, at)).setId(path + "[" + j + "].remove"));
			column.addChild(entry);
		}
		if (view.editable() && colors.size() < 8) {
			column.addChild(view.button(Themes.ADD, "ucm.editor.effects.add_color", () -> addColor(i)).setId(path + ".add"));
		}
		view.fields.put(path, column);
		return column;
	}

	// a ramp needs two colors, so the first add makes both
	private void addColor(int i) {
		JsonArray colors = layer(i).get("ramp") instanceof JsonArray list ? list : new JsonArray();
		if (colors.isEmpty()) {
			colors.add("#ffffff");
			colors.add("#ffffff");
		} else colors.add(colors.get(colors.size() - 1));
		set(i, "ramp", colors);
		view.edited(true);
	}

	private void removeColor(int i, int j) {
		JsonArray colors = layer(i).getAsJsonArray("ramp");
		colors.remove(j);
		set(i, "ramp", colors.size() < 2 ? null : colors);
		view.edited(true);
	}

	// extra is a load error without key, so it only shows with it and goes with it
	void gated(UIElement column, int i, JsonObject layer, String key, String extra, UIElement input) {
		String path = "layers[" + i + "]." + key;
		JsonElement value = layer.get(key);
		UIElement hidden = Header.row("effects", extra, input);
		hidden.setDisplay(layer.has(extra) || value != null && !zero(value));
		if (value != null && !value.isJsonPrimitive()) row(column, key, raw(path, value));
		else row(column, key, box(path, value, "0", typed -> {
			JsonElement written = typed.isEmpty() ? null : BlockView.number(typed);
			boolean off = written == null || zero(written);
			JsonArray layers = layers();
			JsonObject changed = layers.get(i).getAsJsonObject();
			if (off) {
				changed.remove(key);
				changed.remove(extra);
				if (input instanceof TextField field) field.setText("", false);
			} else changed.add(key, written);
			view.file.setHeader("layers", layers);
			hidden.setDisplay(!off);
		}));
		column.addChild(hidden);
	}

	static boolean zero(JsonElement value) {
		return value instanceof JsonPrimitive p && p.isNumber() && p.getAsDouble() == 0;
	}

	private static boolean hex(String typed) {
		return typed.trim().matches("#[0-9a-fA-F]{6}");
	}

	private void hitstop(UIElement column, int i, JsonObject layer) {
		row(column, "time", number(i, layer, "time", "0"));
		row(column, "length", number(i, layer, "length", "0.06"));
		row(column, "jitter", number(i, layer, "jitter", "0"));
		row(column, "who", option(i, "who", layer.get("who"), WHO, "ucm.editor.effects.who."));
	}

	private void flash(UIElement column, int i, JsonObject layer) {
		row(column, "time", number(i, layer, "time", "0"));
		row(column, "color", color(i, "color", layer.get("color"), Component.literal("#ffffff")));
		row(column, "strength", number(i, layer, "strength", "1"));
		row(column, "length", number(i, layer, "length", "0.15"));
		row(column, "who", option(i, "who", layer.get("who"), WHO, "ucm.editor.effects.who."));
	}

	private void camera(UIElement column, int i, JsonObject layer) {
		row(column, "time", number(i, layer, "time", "0"));
		row(column, "shake", number(i, layer, "shake", "0"));
		row(column, "punch", number(i, layer, "punch", "0"));
		row(column, "fov", number(i, layer, "fov", "0"));
		row(column, "length", number(i, layer, "length", "0.25"));
		row(column, "who", option(i, "who", layer.get("who"), WHO, "ucm.editor.effects.who."));
	}

	private void screen(UIElement column, int i, JsonObject layer) {
		String look = layer.get("look") instanceof JsonPrimitive p ? p.getAsString() : "";
		boolean bars = look.equals("bars");
		String color = bars || look.equals("vignette") ? "#000000" : "#ffffff";
		row(column, "time", number(i, layer, "time", "0"));
		screenRow(column, "look", look(i, layer.get("look")));
		screenRow(column, "color", color(i, "color", layer.get("color"), Component.literal(color)));
		screenRow(column, "strength", number(i, layer, "strength", "1"));
		screenRow(column, "fade_in", number(i, layer, "fade_in", "0"));
		screenRow(column, "length", number(i, layer, "length", "0"));
		screenRow(column, "fade_out", number(i, layer, "fade_out", "0.3"));
		// a hand written one the look can't take stays visible so it can be cleared
		if (!bars || layer.has("blend")) screenRow(column, "blend", option(i, "blend", layer.get("blend"),
			look.equals("flash") ? BLENDS : BLENDS.reversed(), "ucm.editor.effects.blend."));
		if (look.equals("texture") || layer.has("texture")) screenRow(column, "texture", screenTexture(i, layer.get("texture")));
		if (bars || layer.has("size")) screenRow(column, "size", number(i, layer, "size", "0.12"));
		row(column, "who", option(i, "who", layer.get("who"), WHO, "ucm.editor.effects.who."));
	}

	private UIElement look(int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].look";
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (value != null && !LOOKS.contains(current)) return raw(path, value);
		Selector<String> selector = new Header(view).picker(LOOKS, current, "ucm.editor.effects.look.", picked -> pickLook(i, picked));
		view.fields.put(path, selector);
		return selector;
	}

	// keys the new look doesn't take are load errors
	private void pickLook(int i, String look) {
		JsonArray layers = layers();
		JsonObject layer = layers.get(i).getAsJsonObject();
		layer.addProperty("look", look);
		if (!look.equals("texture")) layer.remove("texture");
		if (!look.equals("bars")) layer.remove("size");
		String blend = look.equals("flash") ? "add" : "normal";
		if (look.equals("bars") || layer.get("blend") instanceof JsonPrimitive p && p.getAsString().equals(blend)) layer.remove("blend");
		write(layers);
	}

	private UIElement screenTexture(int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].texture";
		if (value != null && !(value instanceof JsonPrimitive)) return raw(path, value);
		Map<String, Component> known = new LinkedHashMap<>();
		ScreenEffects.textures().forEach(id -> known.put(id.toString(), Component.literal(id.toString())));
		return picker(path, IdKind.PARTICLE_SPRITE, known, value, picked -> set(i, "texture", picked));
	}

	// the first option is the default and isn't written
	UIElement option(int i, String key, @Nullable JsonElement value, List<String> options, String lang) {
		String path = "layers[" + i + "]." + key;
		String current = value == null ? options.getFirst() : value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (!options.contains(current)) return raw(path, value);
		Selector<String> selector = new Header(view).picker(options, current, lang,
			picked -> set(i, key, picked.equals(options.getFirst()) ? null : new JsonPrimitive(picked)));
		view.fields.put(path, selector);
		return selector;
	}

	// a point is its name, or an object once it has an offset. a bone is always an object
	void anchor(UIElement column, int i, JsonObject layer, String key, String unset) {
		String path = "layers[" + i + "]." + key;
		JsonElement value = layer.get(key);
		JsonObject object = value instanceof JsonObject o ? o : null;
		JsonObject bone = object != null && object.get("bone") instanceof JsonPrimitive ? object : null;
		boolean moved = object != null && object.get("point") instanceof JsonPrimitive p && HELD.contains(p.getAsString());
		String current = bone != null ? "bone" : moved ? object.get("point").getAsString()
			: value == null ? unset : value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (bone == null && !moved && (current.equals("bone") || !ANCHORS.contains(current))) {
			row(column, key, raw(path, value));
			return;
		}
		Selector<String> selector = new Header(view).picker(ANCHORS, current, "ucm.editor.effects.anchor.", picked -> {
			JsonElement written = picked.equals(unset) ? null : new JsonPrimitive(picked);
			if (picked.equals("bone")) {
				JsonObject fresh = new JsonObject();
				fresh.addProperty("bone", "right_arm");
				written = fresh;
			}
			set(i, key, written);
			view.edited(true);
		});
		view.fields.put(path, selector);
		row(column, key, selector);
		if (HELD.contains(current)) offset(column, path, "item_offset", object == null ? null : object.get("offset"), written -> {
			if (written == null) {
				set(i, key, current.equals(unset) ? null : new JsonPrimitive(current));
				return;
			}
			JsonObject fresh = new JsonObject();
			fresh.addProperty("point", current);
			fresh.add("offset", written);
			set(i, key, fresh);
		});
		if (bone == null) return;

		row(column, "bone", box(path + ".bone", bone.get("bone"), "right_arm",
			typed -> setBone(i, key, "bone", new JsonPrimitive(typed))));
		offset(column, path, "bone_offset", bone.get("offset"), written -> setBone(i, key, "offset", written));
	}

	// all zero writes nothing
	private void offset(UIElement column, String path, String lang, @Nullable JsonElement value, Consumer<JsonArray> write) {
		Label name = Header.name("effects", lang);
		name.style(s -> s.tooltips(Component.translatable("ucm.editor.field.effects." + lang)));
		boxes(column, path + ".offset", name, value, XYZ, "0", written -> {
			boolean zero = written == null || written.asList().stream().allMatch(EffectForm::zero);
			write.accept(zero ? null : written);
		});
	}

	private void setBone(int i, String key, String part, @Nullable JsonElement value) {
		JsonObject bone = layer(i).getAsJsonObject(key);
		if (value == null) bone.remove(part);
		else bone.add(part, value);
		set(i, key, bone);
	}

	// empty picks the plain one
	UIElement texture(int i, @Nullable JsonElement value, Component plain, Map<String, Component> found) {
		String path = "layers[" + i + "].texture";
		if (value != null && !(value instanceof JsonPrimitive)) return raw(path, value);
		Map<String, Component> known = new LinkedHashMap<>();
		known.put("", plain);
		known.putAll(found);
		IdSearch search = IdSearch.of(IdKind.PARTICLE_SPRITE, known, plain);
		// the field loses its placeholder when the theme applies, so plain is picked too
		search.setSelected(value == null ? "" : value.getAsString(), false);
		search.setOnValueChanged(picked -> {
			view.flush();
			set(i, "texture", picked.isEmpty() ? null : new JsonPrimitive(picked));
			// some rows only show once there is one
			view.edited(true);
		});
		search.setActive(view.editable());
		view.fields.put(path, search);
		return search;
	}

	UIElement color(int i, String key, @Nullable JsonElement value, Component empty) {
		String path = "layers[" + i + "]." + key;
		if (value != null && !value.isJsonPrimitive()) return raw(path, value);
		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(empty));
		view.commitOn(field, value == null ? "" : value.getAsString(), typed -> typed.isBlank() || hex(typed),
			typed -> set(i, key, typed.isBlank() ? null : new JsonPrimitive(typed.trim())));
		view.fields.put(path, field);
		return field;
	}

	// empty ones stay folded away
	private void filters(UIElement column, int i, JsonObject layer) {
		String path = "layers[" + i + "]";
		boolean open = view.openMaterials.contains(path);
		if (view.editable()) {
			Button fold = new Button().setText("ucm.editor.effects.materials").addPreIcon(open ? Themes.UP : Themes.DOWN);
			fold.layout(l -> l.width(84));
			fold.setOnClick(e -> {
				view.flush();
				if (!view.openMaterials.remove(path)) view.openMaterials.add(path);
				BlockView.later(view::rebuild);
			});
			fold.setId(path + ".materials");
			column.addChild(fold);
		}
		for (String key : FILTERS) {
			if (!open && !layer.has(key)) continue;
			row(column, key, materials(i, key, layer.get(key)));
		}
	}

	// one material is a plain string, more of them a list
	private UIElement materials(int i, String key, @Nullable JsonElement value) {
		String path = "layers[" + i + "]." + key;
		List<String> ids = new ArrayList<>();
		for (JsonElement entry : value == null ? List.<JsonElement>of() : value instanceof JsonArray list ? list.asList() : List.of(value)) {
			if (!(entry instanceof JsonPrimitive p && p.isString())) return raw(path, value);
			ids.add(entry.getAsString());
		}

		IdKind kind = key.endsWith("weapon") ? IdKind.ITEM_MATERIAL : IdKind.ENTITY_MATERIAL;
		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(kind));
		UIElement chips = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).gapAll(2));
		for (int j = 0; j < ids.size(); j++) {
			// a plain name is in the namespace of this file
			ResourceLocation id = Parser.id(ids.get(j), view.schema.file().getNamespace());
			Component name = id == null ? null : known.remove(id.toString());
			int at = j;
			chips.addChild(new Header(view).chip(name == null ? Component.literal(ids.get(j)) : name, () -> {
				view.flush();
				ids.remove(at);
				setMaterials(i, key, ids);
			}));
		}

		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		if (!ids.isEmpty()) column.addChild(chips);
		view.fields.put(path, column);
		if (!view.editable()) return column;

		IdSearch search = IdSearch.of(kind, known, Component.translatable("ucm.editor.effects.add_material"));
		search.setOnValueChanged(picked -> {
			view.flush();
			if (picked.indexOf(':') < 0 || ResourceLocation.tryParse(picked) == null || ids.contains(picked)) {
				BlockView.later(view::rebuild);
				return;
			}
			ids.add(picked);
			setMaterials(i, key, ids);
		});
		search.setId(path + ".add");
		return column.addChild(search);
	}

	private void setMaterials(int i, String key, List<String> ids) {
		if (ids.isEmpty()) set(i, key, null);
		else if (ids.size() == 1) set(i, key, new JsonPrimitive(ids.getFirst()));
		else {
			JsonArray list = new JsonArray();
			ids.forEach(list::add);
			set(i, key, list);
		}
		view.edited(true);
	}

	private static void row(UIElement column, String key, UIElement input) {
		column.addChild(Header.row("effects", key, input));
	}

	// same keys as other layers but they mean something else here
	private static void screenRow(UIElement column, String key, UIElement input) {
		column.addChild(Header.row("effects.screen", key, input));
	}

	// not view.raw, deleting a picked one inside a list crashes
	UIElement raw(String path, JsonElement value) {
		Label label = BlockView.rawBox(value);
		view.fields.put(path, label);
		return label;
	}

	UIElement number(int i, JsonObject layer, String key, String empty) {
		String path = "layers[" + i + "]." + key;
		JsonElement value = layer.get(key);
		if (value != null && !value.isJsonPrimitive()) return raw(path, value);
		return box(path, value, empty, typed -> set(i, key, typed.isEmpty() ? null : BlockView.number(typed)));
	}

	TextField box(String path, @Nullable JsonElement value, String empty, Consumer<String> write) {
		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(Component.literal(empty)));
		view.commitOn(field, value == null ? "" : value.getAsString(), typed -> write.accept(typed.trim()));
		view.fields.put(path, field);
		return field;
	}

	UIElement flag(int i, JsonObject layer, String key, boolean unset) {
		String path = "layers[" + i + "]." + key;
		JsonElement value = layer.get(key);
		if (value != null && !(value instanceof JsonPrimitive p && p.isBoolean())) return raw(path, value);
		Switch toggle = new Switch().setOn(value == null ? unset : value.getAsBoolean(), false);
		toggle.setOnSwitchChanged(on -> {
			view.flush();
			set(i, key, on == unset ? null : new JsonPrimitive(on));
			view.edited(false);
		});
		toggle.setActive(view.editable());
		view.fields.put(path, toggle);
		return new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).height(14)).addChild(toggle);
	}

	private UIElement source(int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].source";
		Map<String, Component> sources = IdSearch.known(IdKind.SOUND_SOURCE);
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "own";
		if (value != null && !sources.containsKey(current)) return raw(path, value);
		List<String> options = Stream.concat(Stream.of("own"), sources.keySet().stream()).toList();
		Selector<String> selector = new Header(view).picker(options, current, "ucm.editor.effects.source.", picked -> set(i, "source", picked.equals("own") ? null : new JsonPrimitive(picked)));
		selector.setCandidateUIProvider(id -> {
			Label label = Header.described(new Label(), "ucm.editor.effects.source." + id, id);
			if (!id.equals("own")) label.setText(sources.get(id));
			return label;
		});
		view.fields.put(path, selector);
		return selector;
	}

	// one sound is a plain string, more of them a list with weights
	private UIElement sounds(int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].sound";
		List<JsonElement> entries = value instanceof JsonArray list ? list.asList() : value == null ? List.of() : List.of(value);
		// weights only go with a list
		if (!entries.stream().allMatch(entry -> entry.isJsonPrimitive() || value instanceof JsonArray
			&& entry instanceof JsonObject object && object.get("sound") instanceof JsonPrimitive
			&& (!object.has("weight") || object.get("weight").isJsonPrimitive()))) return raw(path, value);
		UIElement column = new UIElement().layout(l -> l.gapAll(3));
		if (value instanceof JsonArray) {
			for (int j = 0; j < entries.size(); j++) column.addChild(choice(i, j, entries.size(), entries.get(j)));
			view.fields.put(path, column);
		} else {
			column.addChild(picker(path, IdKind.SOUND, IdSearch.known(IdKind.SOUND), value, picked -> set(i, "sound", picked)));
		}
		if (view.editable()) {
			column.addChild(view.button(Themes.ADD, "ucm.editor.effects.add_choice", () -> addChoice(i)).setId(path + ".add"));
		}
		return column;
	}

	private UIElement choice(int i, int j, int count, JsonElement entry) {
		String path = "layers[" + i + "].sound[" + j + "]";
		JsonElement sound = entry instanceof JsonObject object ? object.get("sound") : entry;
		JsonElement weight = entry instanceof JsonObject object ? object.get("weight") : null;
		UIElement row = line();
		UIElement search = picker(path, IdKind.SOUND, IdSearch.known(IdKind.SOUND), sound,
			picked -> setChoice(i, j, picked, choiceWeight(i, j)));
		search.layout(l -> l.flexGrow(1).flexShrink(1).minWidth(100));
		TextField field = box(path + ".weight", weight, "1",
			typed -> setChoice(i, j, choiceSound(i, j), typed.isEmpty() ? null : BlockView.number(typed)));
		field.layout(l -> l.width(36));
		UIElement weighted = Header.together(4, BlockView.plain(Component.translatable("ucm.editor.effects.weight")), field);
		if (view.editable() && count > 1) {
			weighted.addChild(view.button(Themes.REMOVE, "ucm.editor.effects.remove_choice", () -> removeChoice(i, j)).setId(path + ".remove"));
		}
		row.addChildren(search, weighted);
		return row;
	}

	private UIElement particles(int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].particle";
		if (value != null && !(value instanceof JsonPrimitive)) return raw(path, value);
		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(IdKind.CUSTOM_PARTICLE));
		IdSearch.known(IdKind.PARTICLE).forEach((id, name) -> {
			ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(ResourceLocation.parse(id));
			if (type instanceof SimpleParticleType || EffectFile.blockParticle(type)) known.putIfAbsent(id, name);
		});
		return picker(path, IdKind.CUSTOM_PARTICLE, known, value, picked -> {
			pickParticle(i, picked);
			BlockView.later(view::rebuild);
		});
	}

	IdSearch picker(String path, IdKind kind, Map<String, Component> known, @Nullable JsonElement value,
		Consumer<JsonPrimitive> write) {
		IdSearch search = IdSearch.of(kind, known, Component.translatable("ucm.editor.id.pick"));
		if (value != null) search.setSelected(value.getAsString(), false);
		search.setOnValueChanged(picked -> {
			view.flush();
			// a layer needs one, the old one comes back
			if (picked.isEmpty()) {
				BlockView.later(view::rebuild);
				return;
			}
			write.accept(new JsonPrimitive(picked));
			view.edited(false);
		});
		search.setActive(view.editable());
		view.fields.put(path, search);
		return search;
	}

	@Nullable
	private ParticleFile custom(String name) {
		ResourceLocation id = name.isEmpty() ? null : Parser.id(name, view.schema.file().getNamespace());
		return id == null ? null : ClientParticles.loaded().get(id);
	}

	// one write, so undo takes back both
	private void pickParticle(int i, JsonPrimitive picked) {
		JsonArray layers = layers();
		JsonObject layer = layers.get(i).getAsJsonObject();
		layer.add("particle", picked);
		ParticleFile file = custom(picked.getAsString());
		// a custom one that isn't loaded may well declare them
		boolean unloaded = file == null && IdSearch.known(IdKind.CUSTOM_PARTICLE).containsKey(picked.getAsString());
		if (!unloaded && layer.get("values") instanceof JsonObject values) {
			// it doesn't load with values it never declared
			values.keySet().removeIf(name -> file == null || !file.values().defaults().containsKey(name));
			if (values.isEmpty()) layer.remove("values");
		}
		view.file.setHeader("layers", layers);
	}

	private void three(UIElement column, int i, JsonObject layer, String key) {
		boxes(column, "layers[" + i + "]." + key, Header.name("effects", key), layer.get(key), XYZ, "0", written -> set(i, key, written));
	}

	// the numbers share one list, it goes away once all boxes are empty
	void boxes(UIElement column, String path, Label label, @Nullable JsonElement value, List<String> parts, String unset, Consumer<JsonArray> write) {
		if (value != null && !(value instanceof JsonArray list && list.size() == parts.size() && list.asList().stream().allMatch(JsonElement::isJsonPrimitive))) {
			column.addChild(line().addChildren(label, raw(path, value)));
			return;
		}
		UIElement row = line();
		row.addChild(label);
		TextField[] boxes = new TextField[parts.size()];
		UIElement[] pairs = new UIElement[parts.size()];
		for (int j = 0; j < parts.size(); j++) {
			boxes[j] = box(path + "[" + j + "]", value == null ? null : value.getAsJsonArray().get(j), unset, typed -> {
				if (Stream.of(boxes).allMatch(box -> box.getValue().isBlank())) {
					write.accept(null);
					return;
				}
				JsonArray written = new JsonArray();
				for (TextField box : boxes) {
					String text = box.getValue().trim();
					written.add(BlockView.number(text.isEmpty() ? unset : text));
				}
				write.accept(written);
			});
			boxes[j].layout(l -> l.width(90).flexShrink(1).minWidth(24));
			Label name = BlockView.plain(Component.translatable(parts.get(j)));
			pairs[j] = Header.together(2, name, boxes[j]);
		}
		row.addChild(Header.together(4, pairs));
		column.addChild(row);
	}

	// what a custom particle declares, plus leftovers so they can be cleared
	private void passed(UIElement column, int i, @Nullable JsonElement value, @Nullable ParticleFile file) {
		String path = "layers[" + i + "].values";
		if (value != null && !(value instanceof JsonObject object && object.asMap().values().stream().allMatch(JsonElement::isJsonPrimitive))) {
			column.addChild(BlockView.plain(Component.translatable("ucm.editor.effects.passed")));
			column.addChild(raw(path, value));
			return;
		}
		Set<String> names = new LinkedHashSet<>(file == null ? List.of() : file.values().defaults().keySet());
		if (value != null) names.addAll(value.getAsJsonObject().keySet());
		if (names.isEmpty()) return;
		column.addChild(BlockView.plain(Component.translatable("ucm.editor.effects.passed")));
		for (String name : names) {
			Label label = BlockView.plain(Component.literal(name));
			label.layout(l -> l.width(84));
			Object fallback = file == null ? null : file.values().defaults().get(name);
			TextField field = box(path + "." + name, value == null ? null : value.getAsJsonObject().get(name),
				fallback == null ? "" : fallback.toString(), typed -> pass(i, name, typed));
			field.layout(l -> l.width(120));
			UIElement row = line();
			row.addChildren(label, field);
			column.addChild(row);
		}
	}

	private void pass(int i, String name, String typed) {
		JsonObject values = layer(i).get("values") instanceof JsonObject object ? object.deepCopy() : new JsonObject();
		if (typed.isEmpty()) values.remove(name);
		else if (typed.equals("true") || typed.equals("false")) values.addProperty(name, typed.equals("true"));
		else values.add(name, BlockView.number(typed));
		set(i, "values", values.isEmpty() ? null : values);
	}

	// header() returns the file's live json, copy it
	JsonArray layers() {
		return view.file.header().get("layers") instanceof JsonArray list ? list.deepCopy() : new JsonArray();
	}

	private JsonObject layer(int i) {
		return layers().get(i).getAsJsonObject();
	}

	void set(int i, String key, @Nullable JsonElement value) {
		JsonArray layers = layers();
		JsonObject layer = layers.get(i).getAsJsonObject();
		if (value == null) layer.remove(key);
		else layer.add(key, value);
		view.file.setHeader("layers", layers);
	}

	private void add(String type, @Nullable String picked) {
		JsonObject layer = new JsonObject();
		layer.addProperty("type", type);
		if (picked != null) layer.addProperty(type, picked);
		// a one shot with length 0 shows nothing
		if (type.equals("trail")) layer.addProperty("length", 0.35);
		if (type.equals("screen") || type.equals("entity")) {
			layer.addProperty("look", "tint");
			layer.addProperty("length", 0.5);
		}
		JsonArray layers = layers();
		layers.add(layer);
		write(layers);
	}

	private void move(int from, int to) {
		JsonArray layers = layers();
		JsonElement moved = layers.get(from);
		layers.set(from, layers.get(to));
		layers.set(to, moved);
		write(layers);
	}

	private void remove(int i) {
		JsonArray layers = layers();
		layers.remove(i);
		write(layers);
	}

	void write(JsonArray layers) {
		view.file.setHeader("layers", layers);
		view.edited(true);
	}

	private JsonArray choices(int i) {
		JsonElement sound = layer(i).get("sound");
		if (sound instanceof JsonArray list) return list;
		JsonArray list = new JsonArray();
		if (sound != null) list.add(sound);
		return list;
	}

	private JsonPrimitive choiceSound(int i, int j) {
		JsonElement entry = choices(i).get(j);
		return (entry instanceof JsonObject object ? object.get("sound") : entry).getAsJsonPrimitive();
	}

	@Nullable
	private JsonElement choiceWeight(int i, int j) {
		return choices(i).get(j) instanceof JsonObject object ? object.get("weight") : null;
	}

	private void setChoice(int i, int j, JsonPrimitive sound, @Nullable JsonElement weight) {
		JsonArray list = choices(i);
		if (weight == null) list.set(j, sound);
		else {
			JsonObject entry = new JsonObject();
			entry.add("sound", sound);
			entry.add("weight", weight);
			list.set(j, entry);
		}
		set(i, "sound", list);
	}

	private void addChoice(int i) {
		JsonArray list = choices(i);
		list.add(SOUND);
		set(i, "sound", list);
		view.edited(true);
	}

	private void removeChoice(int i, int j) {
		JsonArray list = choices(i);
		list.remove(j);
		set(i, "sound", list.size() == 1 && list.get(0).isJsonPrimitive() ? list.get(0) : list);
		view.edited(true);
	}
}
