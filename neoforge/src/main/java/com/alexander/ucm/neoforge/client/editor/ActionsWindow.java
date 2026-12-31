package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.neoforge.EditorRowCheckPayload;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

public final class ActionsWindow extends BlockWindow {
	// static, or a late check answer could match a newer window
	private static int edits;

	private final ResourceLocation animations;
	private final Predicate<JsonElement> write;
	@Nullable
	private final ValueType fieldType;
	private final String hint;
	private int edit = ++edits;
	private int checkIn = 1;

	public ActionsWindow(Component title, ResourceLocation animations, @Nullable ValueType fieldType, String hint, JsonElement written,
			Map<String, ValueType> variables, List<LoadError> errors, Predicate<JsonElement> write) {
		super(title, ScriptFile.Kind.ROW);
		this.animations = animations;
		this.write = write;
		this.fieldType = fieldType;
		this.hint = hint;
		addButton(doneButton.setId("actions_done"));
		addButton(cancelButton.setId("actions_cancel"));
		setId("actions");

		JsonObject json = new JsonObject();
		json.add(root(), written.deepCopy());
		open(animations.withPrefix("rows/"), json, variables);
		mark(errors);
	}

	@Override
	String root() {
		return fieldType == null ? "actions" : "value";
	}

	@Override
	public String hint() {
		return hint;
	}

	@Nullable
	@Override
	JsonElement written() {
		return file.encode().getAsJsonObject().get(root());
	}

	@Override
	void done() {
		blockView.flush();
		if (written() == null) status.setText(Component.translatable("ucm.animator.rows.block.empty"));
		else if (!edited() || write.test(written())) shut();
		else status.setText(Component.translatable("ucm.animator.rows.actions.gone"));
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

	@Nullable
	@Override
	public ValueType fieldType() {
		return fieldType;
	}
}
