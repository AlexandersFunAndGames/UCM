package com.alexander.ucm.neoforge.client.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;

class TextRows {
	private static final List<String> SEEN_BY = List.of("everyone", "self", "source", "both");

	static void add(EffectForm form, UIElement column, int i, JsonObject layer) {
		column.addChild(Header.row("effects", "time", form.number(i, layer, "time", "0")));
		row(column, "text", text(form, i, layer.get("text")));
		row(column, "number", form.formula("effects.text", i, layer, "number", ""));
		row(column, "decimals", form.number(i, layer, "decimals", "0"));
		row(column, "color", form.color(i, "color", layer.get("color"), Component.literal("#ffffff")));
		row(column, "size", form.number(i, layer, "size", "0.3"));
		form.anchor(column, i, layer, "effects.text", "anchor", "entity");
		row(column, "hand", form.option(i, "hand", layer.get("hand"), EffectForm.HANDS, "ucm.editor.hand."));
		form.formulaBoxes(PhotonRows.three(form, column, i, layer, "effects.text", "offset"), "layers[" + i + "].offset",
			Header.label("effects.text", "offset"));
		row(column, "rise", form.number(i, layer, "rise", "0.6"));
		row(column, "spread", form.number(i, layer, "spread", "0.2"));
		row(column, "pop", form.flag(i, layer, "pop", true));
		row(column, "length", form.number(i, layer, "length", "0.8"));
		row(column, "fade_out", form.number(i, layer, "fade_out", "0.3"));
		row(column, "through_walls", form.flag(i, layer, "through_walls", false));
		row(column, "shadow", form.flag(i, layer, "shadow", true));
		row(column, "seen_by", form.option(i, "seen_by", layer.get("seen_by"), SEEN_BY, "ucm.editor.effects.who."));
	}

	private static void row(UIElement column, String key, UIElement input) {
		column.addChild(Header.row("effects.text", key, input));
	}

	private static UIElement text(EffectForm form, int i, @Nullable JsonElement value) {
		String path = "layers[" + i + "].text";
		if (value != null && !value.isJsonPrimitive()) return form.raw(path, value);
		return form.box(path, value, "", typed -> form.set(i, "text", typed.isEmpty() ? null : new JsonPrimitive(typed)));
	}
}
