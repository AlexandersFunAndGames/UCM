package com.alexander.ucm.neoforge.client.editor;

import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

final class Asks {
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
		ask.addButton(new Button().setText("ucm.editor.done").setOnClick(e -> {
			ask.close();
			Minecraft.getInstance().execute(() -> onDone.accept(field.getValue()));
		}));
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		return ask;
	}

	static Dialog confirm(Component message, String action, Runnable onConfirm) {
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
