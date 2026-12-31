package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.script.IdKind;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

class WorldRows {
	private static final List<String> LOOKS = Stream.of(EffectFile.World.Look.values()).map(look -> look.name().toLowerCase(Locale.ROOT)).toList();
	private static final List<String> FACINGS = List.of("surface", "camera");
	private static final List<String> ENDS = List.of("self", "source");
	private static final List<String> TURNS = List.of("random", "swing", "angle");
	private static final String DECALS = "textures/decals/";

	static void add(EffectForm form, UIElement column, int i, JsonObject layer) {
		EffectFile.World.Look kind = kind(layer);
		boolean beam = kind == EffectFile.World.Look.BEAM;
		column.addChild(Header.row("effects", "time", form.number(i, layer, "time", "0")));
		row(column, "look", look(form, i, layer.get("look")));
		form.anchor(column, i, layer, "effects.world", "anchor", "entity");
		row(column, "hand", form.option(i, "hand", layer.get("hand"), EffectForm.HANDS, "ucm.editor.hand."));
		form.formulaBoxes(PhotonRows.three(form, column, i, layer, "effects.world", "offset"), "layers[" + i + "].offset",
			Header.label("effects.world", "offset"));
		if (beam) {
			form.anchor(column, i, layer, "effects.world.beam", "to", "");
			row(column, "to_on", form.option(i, "to_on", layer.get("to_on"), ENDS, "ucm.editor.effects.who."));
		}
		row(column, "strength", form.formula("effects.world", i, layer, "strength", "1"));
		if (shows(kind, layer, "fade_in")) row(column, "fade_in", form.number(i, layer, "fade_in", "0"));
		row(column, "length", form.number(i, layer, "length", "0"));
		// debris only lands, but a hand written one can still be cleared
		if (kind != EffectFile.World.Look.DEBRIS || layer.has("fade_out")) row(column, "fade_out", form.number(i, layer, "fade_out", "0.3"));
		if (shows(kind, layer, "color")) row(column, "color", form.color(i, "color", layer.get("color"), Component.literal("#ffffff")));
		if (shows(kind, layer, "blend")) row(column, "blend", form.option(i, "blend", layer.get("blend"), EffectForm.BLENDS.reversed(), "ucm.editor.effects.blend."));
		boolean slash = kind == EffectFile.World.Look.SLASH;
		if (shows(kind, layer, "glow")) row(column, "glow", form.flag(i, layer, "glow", slash));
		if (shows(kind, layer, "texture")) {
			row(column, "texture", kind == EffectFile.World.Look.DECAL ? decal(form, i, layer.get("texture"))
				: form.texture(i, layer.get("texture"), Component.translatable("ucm.editor.effects.plain_color"), IdSearch.known(IdKind.PARTICLE_SPRITE)));
		}
		if (shows(kind, layer, "from")) row(column, "from", form.number(i, layer, "from", "0"));
		// a beam has it higher up, as an anchor
		if (!beam && shows(kind, layer, "to")) row(column, "to", form.number(i, layer, "to", "4"));
		if (shows(kind, layer, "width")) row(column, "width", form.number(i, layer, "width", beam ? "0.1" : slash ? "0.15" : "0.5"));
		if (shows(kind, layer, "facing")) row(column, "facing", form.option(i, "facing", layer.get("facing"), FACINGS, "ucm.editor.effects.world.facing."));
		if (shows(kind, layer, "radius")) row(column, "radius", form.number(i, layer, "radius", kind == EffectFile.World.Look.DEBRIS ? "3" : "2"));
		if (shows(kind, layer, "size")) row(column, "size", form.number(i, layer, "size", "1"));
		if (shows(kind, layer, "turn")) row(column, "turn", turn(form, i, layer.get("turn")));
		if (shows(kind, layer, "count")) row(column, "count", form.number(i, layer, "count", "1"));
		if (shows(kind, layer, "height")) row(column, "height", form.number(i, layer, "height", "0.5"));
		if (shows(kind, layer, "scroll")) row(column, "scroll", form.number(i, layer, "scroll", "0"));
		if (shows(kind, layer, "jagged")) row(column, "jagged", form.number(i, layer, "jagged", "0"));
		if (shows(kind, layer, "every")) row(column, "every", form.number(i, layer, "every", "0.05"));
	}

	// a hand written one the look can't take stays visible so it can be cleared
	private static boolean shows(EffectFile.World.Look kind, JsonObject layer, String key) {
		return kind.takes(key) || layer.has(key);
	}

	private static EffectFile.World.Look kind(JsonObject layer) {
		int at = layer.get("look") instanceof JsonPrimitive p ? LOOKS.indexOf(p.getAsString()) : -1;
		return at < 0 ? EffectFile.World.Look.RING : EffectFile.World.Look.values()[at];
	}

	private static void row(UIElement column, String key, UIElement input) {
		column.addChild(Header.row("effects.world", key, input));
	}

	private static UIElement look(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].look";
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (value != null && !LOOKS.contains(current)) return form.raw(path, value);
		Selector<String> selector = Header.picker(form.view, LOOKS, current, "ucm.editor.effects.world.look.", picked -> pickLook(form, i, picked));
		form.view.fields.put(path, selector);
		return selector;
	}

	// keys the new look doesn't take are load errors, one write so undo takes back all of it
	private static void pickLook(EffectForm form, int i, String look) {
		JsonArray layers = form.layers();
		JsonObject layer = layers.get(i).getAsJsonObject();
		EffectFile.World.Look before = kind(layer), kind = EffectFile.World.Look.values()[LOOKS.indexOf(look)];
		layer.addProperty("look", look);
		layer.keySet().removeIf(key -> !kind.takes(key) && EffectFile.World.Look.ALL_KEYS.contains(key));
		if (kind == EffectFile.World.Look.DEBRIS) layer.remove("fade_out");
		// these two mean something else on a beam, and a decal has its own pictures
		if ((before == EffectFile.World.Look.BEAM) != (kind == EffectFile.World.Look.BEAM)) {
			layer.remove("to");
			layer.remove("width");
		}
		if ((before == EffectFile.World.Look.DECAL) != (kind == EffectFile.World.Look.DECAL)) layer.remove("texture");
		if (kind == EffectFile.World.Look.BEAM && !layer.has("to")) layer.addProperty("to", "contact");
		if (kind == EffectFile.World.Look.DECAL && !layer.has("texture")) {
			decals().stream().findFirst().ifPresent(id -> layer.addProperty("texture", id.toString()));
		}
		form.write(layers);
	}

	private static List<ResourceLocation> decals() {
		return Minecraft.getInstance().getResourceManager().listResources("textures/decals", file -> file.getPath().endsWith(".png")).keySet().stream()
			.map(file -> file.withPath(path -> path.substring(DECALS.length(), path.length() - ".png".length())))
			.sorted().toList();
	}

	private static UIElement decal(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].texture";
		if (value != null && !(value instanceof JsonPrimitive)) return form.raw(path, value);
		List<ResourceLocation> found = decals();
		Map<String, Component> known = new LinkedHashMap<>();
		// the field loses its placeholder when the theme applies, so an empty one picks it
		if (value == null) known.put("", Component.translatable("ucm.editor.id.pick"));
		found.forEach(id -> known.put(id.toString(), Component.literal(id.toString())));
		IdSearch search = form.picker(path, IdKind.PARTICLE_SPRITE, known, value, picked -> form.set(i, "texture", picked));
		if (value == null) search.setSelected("", false);
		if (!found.isEmpty()) return search;
		return new UIElement().layout(l -> l.gapAll(2))
			.addChildren(search, TagForm.note(Component.translatable("ucm.editor.effects.world.no_decals")));
	}

	// random isn't written, an angle is a plain number
	private static UIElement turn(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].turn";
		boolean angle = value instanceof JsonPrimitive p && p.isNumber();
		String current = value == null ? "random" : angle ? "angle" : value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (!TURNS.contains(current)) return form.raw(path, value);
		Selector<String> selector = Header.picker(form.view, TURNS, current, "ucm.editor.effects.world.turn.", picked -> {
			form.set(i, "turn", picked.equals("random") ? null : picked.equals("swing") ? new JsonPrimitive(picked) : new JsonPrimitive(0));
			form.view.edited(true);
		});
		form.view.fields.put(path, selector);
		if (!angle) return selector;
		selector.layout(l -> l.width(80));
		TextField degrees = form.box(path + ".degrees", value, "0",
			typed -> form.set(i, "turn", typed.isEmpty() ? new JsonPrimitive(0) : BlockView.number(typed)));
		degrees.layout(l -> l.width(40).flexShrink(1).minWidth(24));
		return Header.together(4, selector, degrees);
	}
}
