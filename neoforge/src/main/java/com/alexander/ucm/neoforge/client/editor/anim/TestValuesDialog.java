package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

final class TestValuesDialog extends Dialog {
	private static final String LANG = "ucm.animator.test_values";
	private static final int LINE = 16, NAMES = 130;

	private final AnimationScreen screen;
	private final List<Selector<String>> choices = new ArrayList<>();

	TestValuesDialog(AnimationScreen screen) {
		this.screen = screen;
		overlay.layout(l -> l.width(260));
		titleBar.addChild(new Label().setText(LANG).layout(l -> l.flex(1)));
		ScrollerView lines = new ScrollerView();
		lines.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		lines.viewPort.layout(l -> l.paddingAll(0));

		// the timeline drives the two times
		List<String> queries = screen.animation().queries().stream()
			.filter(name -> !name.equals("anim_time") && !name.equals("delta_time")).sorted().toList();
		for (String name : queries) lines.addScrollViewChild(line(name));
		lines.layout(l -> l.widthPercent(100).height(Math.min(queries.size() * (LINE + 3) + 8, 130)));
		addContent(Themes.wrapped(Component.translatable(LANG + (queries.isEmpty() ? ".none" : ".hint"))));
		if (!queries.isEmpty()) addContent(lines);
		addButton(new Button().setText("ucm.editor.done").setOnClick(e -> close()).setId("test_done"));
		setOnClose(() -> choices.forEach(Selector::hide));
		setId("test_values_dialog");
	}

	private UIElement line(String name) {
		Label label = new Label();
		label.setText(Component.literal("q." + name)).layout(l -> l.width(NAMES));
		label.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false);
		boolean flag = Molang.isBuiltIn(name) ? name.startsWith("is_") || name.startsWith("has_")
			: Molang.isQuery(name, screen.clip().file().getNamespace(), ClientAnimations::isFlag);
		UIElement input = flag ? choice(name) : number(name);
		input.layout(l -> l.flex(1).height(LINE)).setId("test_" + name);
		return AnimationScreen.row().layout(l -> l.paddingBottom(3)).addChildren(label, input);
	}

	private UIElement choice(String name) {
		Selector<String> choice = new Dropdown<>();
		Float now = screen.drafts.tests.get(name);
		choice.setCandidates(List.of("auto", "on", "off")).setSelected(now == null ? "auto" : now == 0 ? "off" : "on", false);
		choice.setCandidateUIProvider(each -> new Label().setText(LANG + "." + (each == null ? "auto" : each)));
		choice.setOnValueChanged(picked -> set(name, picked.equals("auto") ? null : picked.equals("on") ? 1F : 0F));
		// the dropdown list opens outside the dialog
		addExternalElement(choice.dialog);
		choices.add(choice);
		return choice;
	}

	private UIElement number(String name) {
		TextField field = new TextField();
		Float now = screen.drafts.tests.get(name);
		field.setAnyString().setTextValidator(text -> text.isBlank() || Animations.isNumber(text));
		field.textFieldStyle(s -> s.placeholder(Component.translatable(LANG + ".real")));
		field.setText(now == null ? "" : Clip.text(now), false);
		field.setTextResponder(text -> set(name, text.isBlank() ? null : Float.parseFloat(text.trim())));
		return field;
	}

	private void set(String name, @Nullable Float value) {
		if (value == null) screen.drafts.tests.remove(name);
		else screen.drafts.tests.put(name, value);
		screen.refreshNumbers();
	}
}
