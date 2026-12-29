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
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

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

	void addArg(String path) {
		List<Completion> missing = missingArgs(path);
		SuggestField field = new SuggestField(typed -> SuggestField.matching(missing, typed));
		view.host.ask(Asks.text(field, "ucm.editor.arg.name", "", "[a-z0-9_]*", name -> {
			if (!Parser.isName(name)) return;
			Slot empty = new Literal(new JsonPrimitive(""));
			if (view.file.find(path) instanceof MapOf current) {
				if (current.entries().containsKey(name)) return;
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
