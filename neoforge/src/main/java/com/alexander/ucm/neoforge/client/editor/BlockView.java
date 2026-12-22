package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.editor.model.Slot.ListOf;
import com.alexander.ucm.editor.model.Slot.Literal;
import com.alexander.ucm.editor.model.Slot.MapOf;
import com.alexander.ucm.editor.model.Slot.Raw;
import com.alexander.ucm.editor.model.Slot.Var;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NodeType.InputKind;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Nodes;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.SearchComponent;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.utils.search.IResultHandler;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

class BlockView extends ScrollerView {
	private static final IGuiTexture OUTLINE = sprite(32, 1, 0xFFFFFF);
	private static final IGuiTexture DROP = sprite(48, 0, 0xFFFFA0);
	private static final IGuiTexture EMPTY_LIST = sprite(64, 2, 0xE0E0E0);
	private static final Set<String> ACTION_ROOTS = Set.of("actions", "body");
	private static final Set<String> NUMBERS = Set.of("priority", "cooldown");
	private static final List<String> SELECTORS = List.of("goal", "target", "brain");
	private static final List<String> FLAGS = List.of("move", "look", "jump", "target");
	private static final Predicate<Drag> VALUES = drag -> !drag.action();
	private static final Map<String, Integer> COLORS = Map.ofEntries(
		Map.entry("logic", 0x5B80A5),
		Map.entry("math", 0x59A05B),
		Map.entry("flow", 0xC0A040),
		Map.entry("text", 0x4FA595),
		Map.entry("lists", 0xC0703A),
		Map.entry("properties", 0x8A5BB5),
		Map.entry("vectors", 0x4A6FD0),
		Map.entry("entities", 0xB55B8A),
		Map.entry("data", 0x9A8A60),
		Map.entry("modifiers", 0x5BA5A5),
		Map.entry("effects", 0xC05050));

	record Drag(Slot slot, @Nullable String from) {
		boolean action() {
			return slot instanceof Block block && block.nodeType().isAction();
		}
	}

	private final EditorScreen screen;
	private final Map<String, UIElement> elements = new HashMap<>();
	private final Set<UIElement> targets = new HashSet<>();
	private ScriptFile file;
	private ResourceLocation fileId;
	private boolean editable;
	@Nullable
	private String selected;
	@Nullable
	private Runnable pending;

	BlockView(EditorScreen screen) {
		this.screen = screen;
		layout(l -> l.flex(1));
	}

	void show(ScriptFile file, ResourceLocation fileId, boolean editable, @Nullable String select) {
		this.file = file;
		this.fileId = fileId;
		this.editable = editable;
		pending = null;
		rebuild();
		if (select != null) reveal(select);
	}

	boolean editable() {
		return editable;
	}

	void rebuild() {
		clearAllScrollViewChildren();
		elements.clear();
		targets.clear();
		addScrollViewChild(header());
		Map<String, Slot> roots = file.roots();
		if (file.kind() == ScriptFile.Kind.GOAL) goal(roots);
		else roots.forEach((name, slot) -> {
			addScrollViewChild(plain(Component.literal(name)));
			if (ACTION_ROOTS.contains(name)) addScrollViewChild(actions(name, slot instanceof ListOf list ? list : null));
			else addScrollViewChild(value(name, slot, input(name), name.equals("replace") ? drag -> true : VALUES));
		});
		if (file.kind() == ScriptFile.Kind.FUNCTION && !roots.containsKey("result") && !roots.containsKey("value")) {
			addScrollViewChild(plain(Component.literal("result")));
			addScrollViewChild(value("result", null, input("result"), VALUES));
		}
		if (selected != null && elements.containsKey(selected)) elements.get(selected).style(s -> s.overlay(OUTLINE));
	}

	private void goal(Map<String, Slot> roots) {
		for (String name : List.of("can_start", "can_continue")) {
			addScrollViewChild(plain(Component.literal(name)));
			addScrollViewChild(value(name, roots.get(name), condition(name), VALUES));
		}
		Slot phases = roots.get("phases");
		for (String name : List.of("start", "tick", "stop")) {
			if (phases != null && !name.equals("stop") && !roots.containsKey(name)) continue;
			addScrollViewChild(plain(Component.literal(name)));
			addScrollViewChild(actions(name, roots.get(name) instanceof ListOf list ? list : null));
		}

		addScrollViewChild(plain(Component.literal("phases")));
		if (phases instanceof ListOf list) {
			for (int i = 0; i < list.items().size(); i++) addScrollViewChild(phase(i, list.items().size(), list.items().get(i)));
		} else if (phases != null) {
			addScrollViewChild(raw("phases", phases.encode()));
			return;
		}
		if (editable) addScrollViewChild(button(Themes.ADD, "ucm.editor.phase.add", () -> screen.prompt("ucm.editor.phase.name", "", ".*", name -> {
			if (name.isBlank()) return;
			file.addPhase(name.trim());
			edited(true);
		})));
	}

	private UIElement phase(int index, int count, Slot slot) {
		String path = "phases[" + index + "]";
		if (!(slot instanceof MapOf phase)) return raw(path, slot.encode());
		UIElement frame = new UIElement().layout(l -> l.gapAll(2).paddingAll(3).marginBottom(3));
		frame.style(s -> s.background(sprite(0, 2, 0x5A5A5A)));
		elements.put(path, frame);

		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
		row.addChildren(inputName(Component.literal("name")), phaseField(path, "name", phase.entries().get("name"), ".*"));
		row.addChildren(inputName(Component.literal("duration")), phaseField(path, "duration", phase.entries().get("duration"), "[0-9.]*"));
		Switch windup = new Switch().setOn(phase.entries().get("windup") instanceof Raw raw && raw.encode().equals(new JsonPrimitive(true)), false);
		windup.setOnSwitchChanged(on -> {
			flush();
			file.set(path + ".windup", on ? new Raw(new JsonPrimitive(true)) : null);
			edited(false);
		});
		windup.setActive(editable);
		windup.style(s -> s.tooltips(Component.translatable("ucm.editor.phase.windup.tooltip")));
		row.addChildren(inputName(Component.literal("windup")), windup);
		if (editable) {
			if (index > 0) row.addChild(button(Themes.UP, "ucm.editor.phase.up", () -> movePhase(index, index - 1)));
			if (index < count - 1) row.addChild(button(Themes.DOWN, "ucm.editor.phase.down", () -> movePhase(index, index + 1)));
			row.addChild(button(Themes.REMOVE, "ucm.editor.phase.remove", () -> remove(path)));
		}
		frame.addChild(row);

		frame.addChildren(inputName(Component.literal("until")), value(path + ".until", phase.entries().get("until"), condition("until"), VALUES));
		for (String name : List.of("start", "tick")) {
			frame.addChildren(inputName(Component.literal(name)), actions(path + "." + name, phase.entries().get(name) instanceof ListOf list ? list : null));
		}
		return frame;
	}

	private UIElement phaseField(String phasePath, String key, @Nullable Slot slot, String regex) {
		String path = phasePath + "." + key;
		JsonElement value = slot == null ? null : slot.encode();
		if (value != null && !(value instanceof JsonPrimitive)) return raw(path, value);
		boolean numeric = key.equals("duration");
		TextField field = new TextField().setTextRegexValidator(regex);
		field.layout(l -> l.width(56));
		commitOn(field, value == null ? "" : value.getAsString(), text -> file.set(path, text.isEmpty() ? null : new Raw(numeric ? number(text) : new JsonPrimitive(text))));
		return field;
	}

	private void movePhase(int from, int to) {
		file.move("phases", from, to);
		selected = null;
		edited(true);
	}

	void flush() {
		Runnable commit = pending;
		pending = null;
		if (commit != null) commit.run();
	}

	void reveal(String path) {
		for (String at = path; at != null; at = parent(at)) {
			UIElement element = elements.get(at);
			if (element == null) continue;
			pick(at);
			float range = getContainerHeight() - viewPort.getContentHeight();
			if (range > 0) verticalScroller.setValue(Math.clamp((element.getPositionY() - viewContainer.getPositionY()) / range, 0, 1), true);
			return;
		}
	}

	boolean shortcut(int key, int modifiers) {
		if (!editable) return false;
		boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
		boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
		if (key == GLFW.GLFW_KEY_DELETE && selected != null && !selecting()) {
			remove(selected);
			return true;
		}
		if (ctrl && key == GLFW.GLFW_KEY_Z && !shift) {
			flush();
			if (file.canUndo()) {
				file.undo();
				edited(true);
			}
			return true;
		}
		if (ctrl && (key == GLFW.GLFW_KEY_Y || key == GLFW.GLFW_KEY_Z)) {
			flush();
			if (file.canRedo()) {
				file.redo();
				edited(true);
			}
			return true;
		}
		return false;
	}

	private boolean selecting() {
		for (UIElement at = getModularUI().getFocusedElement(); at != null; at = at.getParent()) {
			if (at instanceof Selector) return true;
		}
		return false;
	}

	void remove(String path) {
		flush();
		if (path.startsWith("phases[") && path.endsWith("]") && file.get("phases") instanceof ListOf phases && phases.items().size() == 1) path = "phases";
		file.clear(path);
		selected = null;
		edited(true);
	}

	private void edited(boolean rebuild) {
		screen.blocksEdited();
		if (rebuild) screen.later(this::rebuild);
	}

	private void pick(@Nullable String path) {
		if (selected != null && elements.containsKey(selected)) elements.get(selected).style(s -> s.overlay(IGuiTexture.EMPTY));
		selected = path;
		if (path != null && elements.containsKey(path)) elements.get(path).style(s -> s.overlay(OUTLINE));
	}

	private UIElement header() {
		UIElement form = new UIElement().layout(l -> l.gapAll(2).paddingVertical(2));
		Map<String, JsonElement> header = file.header();
		switch (file.kind()) {
			case EVENT -> {
				String trigger = header.get("trigger") instanceof JsonPrimitive p ? p.getAsString() : "";
				List<String> triggers = new ArrayList<>();
				for (Trigger t : Triggers.REGISTRY) triggers.add(shortId(Triggers.REGISTRY.getKey(t)));
				if (!triggers.contains(trigger)) triggers.add(trigger);
				Selector<String> selector = new Selector<String>().setCandidates(triggers).setSelected(trigger, false);
				selector.setCandidateUIProvider(UIElementProvider.text(id -> {
					ResourceLocation key = Parser.id(id);
					return key == null ? Component.literal(id) : Component.translatableWithFallback("ucm.trigger." + key.getNamespace() + "." + key.getPath(), id);
				}));
				selector.setOnValueChanged(picked -> {
					flush();
					file.setTrigger(picked);
					edited(true);
				});
				selector.setActive(editable);
				form.addChild(EditorScreen.field("ucm.editor.header.trigger", selector));
				ResourceLocation triggerId = Parser.id(trigger);
				Trigger picked = triggerId == null ? null : Triggers.REGISTRY.get(triggerId);
				if (picked == null || picked.self() != ValueType.LEVEL || header.containsKey("entities")) form.addChild(EditorScreen.field("ucm.editor.header.entities", entities(header.get("entities"))));
				form.addChild(EditorScreen.field("ucm.editor.header.priority", headerField("priority", header.get("priority"), "-?[0-9]*")));
				if (picked != null && picked.flag() != null || header.containsKey("key")) form.addChild(EditorScreen.field("ucm.editor.header.key", headerField("key", header.get("key"), ".*")));
			}
			case GOAL -> {
				boolean brain = header.get("selector") instanceof JsonPrimitive p && p.getAsString().equals("brain");
				form.addChild(EditorScreen.field("ucm.editor.header.entities", entities(header.get("entities"))));
				form.addChild(EditorScreen.field("ucm.editor.header.selector", selector(header.get("selector"))));
				if (brain) form.addChild(EditorScreen.field("ucm.editor.header.activity", headerField("activity", header.get("activity"), "[a-z0-9_.:/-]*")));
				form.addChild(EditorScreen.field("ucm.editor.header.priority", headerField("priority", header.get("priority"), "-?[0-9]*")));
				form.addChild(EditorScreen.field("ucm.editor.header.cooldown", headerField("cooldown", header.get("cooldown"), "[0-9.]*")));
				if (!brain) form.addChild(EditorScreen.field("ucm.editor.header.flags", flags(header.get("flags"))));
				form.addChild(EditorScreen.field("ucm.editor.header.state", types("state", header.get("state"))));
			}
			case FUNCTION -> {
				form.addChild(EditorScreen.field("ucm.editor.header.params", types("params", header.get("params"))));
				form.addChild(EditorScreen.field("ucm.editor.header.returns", headerField("returns", header.get("returns"), "[a-z0-9_<>]*")));
			}
			case OVERRIDE -> {
				form.addChild(EditorScreen.field("ucm.editor.header.target", headerField("target", header.get("target"), ".*")));
				form.addChild(EditorScreen.field("ucm.editor.header.priority", headerField("priority", header.get("priority"), "-?[0-9]*")));
			}
		}
		return form;
	}

	private UIElement headerField(String key, @Nullable JsonElement value, String regex) {
		if (value != null && !(value instanceof JsonPrimitive)) return raw(key, value);
		boolean numeric = NUMBERS.contains(key);
		TextField field = new TextField().setTextRegexValidator(regex);
		if (numeric && !(file.kind() == ScriptFile.Kind.GOAL && key.equals("priority"))) field.textFieldStyle(s -> s.placeholder(Component.literal("0")));
		commitOn(field, value == null ? "" : value.getAsString(), text -> {
			if (text.isEmpty()) file.clear(key);
			else file.setHeader(key, numeric ? number(text) : new JsonPrimitive(text));
		});
		return field;
	}

	private UIElement selector(@Nullable JsonElement value) {
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "goal";
		if (value != null && !SELECTORS.contains(current)) return raw("selector", value);
		Selector<String> selector = new Selector<String>().setCandidates(SELECTORS).setSelected(current, false);
		selector.setCandidateUIProvider(UIElementProvider.text(id -> Component.translatable("ucm.editor.header.selector." + id)));
		selector.setOnValueChanged(picked -> {
			flush();
			Map<String, JsonElement> header = file.header();
			for (String key : picked.equals("brain") ? List.of("flags", "interruptible", "pause_brain") : List.of("activity")) {
				if (header.containsKey(key)) file.clear(key);
			}
			if (picked.equals("goal")) file.clear("selector");
			else file.setHeader("selector", new JsonPrimitive(picked));
			edited(true);
		});
		selector.setActive(editable);
		return selector;
	}

	private UIElement flags(@Nullable JsonElement value) {
		List<String> on = new ArrayList<>();
		if (value instanceof JsonArray array) {
			for (JsonElement item : array) {
				if (!(item instanceof JsonPrimitive p) || !p.isString()) return raw("flags", value);
				on.add(p.getAsString());
			}
		} else if (value != null) return raw("flags", value);

		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
		for (String flag : FLAGS) {
			Switch toggle = new Switch().setOn(on.contains(flag), false);
			toggle.setOnSwitchChanged(enabled -> {
				flush();
				List<String> next = new ArrayList<>(on);
				if (enabled) next.add(flag);
				else next.remove(flag);
				if (next.isEmpty()) file.clear("flags");
				else {
					JsonArray array = new JsonArray();
					next.forEach(array::add);
					file.setHeader("flags", array);
				}
				edited(true);
			});
			toggle.setActive(editable);
			row.addChildren(toggle, plain(Component.translatable("ucm.editor.header.flags." + flag)));
		}
		return row;
	}

	private UIElement entities(@Nullable JsonElement value) {
		List<String> ids = new ArrayList<>();
		if (value instanceof JsonPrimitive p && p.isString()) ids.add(p.getAsString());
		else if (value instanceof JsonArray array) {
			for (JsonElement item : array) {
				if (!(item instanceof JsonPrimitive p) || !p.isString()) return raw("entities", value);
				ids.add(p.getAsString());
			}
		} else if (value != null) return raw("entities", value);

		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		UIElement chips = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).gapAll(2));
		for (String id : ids) {
			UIElement chip = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2).height(14).paddingHorizontal(3));
			chip.style(s -> s.background(sprite(16, 1, 0x404040)));
			chip.addChild(white(entityName(id)));
			if (editable) chip.addChild(button(Themes.REMOVE, "ucm.editor.header.entities.remove", () -> {
				List<String> left = new ArrayList<>(ids);
				left.remove(id);
				setEntities(left);
			}));
			chips.addChild(chip);
		}
		if (!ids.isEmpty()) column.addChild(chips);
		if (!editable) {
			if (ids.isEmpty()) column.addChild(plain(Component.translatable("ucm.editor.header.entities.hint")));
			return column;
		}

		Map<String, Component> known = new LinkedHashMap<>();
		BuiltInRegistries.ENTITY_TYPE.keySet().stream().sorted().map(ResourceLocation::toString).forEach(id -> known.put(id, entityName(id)));
		BuiltInRegistries.ENTITY_TYPE.getTagNames().map(tag -> "#" + tag.location()).sorted().forEach(tag -> known.put(tag, Component.literal(tag)));
		ids.forEach(known::remove);

		SearchComponent<String> search = new SearchComponent<>(new SearchComponent.ISearchUI<>() {
			@Override
			public String resultText(String value) {
				return value;
			}

			@Override
			public void onResultSelected(@Nullable String value) {
			}

			@Override
			public void search(String word, IResultHandler<String> find) {
				String typed = word.trim().toLowerCase(Locale.ROOT);
				known.forEach((id, name) -> {
					if (id.contains(typed) || name.getString().toLowerCase(Locale.ROOT).contains(typed)) find.accept(id);
				});
			}
		});
		search.setCandidateUIProvider(UIElementProvider.text(id -> id == null ? Component.translatable("ucm.editor.header.entities.add") : known.getOrDefault(id, Component.literal(id))));
		search.preview.addChild(new Label().setText("ucm.editor.header.entities.add"));
		search.textField.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.header.entities.add")));
		search.setOnValueChanged(picked -> {
			ResourceLocation id = ResourceLocation.tryParse(picked.startsWith("#") ? picked.substring(1) : picked);
			if (id == null || id.getPath().isEmpty() || ids.contains(picked)) return;
			List<String> added = new ArrayList<>(ids);
			added.add(picked);
			setEntities(added);
		});
		search.textField.addEventListener(UIEvents.KEY_DOWN, e -> {
			String typed = search.textField.getValue().trim();
			if (e.keyCode == GLFW.GLFW_KEY_ENTER && typed.indexOf(':') > 0) search.setSelected(typed);
		});
		return column.addChild(search);
	}

	private void setEntities(List<String> ids) {
		flush();
		if (ids.isEmpty()) file.clear("entities");
		else if (ids.size() == 1) file.setHeader("entities", new JsonPrimitive(ids.getFirst()));
		else {
			JsonArray array = new JsonArray();
			ids.forEach(array::add);
			file.setHeader("entities", array);
		}
		edited(true);
	}

	private static Component entityName(String id) {
		ResourceLocation key = ResourceLocation.tryParse(id);
		if (key == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(key)) return Component.literal(id);
		return Component.translatable("ucm.editor.header.entities.entry", id, BuiltInRegistries.ENTITY_TYPE.get(key).getDescription());
	}

	private UIElement types(String key, @Nullable JsonElement value) {
		List<String> parts = new ArrayList<>();
		if (value instanceof JsonObject object) {
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				if (!(entry.getValue() instanceof JsonPrimitive p) || !p.isString()) return raw(key, value);
				parts.add(entry.getKey() + ": " + p.getAsString());
			}
		} else if (value != null) return raw(key, value);

		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.header." + key + ".hint")));
		commitOn(field, String.join(", ", parts), text -> {
			JsonObject types = new JsonObject();
			for (String part : text.split(",")) {
				if (part.isBlank()) continue;
				int colon = part.indexOf(':');
				if (colon < 0) types.addProperty(part.trim(), "any");
				else types.addProperty(part.substring(0, colon).trim(), part.substring(colon + 1).trim());
			}
			if (types.isEmpty()) file.clear(key);
			else file.setHeader(key, types);
		});
		return field;
	}

	private UIElement actions(String path, @Nullable ListOf list) {
		UIElement column = new UIElement().layout(l -> l.paddingLeft(8));
		int size = list == null ? 0 : list.items().size();
		for (int i = 0; i <= size; i++) {
			column.addChild(gap(path, list, i));
			if (i < size) column.addChild(item(path + "[" + i + "]", list.items().get(i)));
		}
		return column;
	}

	private UIElement gap(String listPath, @Nullable ListOf list, int index) {
		UIElement gap = new UIElement();
		boolean empty = list == null || list.items().isEmpty();
		gap.layout(l -> l.height(empty ? 14 : 3).widthPercent(100));
		if (empty) gap.style(s -> s.background(EMPTY_LIST));
		dropTarget(gap, Drag::action, drag -> {
			if (list == null) transfer(drag, new ListOf(new ArrayList<>(List.of(drag.slot()))), listPath, false);
			else transfer(drag, drag.slot(), listPath + "[" + index + "]", true);
		});
		return gap;
	}

	private UIElement item(String path, Slot slot) {
		if (slot instanceof Block block) return block(path, block);
		return raw(path, slot.encode());
	}

	private UIElement block(String path, Block block) {
		ResourceLocation type = block.typeId();
		UIElement body = new UIElement().layout(l -> l.paddingAll(3).gapAll(2).alignSelf(AlignItems.FLEX_START).maxWidthPercent(100));
		body.style(s -> s.background(sprite(0, 2, color(Nodes.category(type)))));
		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
		Label name = white(name(type));
		String desc = "ucm.node." + type.getNamespace() + "." + type.getPath() + ".desc";
		if (Language.getInstance().has(desc)) name.style(s -> s.tooltips(Component.translatable(desc)));
		row.addChild(name);
		if (block.id() != null) row.addChild(white(Component.translatable("ucm.editor.block.id", block.id())));

		boolean collapsed = collapsed(block);
		List<NodeType.Input> lists = new ArrayList<>();
		for (NodeType.Input input : block.nodeType().inputs()) {
			Slot slot = block.inputs().get(input.name());
			if (collapsed || (input.kind() == InputKind.ARGS && slot == null && !editable)) continue;
			if (input.kind() == InputKind.ACTIONS) lists.add(input);
			else row.addChildren(inputName(type, input.name()), value(path + "." + input.name(), slot, input, VALUES));
		}
		if (collapsed) row.addChild(white(Component.translatable("ucm.editor.block.collapsed")));
		body.addChild(row);
		for (NodeType.Input input : lists) {
			body.addChild(inputName(type, input.name()));
			body.addChild(actions(path + "." + input.name(), block.inputs().get(input.name()) instanceof ListOf list ? list : null));
		}
		if (block.meta() != null && block.meta().get("comment") instanceof JsonPrimitive comment) {
			Label note = new Label();
			note.setText(Component.literal(comment.getAsString()));
			note.textStyle(s -> s.textColor(0xE0E0E0).textWrap(TextWrap.WRAP).adaptiveHeight(true));
			body.addChild(note);
		}

		elements.put(path, body);
		body.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.target != body && e.target != row && !(e.target instanceof Label && (e.target.getParent() == row || e.target.getParent() == body))) return;
			e.stopPropagation();
			flush();
			pick(path);
			if (e.button == 1) menu(e, path, block);
			else if (e.button == 0 && editable && !isRoot(path)) {
				body.startDrag(new Drag(block, path), dragTexture(block)).setDragTexture(4, 4, 90, 14);
			}
		});
		return body;
	}

	private UIElement value(String path, @Nullable Slot slot, NodeType.Input input, Predicate<Drag> accepts) {
		UIElement holder;
		if (slot instanceof Block block) holder = block(path, block);
		else if (slot instanceof Raw raw) holder = raw(path, raw.json());
		else if (slot instanceof ListOf list) holder = list(path, list);
		else if (slot instanceof MapOf || input.kind() == InputKind.ARGS) holder = args(path, (MapOf) slot);
		else if (slot instanceof Literal literal && literal.value().isBoolean()) holder = toggle(path, literal.value().getAsBoolean());
		else if (input.kind() == InputKind.ID && input.name().equals("property")) holder = property(path, slot);
		else holder = literal(path, slot, input);
		if (input.kind() == InputKind.VALUE) dropTarget(holder, accepts, drag -> transfer(drag, drag.slot(), path, false));
		return holder;
	}

	private UIElement literal(String path, @Nullable Slot slot, NodeType.Input input) {
		boolean plain = input.kind() == InputKind.NAME || input.kind() == InputKind.ID;
		TextField field = new TextField();
		if (plain) field.setTextRegexValidator("(?!\\$).*");
		else if (input.type() == ValueType.NUMBER) field.setTextRegexValidator("-?[0-9.]*|\\$.*");
		field.textFieldStyle(s -> s.placeholder(Component.literal(input.name())));
		field.layout(l -> l.width(56));
		String text = switch (slot) {
			case Var var -> "$" + var.name();
			case Literal literal when literal.value().isString() -> literal.value().getAsString().startsWith("$") ? "$" + literal.value().getAsString() : literal.value().getAsString();
			case Literal literal -> literal.value().toString();
			case null, default -> "";
		};
		commitOn(field, text, typed -> {
			Slot parsed = plain ? (typed.isEmpty() ? null : new Literal(new JsonPrimitive(typed))) : parse(typed, input.type());
			file.set(path, parsed);
			if (parsed == null) screen.later(this::rebuild);
		});
		return field;
	}

	@Nullable
	private static Slot parse(String text, ValueType type) {
		if (text.isEmpty()) return null;
		if (text.startsWith("$$")) return new Literal(new JsonPrimitive(text.substring(1)));
		if (text.startsWith("$") && Parser.isName(text.substring(1))) return new Var(text.substring(1));
		if (type == ValueType.STRING || type == ValueType.TEXT) return new Literal(new JsonPrimitive(text));
		if (text.equals("true") || text.equals("false")) return new Literal(new JsonPrimitive(Boolean.parseBoolean(text)));
		return new Literal(number(text));
	}

	private static JsonPrimitive number(String text) {
		try {
			return new JsonPrimitive(new BigDecimal(text));
		} catch (NumberFormatException e) {
			return new JsonPrimitive(text);
		}
	}

	private UIElement toggle(String path, boolean on) {
		Switch toggle = new Switch().setOn(on, false);
		toggle.setOnSwitchChanged(value -> {
			flush();
			file.set(path, new Literal(new JsonPrimitive(value)));
			edited(false);
		});
		toggle.setActive(editable);
		return toggle;
	}

	private UIElement property(String path, @Nullable Slot slot) {
		String current = slot instanceof Literal literal ? literal.value().getAsString() : "";
		List<String> ids = new ArrayList<>();
		for (var property : ScriptRegistries.PROPERTIES) ids.add(shortId(ScriptRegistries.PROPERTIES.getKey(property)));
		if (!current.isEmpty() && !ids.contains(current)) ids.add(current);
		Selector<String> selector = new Selector<String>().setCandidates(ids);
		if (!current.isEmpty()) selector.setSelected(current, false);
		selector.setCandidateUIProvider(UIElementProvider.text(id -> {
			if (id == null) return Component.translatable("ucm.editor.property.pick");
			ResourceLocation key = Parser.id(id);
			return key == null ? Component.literal(id) : Component.translatableWithFallback("ucm.property." + key.getNamespace() + "." + key.getPath(), id);
		}));
		selector.setOnValueChanged(picked -> {
			flush();
			file.set(path, new Literal(new JsonPrimitive(picked)));
			edited(false);
		});
		selector.setActive(editable);
		selector.layout(l -> l.width(90));
		return selector;
	}

	private UIElement list(String path, ListOf list) {
		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(2).paddingAll(2));
		row.style(s -> s.background(sprite(16, 1, 0x404040)));
		int size = list.items().size();
		for (int i = 0; i <= size; i++) {
			int index = i;
			UIElement gap = new UIElement().layout(l -> l.width(3).height(14));
			dropTarget(gap, VALUES, drag -> transfer(drag, drag.slot(), path + "[" + index + "]", true));
			row.addChild(gap);
			if (i == size) break;
			String at = path + "[" + i + "]";
			Slot item = list.items().get(i);
			if (editable && !(item instanceof Block)) row.addChild(grip(at, item));
			row.addChild(value(at, item, input(at), VALUES));
			if (editable) row.addChild(button(Themes.REMOVE, "ucm.editor.list.remove", () -> remove(at)));
		}
		if (editable) row.addChild(button(Themes.ADD, "ucm.editor.list.add", () -> {
			file.insert(path, size, new Literal(new JsonPrimitive("")));
			edited(true);
		}));
		return row;
	}

	private UIElement grip(String path, Slot item) {
		UIElement grip = new UIElement().layout(l -> l.width(5).height(12));
		grip.style(s -> s.background(sprite(0, 2, 0x808080)).tooltips(Component.translatable("ucm.editor.list.move")));
		grip.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 0) return;
			e.stopPropagation();
			flush();
			grip.startDrag(new Drag(item, path), dragTexture(item)).setDragTexture(4, 4, 90, 14);
		});
		return grip;
	}

	private UIElement args(String path, @Nullable MapOf map) {
		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		if (map != null) map.entries().forEach((key, slot) -> {
			UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
			TextField name = new TextField().setTextRegexValidator("[a-z0-9_]*");
			name.layout(l -> l.width(50));
			commitOn(name, key, typed -> {
				if (Parser.isName(typed) && file.get(path) instanceof MapOf current && !current.entries().containsKey(typed)) {
					file.edit(() -> rename(current.entries(), key, typed));
				}
				screen.later(this::rebuild);
			});
			row.addChildren(name, value(path + "." + key, slot, input(key), VALUES));
			if (editable) row.addChild(button(Themes.REMOVE, "ucm.editor.arg.remove", () -> remove(map.entries().size() == 1 ? path : path + "." + key)));
			column.addChild(row);
		});
		if (editable) column.addChild(button(Themes.ADD, "ucm.editor.arg.add", () -> screen.prompt("ucm.editor.arg.name", "", "[a-z0-9_]*", name -> {
			if (!Parser.isName(name)) return;
			Slot empty = new Literal(new JsonPrimitive(""));
			if (file.get(path) instanceof MapOf current) {
				if (current.entries().containsKey(name)) return;
				file.set(path + "." + name, empty);
			} else file.set(path, new MapOf(new LinkedHashMap<>(Map.of(name, empty))));
			edited(true);
		})));
		return column;
	}

	private static void rename(Map<String, Slot> entries, String from, String to) {
		Map<String, Slot> copy = new LinkedHashMap<>(entries);
		entries.clear();
		copy.forEach((key, slot) -> entries.put(key.equals(from) ? to : key, slot));
	}

	private Button button(IGuiTexture icon, String tooltip, Runnable click) {
		Button button = new Button().noText().addPreIcon(icon);
		button.layout(l -> l.width(14));
		button.style(s -> s.tooltips(Component.translatable(tooltip)));
		button.setOnClick(e -> {
			flush();
			screen.later(click);
		});
		return button;
	}

	private UIElement raw(String path, JsonElement json) {
		Label label = white(Component.translatable("ucm.editor.raw", json.toString()));
		label.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveWidth(false));
		label.layout(l -> l.paddingAll(3).maxWidth(260));
		label.style(s -> s.background(sprite(0, 2, 0x707070)));
		elements.put(path, label);
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			e.stopPropagation();
			flush();
			pick(path);
		});
		return label;
	}

	private void commitOn(TextField field, String text, Consumer<String> commit) {
		field.setText(text, false);
		field.setActive(editable);
		field.setTextResponder(typed -> pending = () -> {
			commit.accept(typed);
			edited(false);
		});
		field.addEventListener(UIEvents.BLUR, e -> flush());
		field.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode == GLFW.GLFW_KEY_ENTER) flush();
		});
	}

	private void dropTarget(UIElement target, Predicate<Drag> accepts, Consumer<Drag> drop) {
		if (!editable) return;
		targets.add(target);
		target.addEventListener(UIEvents.DRAG_ENTER, e -> {
			if (e.dragHandler.draggingObject instanceof Drag drag && accepts.test(drag) && nearest(e.target) == target) target.style(s -> s.overlay(DROP));
		}, true);
		target.addEventListener(UIEvents.DRAG_LEAVE, e -> {
			if (e.relatedTarget == null || nearest(e.relatedTarget) != target) target.style(s -> s.overlay(IGuiTexture.EMPTY));
		}, true);
		target.addEventListener(UIEvents.DRAG_PERFORM, e -> {
			if (!(e.dragHandler.draggingObject instanceof Drag drag) || !accepts.test(drag)) return;
			e.stopPropagation();
			target.style(s -> s.overlay(IGuiTexture.EMPTY));
			drop.accept(drag);
		});
	}

	@Nullable
	private UIElement nearest(@Nullable UIElement element) {
		for (UIElement at = element; at != null; at = at.getParent()) {
			if (targets.contains(at)) return at;
		}
		return null;
	}

	private void transfer(Drag drag, Slot slot, String to, boolean insert) {
		String from = drag.from();
		if (from != null && (inside(to, from) || isRoot(from))) return;
		if (isRoot(to)) {
			if (from != null) return;
			file.set(to, slot);
			edited(true);
			return;
		}
		Place source = from == null ? null : place(from);
		Place dest = place(to);
		file.edit(() -> {
			int index = dest.index();
			if (source != null) {
				source.take();
				if (source.list() == dest.list() && source.index() < index) index--;
			}
			if (dest.list() == null) dest.map().put(dest.key(), slot);
			else if (insert) dest.list().add(index, slot);
			else dest.list().set(index, slot);
		});
		selected = null;
		edited(true);
	}

	private record Place(@Nullable List<Slot> list, @Nullable Map<String, Slot> map, int index, String key) {
		void take() {
			if (list != null) list.remove(index);
			else map.remove(key);
		}
	}

	private Place place(String path) {
		if (path.endsWith("]")) {
			int open = path.lastIndexOf('[');
			ListOf list = (ListOf) file.get(path.substring(0, open));
			return new Place(list.items(), null, Integer.parseInt(path.substring(open + 1, path.length() - 1)), "");
		}
		int dot = path.lastIndexOf('.');
		Slot parent = file.get(path.substring(0, dot));
		Map<String, Slot> map = parent instanceof Block block ? block.inputs() : ((MapOf) parent).entries();
		return new Place(null, map, -1, path.substring(dot + 1));
	}

	private void menu(UIEvent e, String path, Block block) {
		TreeBuilder.Menu menu = TreeBuilder.Menu.start();
		if (editable) {
			if (path.endsWith("]")) menu.leaf("ucm.editor.block.duplicate", () -> duplicate(path, block));
			menu.leaf("ucm.editor.block.delete", () -> remove(path));
			boolean collapsed = collapsed(block);
			menu.leaf(collapsed ? "ucm.editor.block.expand" : "ucm.editor.block.collapse", () -> meta(block, "collapsed", collapsed ? null : new JsonPrimitive(true)));
			String comment = block.meta() != null && block.meta().get("comment") instanceof JsonPrimitive p ? p.getAsString() : "";
			menu.leaf("ucm.editor.block.comment", () -> screen.prompt("ucm.editor.block.comment", comment, ".*",
				text -> meta(block, "comment", text.isEmpty() ? null : new JsonPrimitive(text))));
			menu.leaf("ucm.editor.block.set_id", () -> screen.prompt("ucm.editor.block.set_id", block.id() == null ? "" : block.id(), "[a-z0-9_.-]*", text -> {
				file.edit(() -> block.setId(text.isEmpty() ? null : text));
				edited(true);
			}));
		} else {
			if (block.id() != null) menu.leaf("ucm.editor.block.override", () -> override(block));
			menu.leaf("ucm.editor.copy_to_pack", screen::copyToPack);
		}
		UIElement root = getModularUI().ui.rootElement;
		Vector2f at = root.worldToLocalLayoutOffset(new Vector2f(e.x, e.y));
		root.addChild(new Menu<>(menu.build(), TreeBuilder.Menu::uiProvider)
			.setHoverTextureProvider(TreeBuilder.Menu::hoverTextureProvider)
			.setOnNodeClicked(node -> {
				if (node.isLeaf() && node.getContent() != null) screen.later(node.getContent());
			})
			.layout(l -> {
				l.left(at.x);
				l.top(at.y);
			}));
	}

	private void duplicate(String path, Block block) {
		int open = path.lastIndexOf('[');
		file.insert(path.substring(0, open), Integer.parseInt(path.substring(open + 1, path.length() - 1)) + 1, Slot.decode(block.encode().deepCopy(), InputKind.VALUE));
		edited(true);
	}

	private void meta(Block block, String key, @Nullable JsonElement value) {
		file.edit(() -> {
			JsonObject meta = block.meta() == null ? new JsonObject() : block.meta().deepCopy();
			if (value == null) meta.remove(key);
			else meta.add(key, value);
			block.setMeta(meta.isEmpty() ? null : meta);
		});
		edited(true);
	}

	private void override(Block block) {
		JsonObject json = new JsonObject();
		json.addProperty("target", fileId + "#" + block.id());
		json.add("replace", block.encode().deepCopy());
		screen.open(fileId.getNamespace() + ":overrides/" + fileId.getPath() + "/" + block.id(), EditorFiles.pretty(json));
	}

	IGuiTexture dragTexture(Slot slot) {
		if (slot instanceof Block block) return new GuiTextureGroup(sprite(0, 2, color(Nodes.category(block.typeId()))), new TextTexture(name(block.typeId()).getString()));
		return new GuiTextureGroup(sprite(0, 2, 0x707070), new TextTexture(slot.encode().toString()));
	}

	static IGuiTexture sprite(int u, int border, int color) {
		return SpriteTexture.of(Themes.SHEET).setSprite(u, 0, 16, 16).setBorder(border).setColor(0xFF000000 | color);
	}

	static int color(String category) {
		return COLORS.getOrDefault(category, 0x808080);
	}

	static Component name(ResourceLocation type) {
		return Component.translatableWithFallback("ucm.node." + type.getNamespace() + "." + type.getPath(), type.toString());
	}

	static Label white(Component text) {
		Label label = new Label();
		label.setText(text);
		label.textStyle(s -> s.textColor(0xFFFFFF).textShadow(true).adaptiveWidth(true).adaptiveHeight(true));
		return label;
	}

	private static Label plain(Component text) {
		Label label = new Label();
		label.setText(text);
		label.textStyle(s -> s.adaptiveWidth(true).adaptiveHeight(true));
		return label;
	}

	private static Label inputName(ResourceLocation type, String name) {
		return inputName(Component.translatableWithFallback("ucm.node." + type.getNamespace() + "." + type.getPath() + "." + name, name));
	}

	private static Label inputName(Component name) {
		Label label = white(name);
		label.textStyle(s -> s.textColor(0xD0D0D0));
		return label;
	}

	private static NodeType.Input input(String name) {
		return new NodeType.Input(name, InputKind.VALUE, ValueType.ANY, false, null);
	}

	private static NodeType.Input condition(String name) {
		return new NodeType.Input(name, InputKind.VALUE, ValueType.BOOLEAN, false, null);
	}

	private static boolean collapsed(Block block) {
		return block.meta() != null && block.meta().get("collapsed") instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean();
	}

	private static String shortId(ResourceLocation id) {
		return id.getNamespace().equals(Constants.MOD_ID) ? id.getPath() : id.toString();
	}

	private static boolean isRoot(String path) {
		return path.indexOf('.') < 0 && path.indexOf('[') < 0;
	}

	private static boolean inside(String path, String parent) {
		if (!path.startsWith(parent)) return false;
		return path.length() == parent.length() || path.charAt(parent.length()) == '.' || path.charAt(parent.length()) == '[';
	}

	@Nullable
	private static String parent(String path) {
		int cut = path.endsWith("]") ? path.lastIndexOf('[') : path.lastIndexOf('.');
		return cut < 0 ? null : path.substring(0, cut);
	}
}
