package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.EditorClient;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

class NewFile extends Dialog {
	private static final List<String> FOLDERS = List.of("events", "functions", "data", "goals", "ai");

	private final Button create = new Button();
	private boolean advanced;

	NewFile(Consumer<String> onCreate) {
		setTitle("ucm.editor.new");
		overlay.layout(l -> l.width(270));
		Label pack = new Label();
		pack.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		pack.setText(Component.translatable("ucm.editor.new.pack", PackPicker.name(EditorClient.pack, false)));
		Selector<String> folder = new Selector<String>().setCandidates(FOLDERS).setSelected("events", false);
		folder.setCandidateUIProvider(name -> new Label().setText("ucm.editor.new.folder." + name));
		TextField namespace = new TextField().setTextRegexValidator("[a-z0-9_.-]{0,64}");
		namespace.setText(PackPicker.namespace(), false);
		TextField name = new TextField().setTextRegexValidator("[a-z0-9_./-]{0,180}");
		name.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.new.name_hint")));
		Runnable check = () -> create.setActive(!name.getValue().isEmpty() && !namespace.getValue().isEmpty());
		name.setTextResponder(text -> check.run());
		namespace.setTextResponder(text -> check.run());

		UIElement hidden = EditorScreen.field("ucm.editor.new.namespace", namespace);
		hidden.setDisplay(false);
		Button fold = new Button().setText("ucm.editor.advanced").addPreIcon(Themes.DOWN);
		fold.layout(l -> l.width(84));
		fold.setOnClick(e -> {
			advanced = !advanced;
			hidden.setDisplay(advanced);
			fold.removeChild(fold.getChildren().getFirst());
			fold.addPreIcon(advanced ? Themes.UP : Themes.DOWN);
		});

		create.setText("ucm.editor.new.create").setOnClick(e -> {
			close();
			onCreate.accept(namespace.getValue() + ":" + folder.getValue() + "/" + name.getValue());
		});
		create.setActive(false);
		addContent(pack);
		addContent(EditorScreen.field("ucm.editor.new.folder", folder));
		addContent(EditorScreen.field("ucm.editor.new.name", name));
		addContent(fold);
		addContent(hidden);
		addButton(create);
		addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> close()));
	}
}
