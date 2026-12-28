package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.neoforge.EditorRowCheckPayload;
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
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class ActionsWindow extends Dialog implements BlockHost {
	// static, or a late check answer could match a newer window
	private static int edits;

	private final Component title;
	private final ResourceLocation animations;
	private final Predicate<JsonElement> write;
	@Nullable
	private final ValueType fieldType;
	private final BlockView blockView = new BlockView(this);
	private final Palette palette = new Palette(blockView);
	private final Label status = new Label();
	private final ScriptFile file;
	private final Schema schema;
	private final JsonElement before;
	@Nullable
	private Dialog asking;
	private int edit = ++edits;
	private int checkIn = 1;
	private List<LoadError> errors = List.of();

	public ActionsWindow(Component title, ResourceLocation animations, @Nullable ValueType fieldType, JsonElement written,
			Map<String, ValueType> variables, List<LoadError> errors, Predicate<JsonElement> write) {
		this.title = title;
		this.animations = animations;
		this.write = write;
		this.fieldType = fieldType;
		JsonObject json = new JsonObject();
		json.add(root(), written.deepCopy());
		ResourceLocation id = animations.withPrefix("rows/");
		file = ScriptFile.decode(id, json);
		schema = new Schema(id, ClientIds.SOURCE, variables);
		before = file.encode().deepCopy();
		// cached ids go stale on reload
		ClientIds.clear();
		IdSearch.clear();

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
		addButton(new Button().setText("ucm.editor.done").setOnClick(e -> done()).setId("actions_done"));
		addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> close()).setId("actions_cancel"));
		setId("actions");

		blockView.show(file, schema, true, null);
		palette.update(schema, file.encode().toString());
		mark(errors);
	}

	private String root() {
		return fieldType == null ? "actions" : "value";
	}

	@Nullable
	private JsonElement written() {
		return file.encode().getAsJsonObject().get(root());
	}

	public String text() {
		String typed = getModularUI().getFocusedElement() instanceof TextField field ? new JsonPrimitive(field.getValue()).toString() : "";
		return written() + typed;
	}

	private void done() {
		blockView.flush();
		if (written() == null) status.setText(Component.translatable("ucm.animator.rows.block.empty"));
		else if (!edited() || write.test(written())) super.close();
		else status.setText(Component.translatable("ucm.animator.rows.actions.gone"));
	}

	private boolean edited() {
		return !file.encode().equals(before);
	}

	// Esc lands here too
	@Override
	public void close() {
		if (isAsking()) {
			asking.close();
			return;
		}
		blockView.flush();
		if (edited()) ask(Asks.confirm(Component.translatable("ucm.editor.discard", title), "ucm.editor.discard.confirm", super::close));
		else super.close();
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
	public void blocksEdited(boolean moved) {
		edit = ++edits;
		checkIn = 10;
		palette.update(schema, file.encode().toString());
		if (moved) mark(List.of());
	}

	@Override
	public void screenTick() {
		super.screenTick();
		if (checkIn == 0 || --checkIn > 0) return;
		if (written() == null) {
			mark(List.of());
			return;
		}
		String text = written().toString();
		if (text.length() <= EditorFiles.MAX_JSON && fits(schema.given())) {
			var check = new EditorRowCheckPayload(edit, animations.toString(), text, Optional.ofNullable(fieldType), schema.given());
			PacketDistributor.sendToServer(check);
		}
	}

	private static boolean fits(Map<String, ValueType> variables) {
		return variables.size() <= EditorRowCheckPayload.MAX_VARIABLES
			&& variables.keySet().stream().allMatch(name -> name.length() <= EditorFiles.MAX_ID);
	}

	void checked(int edit, String id, List<LoadError> found) {
		if (edit == this.edit && id.equals(animations.toString())) mark(found);
	}

	private void mark(List<LoadError> found) {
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

	@Nullable
	@Override
	public ValueType fieldType() {
		return fieldType;
	}

	@Override
	public Palette palette() {
		return palette;
	}
}
