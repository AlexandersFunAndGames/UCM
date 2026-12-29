package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.editor.model.Slot.Literal;
import com.alexander.ucm.editor.model.Slot.MapOf;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NodeType.InputKind;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

record BlockVariables(BlockView view) {
	List<Completion> at(String path) {
		return view.schema.variables(view.file.encode().toString(), path);
	}

	TextField field(String path, NodeType.Input input) {
		if (input.kind() == InputKind.VALUE) return suggesting(typed -> typed.startsWith("$") ? SuggestField.matching(at(path), typed) : List.of());
		Block block = input.kind() == InputKind.NAME && view.file.find(BlockView.parent(path)) instanceof Block b ? b : null;
		if (block != null && view.file.kind() == ScriptFile.Kind.FORMULA) {
			boolean temp = block.typeId().getPath().endsWith("temp");
			return suggesting(typed -> SuggestField.matching(view.host.names(temp), typed));
		}
		if (block == null || block.nodeType() != ScriptRegistries.NODE_TYPES.get(Constants.id("set_var"))) return new TextField();
		return suggesting(typed -> SuggestField.matching(view.schema.names(view.file.encode().toString(), path), typed));
	}

	private SuggestField suggesting(Function<String, List<Completion>> offered) {
		return new SuggestField(offered, view::flush);
	}

	UIElement args(String path, @Nullable MapOf map) {
		UIElement column = new UIElement().layout(l -> l.gapAll(2)).setId(path);
		if (map != null) map.entries().forEach((key, slot) -> {
			UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
			TextField name = new TextField();
			name.layout(l -> l.width(50));
			view.commitOn(name, key, typed -> typed.isEmpty() || Parser.isName(typed), typed -> {
				rename(path, key, typed);
				BlockView.later(view::rebuild);
			});
			String at = ScriptFile.argPath(path, key);
			// a name no path reaches is only shown, renaming it gets the value back
			UIElement value = at == null ? BlockView.rawBox(slot.encode()) : view.value(at, slot, BlockView.input(key));
			row.addChildren(name, value);
			if (view.editable()) {
				row.addChild(view.button(Themes.REMOVE, "ucm.editor.arg.remove", () -> {
					if (map.entries().size() == 1) view.remove(path);
					else if (at != null) view.remove(at);
					else {
						view.file.edit(() -> map.entries().remove(key));
						view.edited(true);
					}
				}));
			}
			column.addChild(row);
		});
		if (view.editable()) column.addChild(view.button(Themes.ADD, "ucm.editor.arg.add", () -> addArg(path)));
		return column;
	}

	private void rename(String path, String from, String to) {
		if (to.isEmpty() || to.equals(from) || !(view.file.get(path) instanceof MapOf current)) return;
		if (ScriptFile.argPath(path, to) == null) view.say(Component.translatable("ucm.animator.rows.name.refused", to));
		else if (current.entries().containsKey(to)) view.say(Component.translatable("ucm.editor.header.params.taken", to));
		else view.file.edit(() -> {
			Map<String, Slot> copy = new LinkedHashMap<>(current.entries());
			current.entries().clear();
			copy.forEach((key, slot) -> current.entries().put(key.equals(from) ? to : key, slot));
		});
	}

	void addArg(String path) {
		List<Completion> missing = missingArgs(path);
		SuggestField field = new SuggestField(typed -> SuggestField.matching(missing, typed));
		view.host.ask(Asks.text(field, "ucm.editor.arg.name", "", "[a-z0-9_]*", name -> {
			if (!Parser.isName(name)) {
				view.say(Component.translatable("ucm.animator.rows.name.refused", name));
				return;
			}
			Slot empty = new Literal(new JsonPrimitive(""));
			if (view.file.find(path) instanceof MapOf current) {
				if (current.entries().containsKey(name)) {
					view.say(Component.translatable("ucm.editor.header.params.taken", name));
					return;
				}
				view.file.set(path + "." + name, empty);
			} else view.file.set(path, new MapOf(new LinkedHashMap<>(Map.of(name, empty))));
			view.edited(true);
		}));
	}

	private List<Completion> missingArgs(String path) {
		if (!(view.file.find(BlockView.parent(path)) instanceof Block call)) return List.of();
		if (!(call.inputs().get("function") instanceof Literal function)) return List.of();
		ResourceLocation id = Parser.id(function.value().getAsString());
		if (id == null) return List.of();
		String source = id.withPrefix("functions/").toString();
		Set<String> given = view.file.find(path) instanceof MapOf map ? map.entries().keySet() : Set.of();
		return EditorClient.files.stream()
			.filter(file -> file.id().equals(source))
			.flatMap(file -> file.params().entrySet().stream())
			.filter(param -> !given.contains(param.getKey()))
			.map(param -> new Completion(param.getKey(), param.getKey(), Component.literal(param.getKey()), param.getValue(), false, null, null))
			.toList();
	}
}
