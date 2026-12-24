package com.alexander.ucm.neoforge.client.editor.anim;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Function;

final class Dialogs {
	static Dialog unsaved(List<String> names, Runnable save, Runnable discard) {
		Dialog dialog = new Dialog();
		dialog.titleBar.setDisplay(false);
		dialog.addContent(text(Component.translatable("ucm.animator.close.unsaved", String.join(", ", names))));
		dialog.addButton(new Button().setText("ucm.animator.save_all").setOnClick(e -> {
			dialog.close();
			save.run();
		}));
		dialog.addButton(new Button().setText("ucm.editor.discard.confirm").setOnClick(e -> discard.run()));
		dialog.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> dialog.close()));
		return dialog;
	}

	static Dialog name(AnimationScreen screen, Component title, String start, Function<String, Component> make) {
		return name(screen, title, start, make, text(Component.empty()));
	}

	static Dialog name(AnimationScreen screen, Component title, String start, Function<String, Component> make, Label refused, UIElement... more) {
		Dialog dialog = new Dialog();
		dialog.titleBar.setDisplay(false);
		TextField name = new TextField();
		name.setText(start, false);
		name.layout(l -> l.widthPercent(100).height(16));
		name.setTextResponder(typed -> refused.setText(Component.empty()));
		Runnable done = () -> {
			Component why = make.apply(name.getText());
			if (why == null) dialog.close();
			else refused.setText(why);
		};
		name.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode == GLFW.GLFW_KEY_ENTER) done.run();
		});
		dialog.addContent(text(title)).addContent(name);
		for (UIElement element : more) dialog.addContent(element);
		dialog.addContent(refused);
		dialog.addButton(new Button().setText("ucm.animator.new.create").setOnClick(e -> done.run()));
		dialog.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> dialog.close()));
		screen.show(dialog);
		name.focus();
		return dialog;
	}

	static Dialog notes(List<Component> notes) {
		Dialog dialog = new Dialog();
		dialog.setTitle("ucm.import.notes");
		ScrollerView list = new ScrollerView();
		list.layout(l -> l.widthPercent(100).height(Math.min(notes.size() * 20 + 8, 100)));
		for (Component note : notes) list.addScrollViewChild(text(note));
		dialog.addContent(list);
		dialog.addButton(new Button().setText("ucm.editor.auto_scale.ok").setOnClick(e -> dialog.close()));
		return dialog;
	}

	static Label text(Component text) {
		Label label = new Label();
		label.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		label.setText(text).layout(l -> l.widthPercent(100));
		return label;
	}

	private Dialogs() {
	}
}
