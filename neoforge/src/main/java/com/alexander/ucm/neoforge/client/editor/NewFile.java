package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.neoforge.EditorClient;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.function.Consumer;

class NewFile extends Dialog {
	private final Button create = new Button();

	NewFile(String folder, Consumer<String> onCreate) {
		setTitle("ucm.editor.new.folder." + folder);
		overlay.layout(l -> l.width(270));
		Label pack = new Label();
		pack.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		pack.setText(Component.translatable("ucm.editor.new.pack", PackPicker.name(EditorClient.pack, false)));
		TextField namespace = new TextField().setTextRegexValidator("[a-z0-9_.-]{0,64}");
		namespace.setText(PackPicker.namespace(), false);
		TextField name = new TextField().setTextRegexValidator(".{0,180}");
		name.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.new.name_hint")));
		Label file = new Label();
		file.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		Runnable check = () -> {
			String fileName = EditorFiles.name(name.getValue());
			Component refused = folder.equals("queries") && !fileName.isEmpty() ? queryProblem(fileName) : null;
			String id = namespace.getValue() + ":" + folder + "/" + fileName;
			if (refused == null && EditorClient.files.stream().anyMatch(each -> each.id().equals(id)))
				refused = Component.translatable("ucm.animator.new.taken", fileName);
			if (refused != null) file.setText(refused);
			else if (!fileName.isEmpty()) file.setText(Component.translatable("ucm.editor.new.saved_as", fileName));
			else file.setText(name.getValue().isBlank() ? Component.empty() : Component.translatable("ucm.editor.pack.bad_name"));
			create.setActive(refused == null && !fileName.isEmpty() && !namespace.getValue().isEmpty());
		};
		check.run();
		name.setId(folder + "_name");
		create.setId(folder + "_create");
		name.setTextResponder(text -> check.run());
		namespace.setTextResponder(text -> check.run());

		UIElement hidden = EditorScreen.field("ucm.editor.new.namespace", namespace);
		hidden.setDisplay(false);
		Runnable done = () -> {
			close();
			onCreate.accept(namespace.getValue() + ":" + folder + "/" + EditorFiles.name(name.getValue()));
		};
		create.setText("ucm.editor.new.create").setOnClick(e -> done.run());
		Asks.enter(name, create, done);
		addContent(pack);
		addContent(EditorScreen.field("ucm.editor.new.name", name));
		addContent(file);
		addContent(advanced(hidden));
		addContent(hidden);
		addButton(create);
		addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> close()));
	}

	// the button that shows and hides what's under it, which starts hidden
	static Button advanced(UIElement hidden) {
		Button fold = new Button().setText("ucm.editor.advanced").addPreIcon(Themes.DOWN);
		fold.layout(l -> l.width(84));
		fold.setOnClick(e -> {
			boolean open = !hidden.isDisplayed();
			hidden.setDisplay(open);
			fold.removeChild(fold.getChildren().getFirst());
			fold.addPreIcon(open ? Themes.UP : Themes.DOWN);
		});
		return fold;
	}

	@Nullable
	static Component queryProblem(String name) {
		if (!name.matches("[a-z0-9_]+")) return Component.translatable("ucm.editor.new.query.letters");
		return Molang.isBuiltIn(name) ? Component.translatable("ucm.editor.new.query.built_in", name) : null;
	}
}
