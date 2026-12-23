package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.editor.model.Slot.ListOf;
import com.alexander.ucm.editor.model.Slot.Literal;
import com.alexander.ucm.editor.model.Slot.MapOf;
import com.alexander.ucm.editor.model.Slot.Raw;
import com.alexander.ucm.editor.model.Slot.Var;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NodeType.InputKind;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Nodes;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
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
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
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
import java.util.function.Supplier;

class BlockView extends ScrollerView {
	private static final IGuiTexture OUTLINE = sprite(32, 1, 0xFFFFFF);
	private static final IGuiTexture ERROR = new GuiTextureGroup(new ColorRectTexture(0x60FF2020), sprite(32, 1, 0xFF3030));
	private static final IGuiTexture ERROR_PICKED = new GuiTextureGroup(ERROR, OUTLINE);
	private static final IGuiTexture DROP = sprite(48, 0, 0xFFFFA0);
	private static final IGuiTexture EMPTY_LIST = sprite(64, 2, 0xE0E0E0);
	private static final Set<String> ACTION_ROOTS = Set.of("actions", "body");
	static final String FOLD = "advanced";
	private static final Set<String> FOLDED = Set.of("selector", "activity", "flags", "replaceable", "pause_brain");
	private static final Predicate<Drag> VALUES = drag -> !(drag.slot() instanceof Block block && block.nodeType().isAction());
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
		Map.entry("combat", 0x46505E),
		Map.entry("ai", 0x6A8F3C),
		Map.entry("effects", 0x8A5A3C),
		Map.entry("variables", 0x7A7A9A));

	record Drag(Slot slot, @Nullable String from) {
		boolean acts() {
			return slot instanceof Block block && block.nodeType().acts();
		}
	}

	final EditorScreen screen;
	final Map<String, UIElement> elements = new HashMap<>();
	final Map<String, UIElement> fields = new HashMap<>();
	final Map<String, Runnable> removers = new HashMap<>();
	private final Map<String, Supplier<List<Component>>> infos = new HashMap<>();
	private final Map<String, List<Component>> shown = new HashMap<>();
	private List<LoadError> errors = List.of();
	private final Set<UIElement> targets = new HashSet<>();
	private final Map<UIElement, IGuiTexture> overlays = new HashMap<>();
	ScriptFile file;
	private ResourceLocation fileId;
	private boolean editable;
	boolean advanced;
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
		for (String at = select; at != null; at = parent(at)) {
			if (!elements.containsKey(at)) continue;
			pick(at);
			scrollTo(elements.get(at));
			return;
		}
	}

	boolean editable() {
		return editable;
	}

	void rebuild() {
		clearAllScrollViewChildren();
		elements.clear();
		fields.clear();
		removers.clear();
		infos.clear();
		targets.clear();
		overlays.clear();
		if (file.kind() != ScriptFile.Kind.OTHER) addScrollViewChild(plain(Component.translatable("ucm.editor.hover")));
		addScrollViewChild(switch (file.kind()) {
			case DATA -> new DataForm(this).form();
			case AI -> new AiForm(this).form();
			default -> new Header(this).form();
		});
		Map<String, Slot> roots = file.roots();
		if (file.kind() == ScriptFile.Kind.GOAL) goal(roots);
		else roots.forEach((name, slot) -> {
			addScrollViewChild(section(name));
			if (ACTION_ROOTS.contains(name)) addScrollViewChild(actions(name, slot instanceof ListOf list ? list : null));
			else addScrollViewChild(value(name, slot, input(name), name.equals("replace") ? drag -> true : VALUES));
		});
		if (file.kind() == ScriptFile.Kind.FUNCTION && !roots.containsKey("result") && !roots.containsKey("value")) {
			addScrollViewChild(section("result"));
			addScrollViewChild(value("result", null, input("result"), VALUES));
		}
		if (!elements.containsKey(selected)) selected = null;
		mark(errors);
		elements.forEach(this::watch);
		fields.forEach(this::watch);
	}

	void mark(List<LoadError> errors) {
		this.errors = errors;
		shown.clear();
		for (LoadError error : errors) {
			for (String at = error.path(); at != null; at = parent(at)) {
				if (folded(at)) at = FOLD;
				if (!elements.containsKey(at) && !fields.containsKey(at)) continue;
				shown.computeIfAbsent(at, key -> new ArrayList<>()).add(Component.literal(error.message()).withStyle(ChatFormatting.RED));
				break;
			}
		}
	}

	private void watch(String path, UIElement element) {
		IGuiTexture overlay = DynamicTexture.of(() -> path.equals(selected) ? shown.containsKey(path) ? ERROR_PICKED : OUTLINE : shown.containsKey(path) ? ERROR : IGuiTexture.EMPTY);
		overlays.put(element, overlay);
		element.style(s -> s.overlay(overlay));
		explain(element, path, infos.getOrDefault(path, List::of));
	}

	private void explain(UIElement element, String path, Supplier<List<Component>> info) {
		element.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
			List<Component> lines = new ArrayList<>(shown.getOrDefault(path, List.of()));
			lines.addAll(info.get());
			if (!lines.isEmpty()) e.hoverTooltips = new HoverTooltips(lines, null, null, null);
		});
	}

	Component where(String path) {
		String input = null;
		for (String at = path; at != null; at = parent(at)) {
			if (file.find(at) instanceof Block block) {
				Component name = name(block.typeId());
				NodeType.Input into = input == null ? null : block.nodeType().input(input);
				Component label = into == null ? null : label(block.typeId(), into);
				return label == null || label.getString().isEmpty() ? name : Component.translatable("ucm.editor.error.place", name, label);
			}
			input = at.endsWith("]") ? null : at.substring(at.lastIndexOf('.') + 1);
		}
		return Component.literal(path);
	}

	private boolean folded(String path) {
		return !advanced && file.kind() == ScriptFile.Kind.GOAL && FOLDED.contains(path);
	}

	private Label section(String key) {
		Label label = named(plain(Component.empty()), folder(), key);
		label.layout(l -> l.marginTop(3));
		return label;
	}

	private static Label named(Label label, String folder, String key) {
		label.setText(Component.translatable("ucm.editor." + folder + "." + key));
		label.style(s -> s.tooltips(Header.help(folder, key)));
		return label;
	}

	private String folder() {
		return fileId.getPath().substring(0, fileId.getPath().indexOf('/'));
	}

	private void goal(Map<String, Slot> roots) {
		for (String name : List.of("can_start", "can_continue")) {
			addScrollViewChild(section(name));
			addScrollViewChild(value(name, roots.get(name), condition(name), VALUES));
		}
		Slot phases = roots.get("phases");
		for (String name : List.of("start", "tick", "stop")) {
			if (phases != null && !name.equals("stop") && !roots.containsKey(name)) continue;
			addScrollViewChild(section(name));
			addScrollViewChild(actions(name, roots.get(name) instanceof ListOf list ? list : null));
		}

		addScrollViewChild(section("phases"));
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
		row.addChildren(stepName("name"), phaseField(path, "name", phase.entries().get("name"), ".*"));
		row.addChildren(stepName("duration"), phaseField(path, "duration", phase.entries().get("duration"), "[0-9.]*"));
		Switch windup = new Switch().setOn(phase.entries().get("windup") instanceof Raw raw && raw.encode().equals(new JsonPrimitive(true)), false);
		windup.setOnSwitchChanged(on -> {
			flush();
			file.set(path + ".windup", on ? new Raw(new JsonPrimitive(true)) : null);
			edited(false);
		});
		windup.setActive(editable);
		row.addChildren(stepName("windup"), windup);
		if (editable) {
			if (index > 0) row.addChild(button(Themes.UP, "ucm.editor.phase.up", () -> movePhase(index, index - 1)));
			if (index < count - 1) row.addChild(button(Themes.DOWN, "ucm.editor.phase.down", () -> movePhase(index, index + 1)));
			row.addChild(button(Themes.REMOVE, "ucm.editor.phase.remove", () -> remove(path)));
		}
		frame.addChild(row);

		frame.addChildren(stepName("until"), value(path + ".until", phase.entries().get("until"), condition("until"), VALUES));
		for (String name : List.of("start", "tick")) {
			frame.addChildren(stepName(name), actions(path + "." + name, phase.entries().get(name) instanceof ListOf list ? list : null));
		}
		return frame;
	}

	private static Label stepName(String key) {
		return named(inputName(Component.empty()), "phases", key);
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
			if (!folded(at)) continue;
			advanced = true;
			rebuild();
		}
		for (String at = path; at != null; at = parent(at)) {
			UIElement field = fields.get(at);
			if (field == null && !elements.containsKey(at)) continue;
			if (field == null) pick(at);
			scrollTo(field == null ? elements.get(at) : field);
			if (field instanceof IdSearch search) search.addEventListener(UIEvents.TICK, e -> {
				search.removeEventListener(UIEvents.TICK, e.currentListener);
				search.textField.focus();
			});
			else if (field != null) field.focus();
			return;
		}
	}

	private void scrollTo(UIElement element) {
		float range = getContainerHeight() - viewPort.getContentHeight();
		if (range > 0) verticalScroller.setValue(Math.clamp((element.getPositionY() - viewContainer.getPositionY()) / range, 0, 1), true);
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
		if (removers.containsKey(path)) removers.get(path).run();
		else file.clear(path);
		selected = null;
		edited(true);
	}

	void edited(boolean rebuild) {
		screen.blocksEdited(rebuild);
		if (rebuild) screen.later(this::rebuild);
	}

	private void pick(@Nullable String path) {
		selected = path;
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
		int size = list == null ? 0 : list.items().size();
		boolean box = size == 0 || editable && index == size;
		gap.layout(l -> l.height(box ? 14 : 3).widthPercent(100));
		if (box) gap.style(s -> s.background(EMPTY_LIST));
		if (box && editable) {
			Label hint = white(Component.translatable(size == 0 ? "ucm.editor.actions.empty" : "ucm.editor.actions.more"));
			boolean onWhite = EditorTheme.current() == EditorTheme.LIGHT && !listPath.contains("[");
			hint.textStyle(s -> s.textColor(onWhite ? EditorTheme.LIGHT.faded : 0xE0E0E0).textShadow(!onWhite));
			gap.layout(l -> l.paddingLeft(4).paddingTop(3));
			gap.addChild(hint);
		}
		if (index == size) gap.setId(listPath + "_end");
		dropTarget(gap, Drag::acts, drag -> {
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
		int color = color(Nodes.category(type));
		body.style(s -> s.background(sprite(0, 2, shaded(path) ? FastColor.ARGB32.multiply(0xFF000000 | color, 0xFFB8B8B8) : color)));
		String key = "ucm.node." + type.getNamespace() + "." + type.getPath();
		boolean sign = Language.getInstance().has(key + ".sign");
		Label name = white(sign ? Component.translatable(key + ".sign") : Component.translatableWithFallback(key + ".short", name(type).getString()));
		explain(name, path, () -> Language.getInstance().has(key + ".desc") ? List.of(name(type), Component.translatable(key + ".desc").withStyle(ChatFormatting.GRAY)) : List.of(name(type)));
		List<UIElement> rows = new ArrayList<>(List.of(row()));
		UIElement row = rows.getFirst();
		List<UIElement> pairs = new ArrayList<>();
		boolean collapsed = collapsed(block);
		if (!sign || collapsed) row.addChild(name);
		if (block.id() != null) row.addChild(white(Component.translatable("ucm.editor.block.id", block.id())));

		List<NodeType.Input> lists = new ArrayList<>();
		boolean full = false;
		for (NodeType.Input declared : block.nodeType().inputs()) {
			NodeType.Input input = typed(block, declared);
			Slot slot = block.inputs().get(input.name());
			if (collapsed || (input.kind() == InputKind.ARGS && slot == null && !editable)) continue;
			if (input.kind() == InputKind.ACTIONS) {
				lists.add(input);
				continue;
			}
			boolean deep = Block.depth(slot) > 1;
			boolean apart = deep || full && !sign;
			if (apart && !row.getChildren().isEmpty()) {
				row = row();
				if (!sign) row.layout(l -> l.paddingLeft(8));
				rows.add(row);
			}
			full = deep;
			if (sign && input == block.nodeType().inputs().getLast()) row.addChild(name);
			UIElement pair = row().addChildren(inputName(type, input, slot == null), value(path + "." + input.name(), slot, input, VALUES));
			pair.layout(l -> l.maxWidthPercent(100));
			pairs.add(pair);
			row.addChild(pair);
		}
		if (collapsed) row.addChild(white(Component.translatable("ucm.editor.block.collapsed")));
		rows.forEach(body::addChild);
		for (NodeType.Input input : lists) {
			Slot slot = block.inputs().get(input.name());
			body.addChild(inputName(type, input, slot == null));
			body.addChild(actions(path + "." + input.name(), slot instanceof ListOf list ? list : null));
		}
		if (block.meta() != null && block.meta().get("comment") instanceof JsonPrimitive comment) {
			Label note = new Label();
			note.setText(Component.literal(comment.getAsString()));
			note.textStyle(s -> s.textColor(0xE0E0E0).textWrap(TextWrap.WRAP).adaptiveHeight(true));
			body.addChild(note);
		}

		body.setId("block_" + type.getPath());
		elements.put(path, body);
		body.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			UIElement at = e.target instanceof Label ? e.target.getParent() : e.target;
			if (at != body && !rows.contains(at) && !pairs.contains(at)) return;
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

	private static UIElement row() {
		return new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
	}

	private boolean shaded(String path) {
		for (String at = parent(path); at != null; at = parent(at)) {
			if (!(file.find(at) instanceof Block outer)) continue;
			Block inner = (Block) file.find(path);
			return Nodes.category(outer.typeId()).equals(Nodes.category(inner.typeId())) && !shaded(at);
		}
		return false;
	}

	private static NodeType.Input typed(Block block, NodeType.Input input) {
		Property property = block.property();
		if (property == null || input.kind() != InputKind.VALUE) return input;
		ValueType type = input.name().equals("of") ? property.owner() : input.name().equals("value") ? property.type() : input.type();
		return new NodeType.Input(input.name(), input.kind(), type, input.required(), input.fallback(), input.ids());
	}

	private UIElement value(String path, @Nullable Slot slot, NodeType.Input input, Predicate<Drag> accepts) {
		UIElement holder;
		if (slot instanceof Block block) holder = block(path, block);
		else if (slot instanceof Raw raw) holder = raw(path, raw.json());
		else if (slot instanceof ListOf list) holder = list(path, list);
		else if (slot instanceof MapOf || input.kind() == InputKind.ARGS) holder = args(path, (MapOf) slot);
		else if (slot instanceof Literal literal && literal.value().isBoolean()) holder = toggle(path, literal.value().getAsBoolean());
		else if (input.ids() != null) holder = ids(path, slot, input);
		else holder = literal(path, slot, input);
		if (input.kind() == InputKind.VALUE) dropTarget(holder, accepts, drag -> {
			Slot now = file.find(path);
			boolean keeps = drag.from() == null && drag.slot() instanceof Block && (now instanceof Block || now instanceof Var);
			Block around = keeps ? Block.around((Block) drag.slot(), now, screen::variableType) : null;
			transfer(drag, around == null ? drag.slot() : around, path, false);
		});
		return holder;
	}

	private UIElement literal(String path, @Nullable Slot slot, NodeType.Input input) {
		boolean plain = input.kind() == InputKind.NAME || input.kind() == InputKind.ID;
		TextField field = new TextField();
		if (plain) field.setTextRegexValidator("(?!\\$).*");
		else if (input.type() == ValueType.NUMBER) field.setTextRegexValidator("-?[0-9.]*|\\$.*");
		field.textFieldStyle(s -> s.placeholder(placeholder(input)));
		field.layout(l -> l.width(56));
		infos.put(path, () -> {
			Component variable = field.getValue().startsWith("$") ? screen.variable(field.getValue()) : null;
			return variable == null ? List.of() : List.of(variable);
		});
		commitOn(field, text(slot), typed -> {
			Slot parsed = slot(input, typed);
			file.set(path, parsed);
			if (parsed == null) screen.later(this::rebuild);
		});
		field.setId(path);
		fields.put(path, field);
		return field;
	}

	private static Component placeholder(NodeType.Input input) {
		if (input.fallback() != null) return Component.literal(input.fallback().getAsString());
		return input.kind() == InputKind.VALUE ? typeName(input.type()) : Component.translatable("ucm.editor.input." + input.kind().name().toLowerCase(Locale.ROOT));
	}

	static Component typeName(ValueType type) {
		return Component.translatable("ucm.type." + (type.isList() ? "list" : type));
	}

	private static String text(@Nullable Slot slot) {
		return switch (slot) {
			case Var var -> "$" + var.name();
			case Literal literal when literal.value().isString() -> literal.value().getAsString().startsWith("$") ? "$" + literal.value().getAsString() : literal.value().getAsString();
			case Literal literal -> literal.value().toString();
			case null, default -> "";
		};
	}

	@Nullable
	private static Slot slot(NodeType.Input input, String typed) {
		if (input.kind() == InputKind.NAME || input.kind() == InputKind.ID) return typed.isEmpty() ? null : new Literal(new JsonPrimitive(typed));
		return parse(typed, input.type());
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

	static JsonPrimitive number(String text) {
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
		toggle.setId(path);
		fields.put(path, toggle);
		return toggle;
	}

	private UIElement ids(String path, @Nullable Slot slot, NodeType.Input input) {
		IdSearch search = new IdSearch(IdSearch.known(input.ids()), input.fallback() == null ? Component.translatable("ucm.editor.id.pick") : placeholder(input),
			input.ids() == IdKind.PROPERTY ? IdSearch::property : id -> List.of());
		infos.put(path, () -> input.ids() == IdKind.PROPERTY && search.getValue() != null ? IdSearch.property(search.getValue()) : List.of());
		if (input.kind() != InputKind.VALUE) search.textField.setTextRegexValidator("(?!\\$).*");
		String current = text(slot);
		if (!current.isEmpty()) search.setSelected(current, false);
		search.setOnValueChanged(picked -> {
			flush();
			Slot parsed = slot(input, picked);
			file.set(path, parsed);
			edited(parsed == null || input.ids() == IdKind.PROPERTY);
		});
		search.setActive(editable);
		search.layout(l -> l.width(120)).setId(path);
		fields.put(path, search);
		return search;
	}

	private UIElement list(String path, ListOf list) {
		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(2).paddingAll(2));
		row.style(s -> s.background(sprite(16, 1, 0x404040)));
		elements.put(path, row);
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
		UIElement column = new UIElement().layout(l -> l.gapAll(2)).setId(path);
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

	Button button(IGuiTexture icon, String tooltip, Runnable click) {
		Button button = new Button().noText().addPreIcon(icon);
		button.layout(l -> l.width(14));
		button.style(s -> s.tooltips(Component.translatable(tooltip)));
		button.setOnClick(e -> {
			flush();
			screen.later(click);
		});
		return button;
	}

	UIElement raw(String path, JsonElement json) {
		Component text = Component.translatable("ucm.editor.raw", json.toString()).withStyle(s -> s.withFont(EditorTheme.current().font));
		Label label = white(text);
		label.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveWidth(false));
		label.layout(l -> l.paddingAll(3).width(Math.min(260, Minecraft.getInstance().font.width(text) + 8)));
		label.style(s -> s.background(sprite(0, 2, 0x707070)));
		elements.put(path, label);
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			e.stopPropagation();
			flush();
			pick(path);
		});
		return label;
	}

	void commitOn(TextField field, String text, Consumer<String> commit) {
		field.setText(text, false);
		field.setActive(editable);
		tint(field, text);
		field.setTextResponder(typed -> {
			tint(field, typed);
			pend(typed, commit);
		});
		field.addEventListener(UIEvents.BLUR, e -> flush());
		field.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode == GLFW.GLFW_KEY_ENTER) flush();
		});
	}

	private static void tint(TextField field, String text) {
		EditorTheme theme = EditorTheme.current();
		field.textFieldStyle(s -> s.textColor(text.startsWith("$") ? 0xFF000000 | theme.syntax.variable() : theme.text));
	}

	void commitUntouched(TextField field, Consumer<String> commit) {
		if (editable) field.addEventListener(UIEvents.FOCUS, e -> pend(field.getValue(), commit));
	}

	void pend(String typed, Consumer<String> commit) {
		pending = () -> {
			String before = file.encode().toString();
			commit.accept(typed);
			if (!file.encode().toString().equals(before)) edited(false);
		};
	}

	private void dropTarget(UIElement target, Predicate<Drag> accepts, Consumer<Drag> drop) {
		if (!editable) return;
		targets.add(target);
		target.addEventListener(UIEvents.DRAG_ENTER, e -> {
			if (e.dragHandler.draggingObject instanceof Drag drag && accepts.test(drag) && nearest(e.target) == target) target.style(s -> s.overlay(DROP));
		}, true);
		target.addEventListener(UIEvents.DRAG_LEAVE, e -> {
			if (e.relatedTarget == null || nearest(e.relatedTarget) != target) target.style(s -> s.overlay(overlays.getOrDefault(target, IGuiTexture.EMPTY)));
		}, true);
		target.addEventListener(UIEvents.DRAG_PERFORM, e -> {
			if (!(e.dragHandler.draggingObject instanceof Drag drag) || !accepts.test(drag)) return;
			e.stopPropagation();
			target.style(s -> s.overlay(overlays.getOrDefault(target, IGuiTexture.EMPTY)));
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
			menu.leaf(Component.translatable("ucm.editor.copy_to_pack", PackPicker.name(EditorClient.pack, false)), screen::copyToPack);
		}
		UIElement root = getModularUI().ui.rootElement;
		Vector2f at = root.worldToLocalLayoutOffset(new Vector2f(e.x, e.y));
		root.addChild(new Menu<>(menu.build(), TreeBuilder.Menu::uiProvider)
			.setHoverTextureProvider(Themes::menuHover)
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

	static Label plain(Component text) {
		Label label = new Label();
		label.setText(text);
		label.textStyle(s -> s.adaptiveWidth(true).adaptiveHeight(true));
		return label;
	}

	private static Label inputName(ResourceLocation type, NodeType.Input input, boolean empty) {
		Component name = label(type, input);
		if (!input.required() || !empty || name.getString().isEmpty()) return inputName(name);
		Label label = inputName(name.copy().append("*"));
		label.style(s -> s.tooltips(Component.translatable("ucm.editor.input.required")));
		return label;
	}

	private static Component label(ResourceLocation type, NodeType.Input input) {
		return Component.translatableWithFallback("ucm.node." + type.getNamespace() + "." + type.getPath() + "." + input.name(), input.name());
	}

	private static Label inputName(Component name) {
		Label label = white(name);
		label.textStyle(s -> s.textColor(0xD0D0D0));
		return label;
	}

	private static NodeType.Input input(String name) {
		return new NodeType.Input(name, InputKind.VALUE, ValueType.ANY, false, null, null);
	}

	private static NodeType.Input condition(String name) {
		return new NodeType.Input(name, InputKind.VALUE, ValueType.BOOLEAN, false, null, null);
	}

	private static boolean collapsed(Block block) {
		return block.meta() != null && block.meta().get("collapsed") instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean();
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
