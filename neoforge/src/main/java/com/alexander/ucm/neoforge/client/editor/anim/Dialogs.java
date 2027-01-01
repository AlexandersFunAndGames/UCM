package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.client.editor.Asks;
import com.alexander.ucm.neoforge.client.editor.FittedScreen;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Function;

final class Dialogs {
	static Dialog unsaved(List<String> names, Runnable save, Runnable discard) {
		Dialog dialog = new Dialog();
		dialog.titleBar.setDisplay(false);
		dialog.addContent(Themes.wrapped(Component.translatable("ucm.animator.close.unsaved", String.join(", ", names))));
		dialog.addButton(new Button().setText("ucm.animator.save_all").setOnClick(e -> {
			dialog.close();
			save.run();
		}));
		dialog.addButton(new Button().setText("ucm.editor.discard.confirm").setOnClick(e -> discard.run()));
		dialog.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> dialog.close()));
		return dialog;
	}

	static Dialog name(AnimationScreen screen, Component title, String start, Function<String, Component> make) {
		return name(screen, title, start, make, Themes.wrapped(Component.empty()));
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
		Button create = new Button();
		create.setText("ucm.animator.new.create").setOnClick(e -> done.run());
		Asks.enter(name, create, done);
		dialog.addContent(Themes.wrapped(title)).addContent(name);
		for (UIElement element : more) dialog.addContent(element);
		dialog.addContent(refused);
		dialog.addButton(create);
		dialog.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> dialog.close()));
		screen.show(dialog);
		return dialog;
	}

	static Dialog notes(List<Component> notes) {
		Dialog dialog = new Dialog();
		dialog.setTitle("ucm.import.notes");
		ScrollerView list = new ScrollerView();
		list.layout(l -> l.widthPercent(100).height(Math.min(notes.size() * 20 + 8, 100)));
		for (Component note : notes) list.addScrollViewChild(Themes.wrapped(note));
		dialog.addContent(list);
		dialog.addButton(new Button().setText("ucm.editor.auto_scale.ok").setOnClick(e -> dialog.close()));
		return dialog;
	}

	static Dialog shortcuts(int height) {
		return FittedScreen.shortcutDialog(height, "ucm.animator.shortcuts", List.of(
			line(EditorKeys.PLAY, "play"),
			line(EditorKeys.RESTART, "restart"),
			line(EditorKeys.START, "start"),
			line(EditorKeys.END, "end"),
			line(EditorKeys.STEP_BACK, "step_back"),
			line(EditorKeys.STEP_FORWARD, "step_forward"),
			line(EditorKeys.PREVIOUS_KEY, "previous_key"),
			line(EditorKeys.NEXT_KEY, "next_key"),
			line(EditorKeys.KEY_POSE, "key_pose"),
			line(EditorKeys.SELECT_ALL, "select_all"),
			line(EditorKeys.COPY, "copy"),
			line(EditorKeys.CUT, "cut"),
			line(EditorKeys.PASTE, "paste"),
			line(EditorKeys.DUPLICATE, "duplicate"),
			line(EditorKeys.DELETE, "delete"),
			line(EditorKeys.UNDO, "undo"),
			line(EditorKeys.REDO, "redo"),
			fixed("Ctrl + Shift + Z", "redo"),
			line(EditorKeys.SAVE, "save"),
			line(EditorKeys.FIND, "find"),
			line(EditorKeys.PREVIOUS_ANIMATION, "previous_animation"),
			line(EditorKeys.NEXT_ANIMATION, "next_animation"),
			line(EditorKeys.VIEW, "view"),
			line(EditorKeys.MINI_VIEW, "mini_view"),
			line(EditorKeys.VIEW_FRONT, "view_front"),
			line(EditorKeys.VIEW_SIDE, "view_side"),
			line(EditorKeys.VIEW_TOP, "view_top"),
			line(EditorKeys.FRAME, "frame"),
			mouse("right_click", "view_menu"),
			mouse("wheel", "view_zoom"),
			mouse("shift_drag", "look_around"),
			mouse("ctrl_drag", "snap"),
			mouse("ctrl_wheel", "zoom"),
			mouse("shift_wheel", "scroll")));
	}

	private static FittedScreen.Shortcut line(KeyMapping key, String does) {
		return new FittedScreen.Shortcut(EditorKeys.name(key), does);
	}

	private static FittedScreen.Shortcut fixed(String keys, String does) {
		return new FittedScreen.Shortcut(Component.literal(keys), does);
	}

	private static FittedScreen.Shortcut mouse(String keys, String does) {
		return new FittedScreen.Shortcut(Component.translatable("ucm.animator.shortcuts.mouse." + keys), does);
	}

	private Dialogs() {
	}
}
