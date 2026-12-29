package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangBlocks;
import com.alexander.ucm.anim.molang.MolangException;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

public final class FormulaWindow extends BlockWindow {
	private final ResourceLocation animation;
	private final boolean replaces;
	private final Set<String> values;
	private final Predicate<String> write;
	private final Button lines = new Button();
	// null while the blocks have errors
	@Nullable
	private String formula;
	private final String opened;

	public FormulaWindow(Component title, ResourceLocation animation, Molang source, boolean replaces, Set<String> values,
			Predicate<String> write) {
		super(title, ScriptFile.Kind.FORMULA);
		this.animation = animation;
		this.replaces = replaces;
		this.values = values;
		this.write = write;
		status.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.maxHeight(48));
		lines.setOnClick(e -> switchLines()).setId("formula_lines");
		addButton(doneButton.setId("formula_done"));
		addButton(lines);
		addButton(cancelButton.setId("formula_cancel"));
		setId("formula");

		open(animation.withPrefix("molang/"), MolangBlocks.write(source), Map.of());
		check();
		this.opened = formula;
	}

	@Override
	String root() {
		return file.roots().containsKey("statements") ? "statements" : "value";
	}

	@Override
	JsonElement written() {
		return file.encode();
	}

	// collapsing a block changes the file but not the formula
	@Override
	boolean edited() {
		return super.edited() && (formula == null || !formula.equals(opened));
	}

	@Override
	void done() {
		blockView.flush();
		if (formula == null) return;
		if (!edited() || write.test(formula)) shut();
		else status.setText(Component.translatable("ucm.animator.rows.actions.gone"));
	}

	@Override
	public void blocksEdited(boolean moved) {
		check();
	}

	private void check() {
		ResourceLocation id = schema.file();
		List<LoadError> found = new ArrayList<>();
		formula = MolangBlocks.read(id, file.encode().getAsJsonObject(), ClientAnimations.queries()::contains, found);
		if (formula != null) {
			try {
				Molang.compile(formula, new Where(id, root())).check(ClientAnimations.queries(), replaces);
			} catch (MolangException e) {
				found.add(new LoadError(id, root(), e.reason()));
				formula = null;
			}
		}
		mark(found);
		if (formula != null) {
			status.setText(Component.literal(formula));
			status.style(s -> s.tooltips(Component.literal(formula)));
		}
		doneButton.setActive(formula != null);

		boolean many = file.roots().get("statements") instanceof Slot.ListOf;
		boolean can = !many || onlyLine() != null;
		String key = many ? "ucm.editor.formula.one" : "ucm.editor.formula.lines";
		lines.setText(key);
		lines.setActive(can);
		lines.style(s -> s.tooltips(Component.translatable(key + (can ? ".tooltip" : ".off"))));
	}

	// the line that can stand alone as the value
	@Nullable
	private Block onlyLine() {
		return file.roots().get("statements") instanceof Slot.ListOf list && list.items().size() == 1
			&& list.items().getFirst() instanceof Block line && line.typeId().getPath().equals("molang.return") ? line : null;
	}

	private void switchLines() {
		blockView.flush();
		if (file.roots().containsKey("statements")) {
			file.swapRoot("statements", "value", onlyLine().inputs().get("value"));
		} else {
			Slot value = file.roots().get("value");
			List<Slot> lines = new ArrayList<>();
			// a list gives 0 without a Return, so read the variable back
			if (value instanceof Block set && set.nodeType().acts()) {
				lines.add(set);
				value = palette().create(Constants.id(set.typeId().getPath().replace("set_", "")));
				if (set.inputs().get("name") != null) ((Block) value).inputs().put("name", set.inputs().get("name"));
			}
			Block line = palette().create(Constants.id("molang.return"));
			if (value != null) line.inputs().put("value", value);
			lines.add(line);
			file.swapRoot("value", "statements", new Slot.ListOf(lines));
		}
		blockView.edited(true);
	}

	@Override
	public Map<String, Component> queries() {
		Map<String, Component> queries = new LinkedHashMap<>();
		// a replacing animation can't read any
		if (replaces) return queries;
		ClientAnimations.queries().stream()
			.sorted()
			.map(id -> Molang.queryName(id, animation.getNamespace()))
			.filter(Objects::nonNull)
			.forEach(name -> queries.put(name, Component.literal("q." + name)));
		return queries;
	}

	@Override
	public List<Completion> names(boolean temp) {
		Set<String> names = new LinkedHashSet<>(temp ? Set.of() : values);
		used(file.encode(), temp ? "temp" : "variable", names);
		return names.stream().map(name -> new Completion(name, name, Component.literal(name), "number", false, null, null)).toList();
	}

	private static void used(JsonElement json, String type, Set<String> names) {
		if (json instanceof JsonArray list) list.forEach(item -> used(item, type, names));
		if (!(json instanceof JsonObject block)) return;
		if (block.get("type") instanceof JsonPrimitive id && id.getAsString().endsWith(type)
			&& block.get("name") instanceof JsonPrimitive name) names.add(name.getAsString());
		block.asMap().values().forEach(value -> used(value, type, names));
	}
}
