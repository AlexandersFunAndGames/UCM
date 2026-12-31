package com.alexander.ucm.neoforge.client.editor;

import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.client.Minecraft;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

public final class Asks {
	// Enter in the field does what the button does
	public static void enter(TextField field, Button button, Runnable done) {
		field.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode != GLFW.GLFW_KEY_ENTER && e.keyCode != GLFW.GLFW_KEY_KP_ENTER) return;
			// Enter takes the picked suggestion first
			if (field instanceof SuggestField suggest && suggest.open() && suggest.popup.takes(e.keyCode)) return;
			e.stopPropagation();
			if (button.isActive()) done.run();
		});
		// the dialog focuses itself after adding its children, so this has to wait a task
		// a field with suggestions would open its list over the buttons
		if (!(field instanceof SuggestField)) field.addEventListener(UIEvents.MUI_CHANGED, e -> Minecraft.getInstance().tell(field::focus));
	}

	static Dialog text(String title, String value, String regex, Consumer<String> onDone) {
		return text(new TextField(), title, value, regex, onDone);
	}

	static Dialog text(TextField field, String title, String value, String regex, Consumer<String> onDone) {
		field.setTextRegexValidator(regex);
		field.setText(value, false);
		Dialog ask = new Dialog();
		ask.setTitle(title);
		ask.overlay.layout(l -> l.width(200));
		ask.addContent(field.setId("prompt").layout(l -> l.widthPercent(100)));
		Button done = new Button();
		Runnable submit = () -> {
			ask.close();
			Minecraft.getInstance().execute(() -> onDone.accept(field.getValue()));
		};
		done.setText("ucm.editor.done").setOnClick(e -> submit.run());
		enter(field, done, submit);
		ask.addButton(done);
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		return ask;
	}

	public static Dialog confirm(Component message, String action, Runnable onConfirm) {
		Dialog ask = choice(message, action, onConfirm);
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		return ask;
	}

	private static Dialog choice(Component message, String action, Runnable onConfirm) {
		Dialog ask = new Dialog();
		ask.titleBar.setDisplay(false);
		ask.overlay.layout(l -> l.width(220));
		ask.addContent(new Label().textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).setText(message).layout(l -> l.widthPercent(100)));
		ask.addButton(new Button().setText(action).setOnClick(e -> {
			ask.close();
			onConfirm.run();
		}));
		return ask;
	}

	static Dialog unsaved(Component message, Runnable save, Runnable discard) {
		Dialog ask = choice(message, "ucm.editor.save", save);
		ask.addButton(new Button().setText("ucm.editor.discard.confirm").setOnClick(e -> {
			ask.close();
			discard.run();
		}));
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		return ask;
	}

	private Asks() {
	}
}
