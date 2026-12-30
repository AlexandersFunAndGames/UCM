package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.client.PhotonCompat;
import com.alexander.ucm.script.IdKind;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class PhotonRows {
	// auto isn't written, what it does depends on the anchor
	private static final List<String> TURNS = List.of("auto", "none", "entity", "look", "swing", "blade");

	static void add(EffectForm form, UIElement column, int i, JsonObject layer) {
		row(column, "effects", "time", form.number(i, layer, "time", "0"));
		row(column, "fx", fx(form, i, layer.get("fx")));
		form.anchor(column, i, layer, "effects", "anchor", "entity");
		row(column, "hand", form.option(i, "hand", layer.get("hand"), EffectForm.HANDS, "ucm.editor.hand."));
		form.formulaBoxes(three(form, column, i, layer, "effects.photon", "offset"), "layers[" + i + "].offset", Header.label("effects.photon", "offset"));
		three(form, column, i, layer, "effects.photon", "rotation");
		row(column, "scale", form.formula("effects.photon", i, layer, "scale", "1"));
		row(column, "speed", form.formula("effects.photon", i, layer, "speed", "1"));
		row(column, "follow", form.flag(i, layer, "follow", true));
		row(column, "turn", form.option(i, "turn", layer.get("turn"), TURNS, "ucm.editor.effects.turn."));
		row(column, "length", form.number(i, layer, "length", "0"));
	}

	private static UIElement fx(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].fx";
		if (value != null && !(value instanceof JsonPrimitive)) return form.raw(path, value);
		if (!ModList.get().isLoaded("photon")) {
			UIElement typed = form.box(path, value, "mypack:fire_burst",
				id -> form.set(i, "fx", id.isEmpty() ? null : new JsonPrimitive(id)));
			return new UIElement().layout(l -> l.gapAll(2))
				.addChildren(typed, TagForm.note(Component.translatable("ucm.editor.effects.photon.missing")));
		}
		Map<String, Component> known = new LinkedHashMap<>();
		// the field loses its placeholder when the theme applies, so an empty one picks it
		if (value == null) known.put("", Component.translatable("ucm.editor.id.pick"));
		PhotonCompat.ids().forEach(id -> known.put(id.toString(), Component.literal(id.toString())));
		IdSearch search = form.picker(path, IdKind.PARTICLE_SPRITE, known, value, picked -> form.set(i, "fx", picked));
		if (value == null) search.setSelected("", false);
		return search;
	}

	// all zero writes nothing
	static TextField[] three(EffectForm form, UIElement column, int i, JsonObject layer, String folder, String key) {
		return form.boxes(column, "layers[" + i + "]." + key, Header.name(folder, key), layer.get(key), EffectForm.XYZ, "0", written -> {
			boolean zero = written == null || written.asList().stream().allMatch(EffectForm::zero);
			form.set(i, key, zero ? null : written);
		});
	}

	private static void row(UIElement column, String key, UIElement input) {
		row(column, "effects.photon", key, input);
	}

	private static void row(UIElement column, String folder, String key, UIElement input) {
		column.addChild(Header.row(folder, key, input));
	}
}
