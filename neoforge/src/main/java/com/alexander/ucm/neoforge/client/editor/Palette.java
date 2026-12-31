package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.script.ValueType;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

class Palette extends UIElement {
	private static final String ALL = "all";
	private static final String VARIABLES = "variables";
	private final BlockView view;
	private final List<String> fixed;
	final Map<String, List<ResourceLocation>> groups;
	private final Selector<String> categories = new Dropdown<>();
	private final ScrollerView entries = new ScrollerView();
	List<Completion> variables = List.of();
	private final Map<ResourceLocation, String> descriptions = new HashMap<>();
	private String category = ALL;
	private String search = "";

	Palette(BlockView view, ScriptFile.Kind kind) {
		this.view = view;
		groups = Block.palette(kind);

		// formulas have no $ variables
		fixed = kind == ScriptFile.Kind.FORMULA ? List.of(ALL) : List.of(ALL, VARIABLES);
		listCategories();
		categories.setSelected(category, false);
		categories.setCandidateUIProvider(UIElementProvider.text(c -> Component.translatableWithFallback("ucm.editor.category." + c, c)));
		categories.setOnValueChanged(picked -> {
			category = picked;
			fill();
		});
		TextField find = new TextField();
		find.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.palette.search")));
		find.setTextResponder(text -> {
			search = text.toLowerCase(Locale.ROOT);
			fill();
		});
		find.setId("block_search");
		find.style(s -> s.tooltips(Component.translatable("ucm.editor.palette.search.tooltip", EditorKeys.name(EditorKeys.FIND))));
		setId("palette");
		entries.layout(l -> l.flex(1));
		// a bar that shows up late leaves wrapped names one line tall
		entries.scrollerStyle(s -> s.verticalScrollDisplay(ScrollDisplay.ALWAYS));
		layout(l -> l.width(120).gapAll(2)).addChildren(categories, find, entries);

		addEventListener(UIEvents.DRAG_PERFORM, e -> {
			if (e.dragHandler.draggingObject instanceof BlockView.Drag drag && drag.from() != null) view.remove(drag.from());
		});
		fill();
	}

	private void listCategories() {
		List<String> names = new ArrayList<>(fixed);
		names.addAll(groups.keySet());
		categories.setCandidates(names);
	}

	void remove(ResourceLocation id) {
		groups.values().forEach(ids -> ids.remove(id));
		groups.values().removeIf(List::isEmpty);
		listCategories();
		fill();
	}

	void update(Schema schema, String text) {
		List<Completion> found = schema.variables(text);
		if (found.equals(variables)) return;
		variables = found;
		fill();
	}

	@Nullable
	Component describe(String name) {
		return variable(name).map(JsonArea::line).orElse(null);
	}

	Block create(ResourceLocation id) {
		return Block.create(id, name -> variable("$" + name).map(variable -> ValueType.parse(variable.type(), "", ClientIds.types())).orElse(null));
	}

	ValueType type(String name) {
		return variable("$" + name).map(variable -> ValueType.parse(variable.type(), "", ClientIds.types())).orElse(ValueType.ANY);
	}

	private Optional<Completion> variable(String name) {
		return variables.stream().filter(variable -> variable.name().equals(name)).findFirst();
	}

	private void fill() {
		entries.clearAllScrollViewChildren();
		boolean all = !search.isEmpty() || category.equals(ALL);
		if (all || category.equals(VARIABLES)) {
			for (Completion variable : variables) {
				if (rank(variable, search) > 2) continue;
				Label label = entry(variable.label(), VARIABLES, () -> new Slot.Var(variable.name().substring(1)));
				entries.addScrollViewChild(label.style(s -> s.tooltips(JsonArea.line(variable))));
			}
			if (!all && variables.isEmpty()) {
				Label none = new Label();
				none.setText(Component.translatable("ucm.editor.palette.no_variables"));
				none.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
				entries.addScrollViewChild(none);
			}
		}
		for (Map.Entry<String, List<ResourceLocation>> group : groups.entrySet()) {
			if (!all && !group.getKey().equals(category)) continue;
			for (ResourceLocation id : group.getValue()) {
				if (rank(id, search) < 3) add(id, group.getKey());
			}
		}
		// found by their description only, below the ones found by name
		if (search.isEmpty()) return;
		for (Completion variable : variables) {
			if (rank(variable, search) != 3) continue;
			Label label = entry(variable.label(), VARIABLES, () -> new Slot.Var(variable.name().substring(1)));
			entries.addScrollViewChild(label.style(s -> s.tooltips(JsonArea.line(variable))));
		}
		groups.forEach((group, ids) -> ids.forEach(id -> {
			if (rank(id, search) == 3) add(id, group);
		}));
	}

	private void add(ResourceLocation id, String group) {
		Label label = entry(BlockView.name(id), group, () -> create(id));
		explain(label, id);
		entries.addScrollViewChild(label);
	}

	static int rank(Completion variable, String search) {
		return Completion.rank(search, variable.desc() == null ? "" : variable.desc().getString(), variable.name());
	}

	int rank(ResourceLocation id, String search) {
		return Completion.rank(search, descriptions.computeIfAbsent(id, Palette::description), BlockView.name(id).getString(), id.getPath());
	}

	private static String description(ResourceLocation id) {
		String key = "ucm.node." + id.getNamespace() + "." + id.getPath() + ".desc";
		return Language.getInstance().has(key) ? Component.translatable(key).getString() : "";
	}

	static void explain(UIElement entry, ResourceLocation id) {
		List<Component> lines = new ArrayList<>();
		String desc = description(id);
		if (!desc.isEmpty()) lines.add(Component.literal(desc));
		Component from = Completion.from(id);
		if (from != null) lines.add(from);
		if (!lines.isEmpty()) entry.style(s -> s.tooltips(lines.toArray(Component[]::new)));
	}

	private Label entry(Component name, String group, Supplier<Slot> slot) {
		Label label = BlockView.white(name);
		label.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.WRAP));
		label.layout(l -> l.paddingHorizontal(4).paddingVertical(3));
		label.style(s -> s.background(BlockView.sprite(0, 2, BlockView.color(group))));
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 0 || !view.editable()) return;
			Slot dragged = slot.get();
			label.startDrag(new BlockView.Drag(dragged, null), view.dragTexture(dragged)).setDragTexture(4, 4, 90, 14);
		});
		return label;
	}
}
