package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.neoforge.client.ClientEffects;
import com.alexander.ucm.neoforge.client.editor.IdSearch;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class EffectFields {
	private static final String LANG = "ucm.animator.rows.";

	final UIElement picker = new UIElement(), values = new UIElement();
	private final AnimationScreen screen;
	private final RowPanel panel;
	private Map<String, Component> offered;
	private IdSearch search;
	private List<Object> built = List.of();
	private final Map<String, TextField> boxes = new HashMap<>();
	private final Map<String, Button> blocks = new HashMap<>(), removes = new HashMap<>();

	EffectFields(AnimationScreen screen, RowPanel panel) {
		this.screen = screen;
		this.panel = panel;
		values.layout(l -> l.widthPercent(100).gapAll(3));
	}

	// false when there's nothing to pass
	boolean refresh(Rows rows, Rows.Row row) {
		pick(row.name());
		JsonElement written = rows.get(row.spot(), "values");
		// left alone, the error shows above
		if (written != null && !written.isJsonObject()) return false;
		JsonObject passed = written == null ? new JsonObject() : written.getAsJsonObject();
		ResourceLocation id = row.name().isEmpty() ? null : Parser.id(row.name(), rows.file().getNamespace());
		EffectFile file = id == null ? null : ClientEffects.loaded().get(id);
		Map<String, Object> defaults = file == null ? Map.of() : file.values().defaults();
		Set<String> names = new LinkedHashSet<>(defaults.keySet());
		names.addAll(passed.keySet());
		List<Object> wanted = List.of(List.copyOf(names), defaults);
		if (!wanted.equals(built)) {
			built = wanted;
			build(names, defaults);
		}
		// contact values are fixed numbers, no block editor for those
		boolean editable = row.spot().kind() == Rows.Kind.EFFECTS;
		names.forEach(name -> show(name, passed.get(name), editable));
		return !names.isEmpty();
	}

	private void pick(String id) {
		Map<String, Component> known = IdSearch.known(IdKind.CUSTOM_EFFECT);
		// files came or went
		if (known != offered) {
			offered = known;
			search = IdSearch.of(IdKind.CUSTOM_EFFECT, known, Component.translatable("ucm.editor.id.pick"));
			search.setOnValueChanged(picked -> {
				if (screen.rows.picked() == null) return;
				if (picked.isEmpty()) panel.refresh();
				else panel.write("effect", new JsonPrimitive(picked));
			});
			search.layout(l -> l.widthPercent(100));
			picker.clearAllChildren();
			picker.addChild(search);
		}
		search.setSelected(id.isEmpty() ? null : id, false);
	}

	private void build(Set<String> names, Map<String, Object> defaults) {
		boxes.clear();
		blocks.clear();
		removes.clear();
		values.clearAllChildren();
		values.addChild(new Label().setText(LANG + "passed"));
		for (String name : names) {
			Label label = new Label();
			Themes.roll(label).setText(Component.literal(name));
			label.layout(l -> l.width(RowPanel.HELD_NAMES));
			UIElement line = RowPanel.line();
			line.addChild(label);
			TextField box = new TextField();
			box.setAnyString();
			box.layout(l -> l.flex(1).minWidth(0)).setId("value_" + name);
			boxes.put(name, box);
			line.addChild(box);
			if (defaults.containsKey(name)) {
				Object fallback = defaults.get(name);
				String shown = fallback instanceof Number n ? Clip.number(n.floatValue(), 4).getAsString() : fallback.toString();
				box.textFieldStyle(s -> s.placeholder(Component.literal(shown)));
				box.setTextResponder(typed -> {
					if (screen.rows.picked() == null) return;
					panel.typing("values." + name);
					put(name, typed(typed.trim()));
				});
				Button block = new Button();
				Themes.roll(block);
				block.setOnClick(e -> edit(name));
				block.layout(l -> l.flex(1).height(14)).setId("value_block_" + name);
				blocks.put(name, block);
				line.addChild(block);
			} else box.setActive(false);
			Button remove = new Button();
			remove.setText(LANG + "passed.remove").setOnClick(e -> set(name, null)).setId("value_remove_" + name);
			removes.put(name, remove);
			line.addChild(remove);
			values.addChild(line);
		}
	}

	private void show(String name, @Nullable JsonElement value, boolean editable) {
		TextField box = boxes.get(name);
		Button button = blocks.get(name);
		boolean block = button != null && editable && PlayRows.isBlock(value);
		if (button != null) {
			button.setDisplay(block);
			if (block) button.setText(HeldField.held(value));
			// the box already clears everything else
			removes.get(name).setDisplay(block);
		}
		box.setDisplay(!block);
		if (!box.isFocused()) box.setText(value == null ? "" : value.isJsonPrimitive() ? value.getAsString() : value.toString(), false);
	}

	@Nullable
	private static JsonElement typed(String text) {
		if (text.isEmpty()) return null;
		if (text.equals("true") || text.equals("false")) return new JsonPrimitive(text.equals("true"));
		return Animations.isNumber(text) ? Clip.number(Float.parseFloat(text), 4) : new JsonPrimitive(text);
	}

	private void edit(String name) {
		screen.play(false);
		JsonElement now = screen.rows.get().get(screen.rows.picked().spot(), "values").getAsJsonObject().get(name);
		screen.rows.editBlock(Component.literal(name), ValueType.NUMBER, now, written -> set(name, written));
	}

	private void set(String name, @Nullable JsonElement value) {
		// its own undo step, not part of the typing before
		screen.rows.get().endDrag();
		put(name, value);
	}

	private void put(String name, @Nullable JsonElement value) {
		panel.edit((rows, spot) -> {
			JsonObject row = rows.copy(spot);
			JsonObject passed = row.get("values") instanceof JsonObject object ? object : new JsonObject();
			if (value == null) passed.remove(name);
			else passed.add(name, value);
			rows.set(spot, "values", passed.isEmpty() ? null : passed);
		});
	}
}
