package com.alexander.ucm.neoforge.client.editor.anim;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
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

	static Dialog shortcuts(int height) {
		Dialog dialog = new Dialog();
		dialog.setTitle("ucm.animator.shortcuts");
		dialog.overlay.layout(l -> l.width(280));
		ScrollerView list = new ScrollerView();
		list.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		key(list, "Space", "play");
		key(list, "Home", "start");
		key(list, "End", "end");
		key(list, "Left", "step_back");
		key(list, "Right", "step_forward");
		key(list, "Ctrl+Left", "previous_key");
		key(list, "Ctrl+Right", "next_key");
		key(list, "K", "key_pose");
		key(list, "Ctrl+A", "select_all");
		key(list, "Ctrl+C", "copy");
		key(list, "Ctrl+X", "cut");
		key(list, "Ctrl+V", "paste");
		key(list, "Ctrl+D", "duplicate");
		key(list, "Delete", "delete");
		key(list, "Ctrl+Z", "undo");
		key(list, "Ctrl+Y", "redo");
		key(list, "Ctrl+Shift+Z", "redo");
		key(list, "Ctrl+S", "save");
		key(list, "Ctrl+F", "find");
		key(list, "Page Up", "previous_animation");
		key(list, "Page Down", "next_animation");
		key(list, "V", "view");
		key(list, "B", "both_views");
		// leaves room for the title and the button on a small screen
		list.layout(l -> l.widthPercent(100).height(Math.min(list.viewContainer.getChildren().size() * 13 + 8, height - 70)));
		dialog.addContent(list);
		dialog.addButton(new Button().setText("ucm.editor.close").setOnClick(e -> dialog.close()).setId("shortcuts_close"));
		dialog.setId("shortcuts_dialog");
		return dialog;
	}

	private static void key(ScrollerView list, String keys, String action) {
		Label name = new Label();
		name.setText(Component.literal(keys)).layout(l -> l.width(72));
		UIElement does = text(Component.translatable("ucm.animator.shortcuts." + action)).layout(l -> l.flex(1).flexShrink(1));
		list.addScrollViewChild(AnimationScreen.row().layout(l -> l.paddingBottom(3)).addChildren(name, does));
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
