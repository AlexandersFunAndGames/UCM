package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.List;

final class ValuesDialog extends Dialog {
	private static final String LANG = "ucm.animator.rows.values";
	private static final int LINE = 16, NAMES = 90;

	private final AnimationScreen screen;
	private final ScrollerView lines = new ScrollerView();
	private final TextField name = new TextField();
	private final Selector<String> kind = new Dropdown<>();
	private final Label refused = message();
	@Nullable
	private Rows shown;
	private String typed = "";

	ValuesDialog(AnimationScreen screen, UIElement button) {
		this.screen = screen;
		overlay.layout(l -> l.width(260));
		titleBar.addChild(new Label().setText(LANG).layout(l -> l.flex(1)));
		lines.addClass("ucm_values");
		lines.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		lines.viewPort.layout(l -> l.paddingAll(0));

		name.textFieldStyle(s -> s.placeholder(Component.translatable(LANG + ".name")));
		name.setTextResponder(text -> refused.setText(Component.empty()));
		name.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode == GLFW.GLFW_KEY_ENTER) add();
		});
		kind.setCandidates(List.of("number", "switch", "text")).setSelected("number", false);
		kind.setCandidateUIProvider(each -> new Label().setText(LANG + ".kind." + (each == null ? "number" : each)));
		Button add = new Button().setText(LANG + ".add").setOnClick(e -> add());
		name.style(s -> s.tooltips(Component.translatable(LANG + ".name.tooltip")));
		kind.style(s -> s.tooltips(Component.translatable(LANG + ".kind.tooltip")));
		add.style(s -> s.tooltips(Component.translatable(LANG + ".add.tooltip")));
		UIElement adding = AnimationScreen.row().addChildren(name.layout(l -> l.flex(1).height(LINE)).setId("value_name"),
			kind.layout(l -> l.width(66)).setId("value_kind"), add.setId("value_add"));
		addContent(Themes.wrapped(Component.translatable(LANG + ".tooltip"))).addContent(lines).addContent(adding).addContent(refused);
		addButton(new Button().setText("ucm.editor.done").setOnClick(e -> close()).setId("values_done"));
		// the dropdown list opens outside the dialog
		addExternalElement(kind.dialog);
		setOnClose(kind::hide);
		// its button closes it again, like the ones with menus
		addEventListener(UIEvents.CLICK, e -> {
			if (e.button == 0 && !overlay.isSelfOrChildHover() && button.isMouseOver(e.x, e.y)) close();
		});
		setId("values");
		rebuild();
		refused.setText(serverError("values"));
	}

	private static Label message() {
		Label label = Themes.wrapped(Component.empty());
		label.textStyle(s -> s.textColor(0xFF000000 | EditorTheme.current().errorText()).textShadow(false));
		return label;
	}

	private Component serverError(String path) {
		return screen.rows.others().stream().filter(error -> error.path().equals(path)).findFirst()
			.map(LoadError::message).<Component>map(Component::literal).orElse(Component.empty());
	}

	private void rebuild() {
		shown = screen.rows.get();
		lines.clearAllScrollViewChildren();
		if (shown == null) return;
		shown.values().forEach((name, value) -> lines.addScrollViewChild(line(name, value)));
		if (shown.values().isEmpty()) lines.addScrollViewChild(new Label().setText(LANG + ".none"));
		long wrong = shown.values().keySet().stream().filter(name -> !serverError("values." + name).getString().isEmpty()).count();
		lines.layout(l -> l.widthPercent(100).height(Math.min(Math.max(1, shown.values().size()) * (LINE + 3) + wrong * 20 + 8, 130)));
	}

	private UIElement line(String name, JsonElement value) {
		Label label = new Label(), wrong = message();
		label.setText(Component.literal("$" + name)).layout(l -> l.width(NAMES));
		label.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false);
		label.style(s -> s.tooltips(Component.translatable(LANG + ".tooltip.play")));
		wrong.setText(serverError("values." + name));
		UIElement field = field(name, value, wrong);
		field.layout(l -> l.flex(1).height(LINE)).style(s -> s.tooltips(Component.translatable(LANG + ".start"))).setId("value_" + name);
		Button remove = new Button().noText().addPreIcon(Themes.REMOVE);
		remove.setOnClick(e -> {
			if (shown == screen.rows.get()) screen.rows.changed(() -> shown.removeValue(name));
			rebuild();
		});
		remove.layout(l -> l.width(14)).style(s -> s.tooltips(Component.translatable(LANG + ".remove"))).setId("remove_" + name);
		return new UIElement().layout(l -> l.widthPercent(100).paddingBottom(3))
			.addChildren(AnimationScreen.row().addChildren(label, field, remove), wrong);
	}

	private UIElement field(String name, JsonElement value, Label wrong) {
		if (!(value instanceof JsonPrimitive p))
			return new Label().setText(Component.literal(value.toString())).textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false);
		if (p.isBoolean())
			return new Toggle().setText(LANG + ".on").setOn(p.getAsBoolean(), false).setOnToggleChanged(on -> set(name, new JsonPrimitive(on), wrong));
		TextField field = new TextField();
		if (p.isString())
			return field.setAnyString().setText(p.getAsString(), false).setTextResponder(text -> set(name, new JsonPrimitive(text), wrong));
		field.setNumbersOnlyDouble(-Double.MAX_VALUE, Double.MAX_VALUE).setWheelDur(6, 0.1F).setText(p.getAsString(), false);
		return field.setTextResponder(text -> {
			// clicking the field alone rewrites 30 as 30.0
			BigDecimal number = new BigDecimal(text);
			if (shown.values().get(name) instanceof JsonPrimitive old && old.getAsBigDecimal().compareTo(number) == 0) return;
			set(name, new JsonPrimitive(new BigDecimal(number.stripTrailingZeros().toPlainString())), wrong);
		});
	}

	private void set(String name, JsonPrimitive value, Label wrong) {
		if (shown == null || shown != screen.rows.get()) return;
		if (!name.equals(typed)) shown.endDrag();
		typed = name;
		shown.startDrag();
		wrong.setText(screen.rows.value(name, value));
	}

	private void add() {
		if (shown == null || shown != screen.rows.get()) return;
		String made = name.getText();
		if (shown.values().containsKey(made)) {
			refused.setText(Component.translatable(LANG + ".taken", made));
			return;
		}
		shown.endDrag();
		Component why = screen.rows.value(made, switch (kind.getValue()) {
			case "switch" -> new JsonPrimitive(false);
			case "text" -> new JsonPrimitive("");
			default -> new JsonPrimitive(0);
		});
		if (shown.values().containsKey(made)) {
			name.setText("", false);
			rebuild();
		}
		refused.setText(why);
	}

	@Override
	public void screenTick() {
		super.screenTick();
		if (screen.rows.get() != shown) rebuild();
	}
}
