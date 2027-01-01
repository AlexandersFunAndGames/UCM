package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.client.ClientEffects;
import com.alexander.ucm.neoforge.client.ClientParticles;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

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
	private static final List<String> TYPES = List.of("sound", "particle", "trail", "hitstop", "flash", "camera", "screen", "entity", "photon", "world", "text");
	// all dark enough for white text
	private static final Map<String, Integer> COLORS = Map.ofEntries(
		Map.entry("sound", 0x2F7E8C),
		Map.entry("particle", 0xA85A20),
		Map.entry("trail", 0x4A62B8),
		Map.entry("hitstop", 0x5E6673),
		Map.entry("flash", 0x80701C),
		Map.entry("camera", 0x3E7D46),
		Map.entry("screen", 0x7A4FA8),
		Map.entry("entity", 0xA04A78),
		Map.entry("photon", 0x1F7A66),
		Map.entry("world", 0x7D5A3E),
		Map.entry("text", 0x5F6B22));
	private static final List<String> FILTERS = List.of("material", "except_material", "weapon", "except_weapon");
	static final List<String> WHO = List.of("self", "source", "both");
	private static final List<String> ANCHORS = List.of("entity", "hand", "blade_base", "blade_tip", "contact", "bone");
	private static final List<String> HELD = List.of("hand", "blade_base", "blade_tip");
	static final List<String> HANDS = List.of("main", "off");
	static final List<String> BLENDS = List.of("add", "normal");
	private static final List<String> EDGES = List.of("trailing", "middle");
	private static final List<String> LIES = List.of("camera", "ground");
	static final List<String> XYZ = List.of("ucm.editor.particles.part.x", "ucm.editor.particles.part.y", "ucm.editor.particles.part.z");

	private static final IGuiTexture DARK_COPY = Icons.COPY.copy().setColor(EditorTheme.LIGHT.text);
	private static final IGuiTexture COPY = DynamicTexture.of(() -> EditorTheme.current() == EditorTheme.LIGHT ? DARK_COPY : Icons.COPY);

	final BlockView view;
	private final UIElement form = new UIElement().layout(l -> l.gapAll(3).paddingVertical(2));

	EffectForm(BlockView view) {
		this.view = view;
	}

	UIElement form() {
		Button play = play();
		UIElement top = line().addChild(play);
		// a disabled button doesn't tick
		top.addEventListener(UIEvents.TICK, e -> play.setActive(view.errors.isEmpty() && !((EditorScreen) view.host).checking()));
		form.addChild(top);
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
		if (layers.isEmpty() && view.editable()) form.addChild(TagForm.note(Component.translatable("ucm.editor.effects.empty")));
		UIElement column = new UIElement().layout(l -> l.gapAll(8));
		for (int i = 0; i < layers.size(); i++) column.addChild(layer(i, layers.size(), layers.get(i).getAsJsonObject()));
		view.fields.put("layers", column);
		form.addChild(column);

		if (view.editable() && layers.size() < MOST_LAYERS) {
			heading("add_layer");
			UIElement add = line();
			for (String type : TYPES) add.addChild(adder(type));
			form.addChild(add);
		}
		return form;
	}

	private Button play() {
		Button button = new Button().setText("ucm.editor.effects.play").addPreIcon(Themes.PLAY);
		button.style(s -> s.tooltips(Component.translatable("ucm.editor.effects.play.tooltip")));
		button.setOnClick(e -> {
			view.flush();
			BlockView.later(() -> {
				EditorScreen screen = (EditorScreen) view.host;
				List<LoadError> errors = new ArrayList<>();
				EffectFile file = EffectFile.preview(screen.id(), view.file.encode(), ClientParticles.loaded(), errors);
				if (file == null) screen.showErrors(errors);
				else {
					ClientEffects.preview(file);
					screen.close();
					// closing our own window can leave the game paused or thinking it lost focus
					Minecraft minecraft = Minecraft.getInstance();
					if (minecraft.screen instanceof PauseScreen) minecraft.setScreen(null);
					minecraft.setWindowActive(true);
				}
			});
		});
		button.setId("play");
		return button;
	}

	private Button adder(String type) {
		// the white plus, the light theme's dark one is lost on these
		Button button = new Button().setText("ucm.editor.effects.add_" + type).addPreIcon(SpriteTexture.of(Themes.SHEET).setSprite(96, 0, 10, 10));
		int color = COLORS.get(type);
		IGuiTexture fill = BlockView.sprite(0, 2, color);
		IGuiTexture hover = new GuiTextureGroup(BlockView.sprite(0, 2, FastColor.ARGB32.lerp(0.06F, color, 0xFFFFFF)),
			new ColorBorderTexture(-1, 0xFFFFFFFF));
		button.buttonStyle(s -> s.baseTexture(fill).hoverTexture(hover).pressedTexture(hover));
		button.textStyle(s -> s.textColor(0xFFFFFF).textShadow(true));
		// hover only shows when the button itself is what's under the mouse
		button.getChildren().forEach(child -> child.setAllowHitTest(false));
		// same width for all so they wrap as a grid
		button.layout(l -> l.width(118));
		button.style(s -> s.tooltips(Component.translatable("ucm.editor.effects.add_" + type + ".desc")));
		button.setOnClick(e -> {
			view.flush();
			BlockView.later(() -> add(type));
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
		boolean folded = view.foldedLayers.contains(i);
		EditorTheme theme = EditorTheme.current();
		UIElement panel = new UIElement();
		panel.style(s -> s.background(BlockView.sprite(32, 1, theme.lane)));
		view.fields.put(path, panel);

		UIElement header = line();
		header.layout(l -> l.paddingAll(3));
		header.style(s -> s.background(BlockView.sprite(0, 2, COLORS.getOrDefault(type, 0x666666))));
		Label title = BlockView.plain(Component.translatable("ucm.editor.effects.layer", i + 1,
			known ? Component.translatable("ucm.editor.effects." + type) : Component.literal(type)));
		title.textStyle(s -> s.textColor(0xFFFFFF).textShadow(true));
		// pushes the buttons to the right
		header.addChildren(title, new UIElement().layout(l -> l.flexGrow(1)));
		Button fold = new Button().setText(folded ? "ucm.editor.effects.show" : "ucm.editor.effects.hide");
		fold.setOnClick(e -> {
			view.flush();
			if (!view.foldedLayers.remove(i)) view.foldedLayers.add(i);
			BlockView.later(view::rebuild);
		});
		header.addChild(fold.setId(path + ".fold"));
		if (view.editable()) {
			if (i > 0) header.addChild(view.button(Themes.UP, "ucm.editor.effects.up", () -> move(i, i - 1)).setId(path + ".up"));
			if (i < count - 1) header.addChild(view.button(Themes.DOWN, "ucm.editor.effects.down", () -> move(i, i + 1)).setId(path + ".down"));
			if (count < MOST_LAYERS) header.addChild(view.button(COPY, "ucm.editor.effects.duplicate", () -> duplicate(i)).setId(path + ".duplicate"));
			if (count > 1) header.addChild(view.button(Themes.REMOVE, "ucm.editor.effects.remove", () -> remove(i)).setId(path + ".remove"));
		}
		panel.addChild(header);
		if (folded) return panel;

		UIElement column = new UIElement().layout(l -> l.gapAll(3).paddingAll(4));
		panel.addChild(column);
		switch (type) {
			case "sound" -> sound(column, i, layer);
			case "particle" -> particle(column, i, layer);
			case "trail" -> trail(column, i, layer);
			case "hitstop" -> hitstop(column, i, layer);
			case "flash" -> flash(column, i, layer);
			case "camera" -> camera(column, i, layer);
			case "screen" -> ScreenRows.add(this, column, i, layer);
			case "entity" -> EntityRows.add(this, column, i, layer);
			case "photon" -> PhotonRows.add(this, column, i, layer);
			case "world" -> WorldRows.add(this, column, i, layer);
			case "text" -> TextRows.add(this, column, i, layer);
			default -> column.addChild(BlockView.rawBox(layer));
		}
		if (known) filters(column, i, layer);
		return panel;
	}

	private void sound(UIElement column, int i, JsonObject layer) {
		row(column, "time", number(i, layer, "time", "0"));
		row(column, "sound", sounds(i, layer.get("sound")));
		row(column, "volume", formula("effects", i, layer, "volume", "1"));
		row(column, "pitch", formula("effects", i, layer, "pitch", "1"));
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
		row(column, "count", formula("effects", i, layer, "count", "1"));
		anchor(column, i, layer, "effects", "anchor", "entity");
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
		boolean streak = layer.has("streak");
		anchor(column, i, layer, "effects", "from", streak ? "blade_tip" : "blade_base");
		// a hand written one next to a streak stays so it can be cleared
		if (!streak || layer.has("to")) anchor(column, i, layer, "effects", "to", "blade_tip");
		gated(column, i, layer, "streak", "lies", option(i, "lies", layer.get("lies"), LIES, "ucm.editor.effects.lies."));
		row(column, "hand", option(i, "hand", layer.get("hand"), HANDS, "ucm.editor.hand."));
		row(column, "edge", option(i, "edge", layer.get("edge"), EDGES, "ucm.editor.effects.edge."));
		row(column, "color", color(i, "color", layer.get("color"), Component.literal("#ffffff")));
		row(column, "end_color", color(i, "end_color", layer.get("end_color"), Component.translatable("ucm.editor.particles.same")));
		row(column, "alpha", formula("effects", i, layer, "alpha", "0.8"));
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
		row(column, "length", formula("effects", i, layer, "length", "0.06"));
		row(column, "jitter", number(i, layer, "jitter", "0"));
		row(column, "who", option(i, "who", layer.get("who"), WHO, "ucm.editor.effects.who."));
	}

	private void flash(UIElement column, int i, JsonObject layer) {
		row(column, "time", number(i, layer, "time", "0"));
		row(column, "color", color(i, "color", layer.get("color"), Component.literal("#ffffff")));
		row(column, "strength", formula("effects", i, layer, "strength", "1"));
		row(column, "length", number(i, layer, "length", "0.15"));
		row(column, "who", option(i, "who", layer.get("who"), WHO, "ucm.editor.effects.who."));
	}

	private void camera(UIElement column, int i, JsonObject layer) {
		row(column, "time", number(i, layer, "time", "0"));
		row(column, "shake", formula("effects", i, layer, "shake", "0"));
		row(column, "punch", formula("effects", i, layer, "punch", "0"));
		row(column, "fov", formula("effects", i, layer, "fov", "0"));
		row(column, "length", number(i, layer, "length", "0.25"));
		row(column, "who", option(i, "who", layer.get("who"), WHO, "ucm.editor.effects.who."));
	}

	// the first option is the default and isn't written
	UIElement option(int i, String key, @Nullable JsonElement value, List<String> options, String lang) {
		String path = "layers[" + i + "]." + key;
		String current = value == null ? options.getFirst() : value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (!options.contains(current)) return raw(path, value);
		Selector<String> selector = Header.picker(view, options, current, lang,
			picked -> set(i, key, picked.equals(options.getFirst()) ? null : new JsonPrimitive(picked)));
		view.fields.put(path, selector);
		return selector;
	}

	// a point is its name, or an object once it has an offset. a bone is always an object
	void anchor(UIElement column, int i, JsonObject layer, String folder, String key, String unset) {
		String path = "layers[" + i + "]." + key;
		JsonElement value = layer.get(key);
		JsonObject object = value instanceof JsonObject o ? o : null;
		JsonObject bone = object != null && object.get("bone") instanceof JsonPrimitive ? object : null;
		boolean moved = object != null && object.get("point") instanceof JsonPrimitive p && HELD.contains(p.getAsString());
		String current = bone != null ? "bone" : moved ? object.get("point").getAsString()
			: value == null ? unset : value instanceof JsonPrimitive p ? p.getAsString() : "";
		// an empty unset has no default, a missing one starts blank
		if (bone == null && !moved && (value != null || !unset.isEmpty()) && (current.equals("bone") || !ANCHORS.contains(current))) {
			column.addChild(Header.row(folder, key, raw(path, value)));
			return;
		}
		Selector<String> selector = Header.picker(view, ANCHORS, current, "ucm.editor.effects.anchor.", picked -> {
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
		column.addChild(Header.row(folder, key, selector));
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
		boolean open = view.openMaterials.contains(i);
		if (view.editable()) {
			Button fold = new Button().setText("ucm.editor.effects.materials").addPreIcon(open ? Themes.UP : Themes.DOWN);
			// column children stretch otherwise
			fold.layout(l -> l.alignSelf(AlignItems.FLEX_START));
			fold.style(s -> s.tooltips(Component.translatable("ucm.editor.effects.materials.tooltip")));
			fold.setOnClick(e -> {
				view.flush();
				if (!view.openMaterials.remove(i)) view.openMaterials.add(i);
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
			chips.addChild(Header.chip(view, name == null ? Component.literal(ids.get(j)) : name, () -> {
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

	// not view.raw, deleting a picked one inside a list crashes
	UIElement raw(String path, JsonElement value) {
		Label label = BlockView.rawBox(value);
		view.fields.put(path, label);
		return label;
	}

	UIElement look(int i, @Nullable JsonElement value, List<String> looks, String lang, Consumer<String> write) {
		String path = "layers[" + i + "].look";
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (value != null && !looks.contains(current)) return raw(path, value);
		Selector<String> selector = Header.picker(view, looks, current, lang, write);
		view.fields.put(path, selector);
		return selector;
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
		Selector<String> selector = Header.picker(view, options, current, "ucm.editor.effects.source.", picked -> set(i, "source", picked.equals("own") ? null : new JsonPrimitive(picked)));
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

	IdSearch picker(int i, String key, List<ResourceLocation> found, @Nullable JsonElement value) {
		Map<String, Component> known = new LinkedHashMap<>();
		// the field loses its placeholder when the theme applies, so an empty one picks it
		if (value == null) known.put("", Component.translatable("ucm.editor.id.pick"));
		found.forEach(id -> known.put(id.toString(), Component.literal(id.toString())));
		IdSearch search = picker("layers[" + i + "]." + key, IdKind.PARTICLE_SPRITE, known, value, picked -> set(i, key, picked));
		if (value == null) search.setSelected("", false);
		return search;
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
		String path = "layers[" + i + "]." + key;
		formulaBoxes(boxes(column, path, Header.name("effects", key), layer.get(key), XYZ, "0", written -> set(i, key, written)),
			path, Header.label("effects", key));
	}

	// the numbers share one list, it goes away once all boxes are empty. a hand written one has no boxes
	TextField[] boxes(UIElement column, String path, Label label, @Nullable JsonElement value, List<String> parts, String unset, Consumer<JsonArray> write) {
		if (value != null && !(value instanceof JsonArray list && list.size() == parts.size() && list.asList().stream().allMatch(JsonElement::isJsonPrimitive))) {
			column.addChild(line().addChildren(label, raw(path, value)));
			return new TextField[0];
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
		return boxes;
	}

	void formulaBoxes(TextField[] boxes, String path, Component name) {
		for (int j = 0; j < boxes.length; j++) {
			Component title = Component.translatable("ucm.editor.formula.part", name, Component.translatable(XYZ.get(j)));
			boxes[j].getParent().addChild(blocks(boxes[j], path + "[" + j + "]", title, "0"));
		}
	}

	UIElement formula(String folder, int i, JsonObject layer, String key, String empty) {
		UIElement input = number(i, layer, key, empty);
		if (!(input instanceof TextField field)) return input;
		return withBlocks(field, "layers[" + i + "]." + key, Header.label(folder, key), empty);
	}

	private UIElement withBlocks(TextField field, String path, Component title, String empty) {
		field.layout(l -> l.flexGrow(1).flexShrink(1).minWidth(24));
		return Header.together(2, field, blocks(field, path, title, empty));
	}

	UIElement blocks(TextField field, String path, Component title, String empty) {
		return FormulaWindow.beside(view, field, empty, title, EffectFile::readable, EffectFile::refusal).setId(path + ".blocks");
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
			row.addChildren(label, Header.together(2, field, blocks(field, path + "." + name, Component.literal(name),
				fallback == null ? "" : fallback.toString())));
			column.addChild(row);
		}
	}

	private void pass(int i, String name, String typed) {
		JsonObject values = layer(i).get("values") instanceof JsonObject object ? object : new JsonObject();
		if (typed.isEmpty()) values.remove(name);
		else if (typed.equals("true") || typed.equals("false")) values.addProperty(name, typed.equals("true"));
		else values.add(name, BlockView.number(typed));
		set(i, "values", values.isEmpty() ? null : values);
	}

	JsonArray layers() {
		return view.file.listCopy("layers");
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

	private void add(String type) {
		JsonObject layer = new JsonObject();
		layer.addProperty("type", type);
		switch (type) {
			case "sound" -> layer.addProperty("sound", SOUND);
			case "particle" -> layer.addProperty("particle", PARTICLE);
			// a one shot with length 0 shows nothing
			case "trail" -> layer.addProperty("length", 0.35);
			case "world" -> {
				layer.addProperty("look", "ring");
				layer.addProperty("length", 0.5);
			}
			case "text" -> {
				layer.addProperty("text", "Hit!");
				// over the head, the spot is at the feet
				JsonArray above = new JsonArray();
				above.add(0);
				above.add(2);
				above.add(0);
				layer.add("offset", above);
			}
			case "screen", "entity" -> {
				layer.addProperty("look", "tint");
				layer.addProperty("length", 0.5);
			}
		}
		JsonArray layers = layers();
		layers.add(layer);
		// the JSON text can drop layers and leave their flags behind
		view.foldedLayers.remove(layers.size() - 1);
		view.openMaterials.remove(layers.size() - 1);
		write(layers);
	}

	private void move(int from, int to) {
		JsonArray layers = layers();
		JsonElement moved = layers.get(from);
		layers.set(from, layers.get(to));
		layers.set(to, moved);
		swap(view.foldedLayers, from, to);
		swap(view.openMaterials, from, to);
		write(layers);
	}

	private void duplicate(int i) {
		JsonArray layers = layers();
		JsonArray written = new JsonArray();
		for (int j = 0; j < layers.size(); j++) {
			written.add(layers.get(j));
			if (j == i) written.add(layers.get(j).deepCopy());
		}
		spread(view.foldedLayers, i, layers.size());
		spread(view.openMaterials, i, layers.size());
		write(written);
	}

	// the copy starts out folded like the one it came from
	private static void spread(Set<Integer> marked, int copied, int count) {
		for (int j = count - 1; j > copied; j--) {
			if (marked.remove(j)) marked.add(j + 1);
		}
		if (marked.contains(copied)) marked.add(copied + 1);
		else marked.remove(copied + 1);
	}

	private static void swap(Set<Integer> marked, int from, int to) {
		boolean first = marked.remove(from), second = marked.remove(to);
		if (first) marked.add(to);
		if (second) marked.add(from);
	}

	private void remove(int i) {
		JsonArray layers = layers();
		layers.remove(i);
		shift(view.foldedLayers, i, layers.size());
		shift(view.openMaterials, i, layers.size());
		write(layers);
	}

	private static void shift(Set<Integer> marked, int removed, int left) {
		marked.remove(removed);
		for (int j = removed + 1; j <= left; j++) {
			if (marked.remove(j)) marked.add(j - 1);
		}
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
