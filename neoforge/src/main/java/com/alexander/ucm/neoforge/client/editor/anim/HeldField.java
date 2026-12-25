package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;

final class HeldField extends UIElement {
	private static final String LANG = "ucm.animator.rows.";

	record In(String key, boolean keyed, List<String> vector) {
	}

	private final AnimationScreen screen;
	private final RowPanel panel;
	private final String name;
	private final In in;
	private final UIElement plain;
	private final Label label = new Label();
	private final Button holds = new Button(), more = new Button();

	HeldField(AnimationScreen screen, RowPanel panel, String name, In in, UIElement plain) {
		this.screen = screen;
		this.panel = panel;
		this.name = name;
		this.in = in;
		this.plain = plain;
		layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
		plain.layout(l -> l.width(0).flexGrow(1));
		label.setText(LANG + name).textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false);
		label.layout(l -> {
			if (plain instanceof Toggle) l.flex(3);
			else l.width(RowPanel.HELD_NAMES);
		});
		holds.text.setOverflowVisible(false).layout(l -> l.flex(1));
		holds.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.HOVER_ROLL)).setOnClick(e -> {
			if (hasBlock()) editBlock();
			else menu(e);
		});
		holds.layout(l -> l.flex(2).height(14)).setId("holds_" + name);
		more.noText().setOnClick(this::menu).addPreIcon(Timeline.OPEN);
		more.style(s -> s.tooltips(Component.translatable(LANG + "field.tooltip")));
		more.layout(l -> l.width(11).height(11)).setId("menu_" + name);
		addChildren(plain, label, holds, more);
		addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 1 || !more.isActive()) return;
			e.stopPropagation();
			menu(e);
		});
	}

	private void menu(UIEvent e) {
		screen.play(false);
		screen.timeline.open(new KeyMenu(screen).field(this), e);
	}

	@Nullable
	private JsonElement written() {
		Rows rows = screen.rows.get();
		Rows.Spot spot = screen.rows.picked().spot();
		JsonElement all = in.keyed ? rows.keys().written(spot, screen.time(), in.key) : rows.get(spot, in.key);
		if (in.vector.isEmpty()) return all;
		return all instanceof JsonArray list && list.size() == in.vector.size() ? list.get(in.vector.indexOf(name)) : null;
	}

	boolean isHeld() {
		return PlayRows.worksOut(written());
	}

	boolean hasBlock() {
		return isHeld() && written() instanceof JsonObject;
	}

	String kind() {
		return plain instanceof Toggle ? "switch" : "number";
	}

	private ValueType type() {
		return plain instanceof Toggle ? ValueType.BOOLEAN : ValueType.NUMBER;
	}

	List<String> values() {
		return screen.rows.variables().entrySet().stream().filter(value -> value.getValue() == type()).map(value -> "$" + value.getKey()).toList();
	}

	void use(String value) {
		set(new JsonPrimitive(value));
	}

	void editBlock() {
		screen.play(false);
		screen.rows.editBlock(Component.translatable(LANG + name), type(), isHeld() ? written() : shown(), this::set);
	}

	void back() {
		set(shown());
	}

	private JsonPrimitive shown() {
		return plain instanceof Toggle toggle ? new JsonPrimitive(toggle.isOn()) : Clip.number(((NumberRow) plain).shown(), 3);
	}

	private void set(JsonElement value) {
		screen.rows.get().endDrag();
		if (in.keyed) panel.overwrite(in.key, (rows, spot) -> whole(rows.keys().written(spot, screen.time(), in.key), value));
		else panel.edit((rows, spot) -> rows.set(spot, in.key, whole(rows.get(spot, in.key), value)));
	}

	private JsonElement whole(@Nullable JsonElement was, JsonElement value) {
		if (in.vector.isEmpty()) return value;
		JsonArray list = Rows.keep(was, panel.numbers(in.vector)).getAsJsonArray();
		list.set(in.vector.indexOf(name), value);
		return list;
	}

	void refresh() {
		boolean held = isHeld();
		plain.setDisplay(!held);
		label.setDisplay(held);
		holds.setDisplay(held);
		Rows.Spot spot = screen.rows.picked().spot();
		more.setActive(!in.keyed || screen.rows.get().keys().canChange(spot, screen.time()));
		if (!held) return;
		Component what = held(written());
		holds.setText(what);
		holds.style(s -> s.tooltips(what, Component.translatable(LANG + "field.held").withStyle(ChatFormatting.GRAY)));
	}

	private static Component held(JsonElement written) {
		if (!(written instanceof JsonObject block)) return Component.literal(written.getAsString()).withColor(EditorTheme.current().syntax.variable());
		ResourceLocation type = block.get("type") instanceof JsonPrimitive p ? Parser.id(p.getAsString()) : null;
		if (type == null) return Component.literal(block.get("type").toString());
		String key = "ucm.node." + type.getNamespace() + "." + type.getPath();
		return Component.translatableWithFallback(key + ".short", Component.translatableWithFallback(key, type.toString()).getString());
	}
}
