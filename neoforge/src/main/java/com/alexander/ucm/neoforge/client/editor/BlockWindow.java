package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public abstract class BlockWindow extends Dialog implements BlockHost {
	private final Component title;
	final BlockView blockView = new BlockView(this);
	final Palette palette;
	final Label status = new Label();
	final Button doneButton = new Button(), cancelButton = new Button();
	ScriptFile file;
	Schema schema;
	private JsonElement before;
	@Nullable
	private Dialog asking;
	private List<LoadError> errors = List.of();

	BlockWindow(Component title, ScriptFile.Kind kind) {
		this.title = title;
		palette = new Palette(blockView, kind);
		// auto close fires whenever a dropdown or menu takes focus
		setAutoClose(false);
		overlay.layout(l -> l.widthPercent(94).heightPercent(94));
		titleBar.addChild(BlockView.plain(title));
		UIElement blocks = new UIElement().layout(l -> l.widthPercent(100).flex(1).flexDirection(FlexDirection.ROW).gapAll(4))
			.addChildren(blockView, palette);
		status.setText(Component.empty());
		status.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		contentContainer.layout(l -> l.flex(1));
		addContent(blocks);
		addContent(status);
		doneButton.setText("ucm.editor.done").setOnClick(e -> done());
		cancelButton.setText("ucm.editor.cancel").setOnClick(e -> close());
	}

	// after the subclass has its fields, the view asks for them
	void open(ResourceLocation id, JsonObject json, Map<String, ValueType> variables) {
		file = ScriptFile.decode(id, json);
		schema = new Schema(id, ClientIds.SOURCE, variables);
		before = file.encode().deepCopy();
		// cached ids go stale on reload
		ClientIds.clear();
		IdSearch.clear();
		blockView.show(file, schema, true, null);
		palette.update(schema, file.encode().toString());
	}

	abstract void done();

	@Nullable
	abstract JsonElement written();

	abstract String root();

	public String text() {
		String typed = getModularUI().getFocusedElement() instanceof TextField field ? new JsonPrimitive(field.getValue()).toString() : "";
		return written() + typed;
	}

	boolean edited() {
		return !file.encode().equals(before);
	}

	void shut() {
		super.close();
	}

	// Esc lands here too
	@Override
	public void close() {
		if (isAsking()) {
			asking.close();
			return;
		}
		blockView.flush();
		if (edited()) ask(Asks.confirm(Component.translatable("ucm.editor.discard", title), "ucm.editor.discard.confirm", this::shut));
		else shut();
	}

	private boolean isAsking() {
		return asking != null && asking.getParent() != null;
	}

	@Override
	public void ask(Dialog dialog) {
		asking = dialog;
		dialog.show(this);
		dialog.style(s -> s.background(Themes.DIM));
	}

	boolean pressed(int key, int modifiers) {
		UIElement focused = getModularUI().getFocusedElement();
		if (key == GLFW.GLFW_KEY_ESCAPE && focused instanceof Menu<?, ?> menu && menu.getParent() != null) {
			menu.close();
			// a closed menu keeps focus and would eat the next Esc
			focus();
			return true;
		}
		if (isAsking()) return false;
		return blockView.clipboard.pasteInto(key, modifiers) || !(focused instanceof TextField) && blockView.shortcut(key, modifiers);
	}

	@Override
	public void prompt(String title, String value, String regex, Consumer<String> onDone) {
		ask(Asks.text(title, value, regex, onDone));
	}

	@Override
	public Label status() {
		return status;
	}

	@Override
	public Palette palette() {
		return palette;
	}

	void mark(List<LoadError> found) {
		if (found.isEmpty() && errors.isEmpty()) return;
		errors = found;
		blockView.mark(found);
		List<Component> lines = found.stream().<Component>map(error -> error.path().equals(root()) ? Component.literal(error.message())
			: Component.translatable("ucm.editor.error", blockView.where(error.path()), error.message())).toList();
		Component first = Component.empty();
		if (lines.size() == 1) first = lines.getFirst();
		else if (lines.size() > 1) first = Component.translatable("ucm.animator.rows.actions.errors", lines.getFirst(), lines.size() - 1);
		status.setText(first.copy().withStyle(s -> s.withColor(EditorTheme.current().errorText())));
		status.style(s -> s.tooltips(lines.toArray(Component[]::new)));
	}
}
