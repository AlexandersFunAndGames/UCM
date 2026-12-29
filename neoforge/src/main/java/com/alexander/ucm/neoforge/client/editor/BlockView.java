package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.anim.molang.MolangBlocks;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.editor.model.Slot.ListOf;
import com.alexander.ucm.editor.model.Slot.Literal;
import com.alexander.ucm.editor.model.Slot.MapOf;
import com.alexander.ucm.editor.model.Slot.Raw;
import com.alexander.ucm.editor.model.Slot.Var;
import com.alexander.ucm.neoforge.client.editor.anim.Popup;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NodeType.InputKind;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Nodes;
import com.google.gson.JsonElement;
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
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scroller;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

class BlockView extends ScrollerView {
	private static final IGuiTexture OUTLINE = sprite(32, 1, 0xFFFFFF);
	private static final IGuiTexture ERROR = new GuiTextureGroup(new ColorRectTexture(0x60FF2020), sprite(32, 1, EditorTheme.ERROR));
	private static final IGuiTexture ERROR_PICKED = new GuiTextureGroup(ERROR, OUTLINE);
	private static final IGuiTexture EMPTY_LIST = sprite(64, 2, 0xE0E0E0);
	static final String FOLD = "advanced";
	private static final Set<String> FOLDED = Set.of("selector", "activity", "flags", "replaceable", "pause_brain");
	// no red here, red marks errors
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
	}

	final BlockHost host;
	final BlockClipboard clipboard = new BlockClipboard(this);
	private final BlockVariables variables = new BlockVariables(this);
	final BlockDrops drops = new BlockDrops(this);
	final BlockList blockList = new BlockList(this);
	final OverrideMenu overrides = new OverrideMenu(this);
	final Map<String, UIElement> elements = new HashMap<>();
	final Map<String, UIElement> fields = new HashMap<>();
	final Map<String, Runnable> removers = new HashMap<>();
	@Nullable
	Consumer<InputConstants.Key> listening;
	private final Map<String, Supplier<List<Component>>> infos = new HashMap<>();
	private final Map<String, List<Component>> errorLines = new HashMap<>();
	private List<LoadError> errors = List.of();
	final Map<UIElement, IGuiTexture> overlays = new HashMap<>();
	private final Map<UIElement, UIEventListener> tips = new HashMap<>();
	ScriptFile file;
	Schema schema;
	private boolean editable;
	boolean advanced;
	@Nullable
	String selected;
	@Nullable
	private Component refusal;
	@Nullable
	Runnable pending;

	BlockView(BlockHost host) {
		this.host = host;
		layout(l -> l.flex(1));
		addChild(blockList);
		// a search's text field has no layout until focused
		viewContainer.addEventListener(UIEvents.FOCUS_IN, e -> bringIntoView(e.target.getParent() instanceof IdSearch search ? search : e.target));
	}

	void show(ScriptFile file, Schema schema, boolean editable, @Nullable String select) {
		this.file = file;
		this.schema = schema;
		this.editable = editable;
		pending = null;
		rebuild();
		for (String at = select == null ? null : file.path(select); at != null; at = parent(at)) {
			if (!elements.containsKey(at)) continue;
			pick(at);
			scrollTo(elements.get(at));
			return;
		}
	}

	boolean editable() {
		return editable;
	}

	boolean heard(@Nullable InputConstants.Key key) {
		Consumer<InputConstants.Key> listener = listening;
		if (listener == null) return false;
		listening = null;
		listener.accept(key);
		return true;
	}

	void rebuild() {
		Popup.close();
		listening = null;
		clearAllScrollViewChildren();
		elements.clear();
		fields.clear();
		removers.clear();
		infos.clear();
		drops.clear();
		blockList.clear();
		overrides.clear();
		overlays.clear();
		tips.clear();
		if (file.kind() != ScriptFile.Kind.OTHER) {
			Label hint = plain(Component.translatable("ucm.editor.hover"));
			hint.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.WRAP));
			addScrollViewChild(hint);
		}
		if (file.kind() != ScriptFile.Kind.ROW && file.kind() != ScriptFile.Kind.FORMULA) addScrollViewChild(switch (file.kind()) {
			case DATA -> new DataForm(this).form();
			case TABLE -> new TableForm(this).form();
			case TYPE -> new TypeForm(this).form();
			case AI -> new AiForm(this).form();
			case ATTACK -> new AttackForm(this).form();
			case KEY -> new KeyForm(this).form();
			case TAG -> new TagForm(this).form();
			case DAMAGE_TYPE -> new DamageForm(this).form();
			case PARTICLE -> new ParticleForm(this).form();
			case LANG -> new LangForm(this).form();
			default -> new Header(this).form();
		});
		Map<String, Slot> roots = file.roots();
		if (file.kind() == ScriptFile.Kind.GOAL) goal(roots);
		else if (file.kind() == ScriptFile.Kind.ATTACK) attack(roots);
		else if (file.kind() == ScriptFile.Kind.FORMULA) formula(roots);
		else if (host.fieldType() != null) {
			addScrollViewChild(plain(Component.translatable("ucm.animator.rows.block.hint")));
			addScrollViewChild(value("value", roots.get("value"), new NodeType.Input("value", InputKind.VALUE, host.fieldType(), false, null, null)));
		} else roots.forEach((name, slot) -> {
			if (file.kind() != ScriptFile.Kind.ROW) addScrollViewChild(section(name));
			if (file.listsActions(name)) addScrollViewChild(actions(name, slot instanceof ListOf list ? list : null));
			else addScrollViewChild(value(name, slot, input(name)));
		});
		if (file.kind() == ScriptFile.Kind.FUNCTION && !roots.containsKey("result") && !roots.containsKey("value")) {
			addScrollViewChild(section("result"));
			addScrollViewChild(value("result", null, input("result")));
		}
		if (file.kind() == ScriptFile.Kind.OVERRIDE && !roots.containsKey("replace")) {
			addScrollViewChild(section("replace"));
			addScrollViewChild(value("replace", null, input("replace")));
		}
		if (!elements.containsKey(selected)) selected = null;
		mark(errors);
		elements.forEach(this::watch);
		fields.forEach(this::watch);
	}

	void renamed(String from, String to) {
		UIElement field = fields.remove(from);
		fields.put(to, field);
		// the old tooltip listener still reads the old path
		field.removeEventListener(UIEvents.HOVER_TOOLTIPS, tips.get(field));
		watch(to, field);
	}

	void mark(List<LoadError> errors) {
		this.errors = errors;
		errorLines.clear();
		for (LoadError error : errors) {
			for (String at = file.path(error.path()); at != null; at = parent(at)) {
				if (folded(at)) at = FOLD;
				if (!elements.containsKey(at) && !fields.containsKey(at)) continue;
				errorLines.computeIfAbsent(at, key -> new ArrayList<>()).add(Component.literal(error.message()).withStyle(ChatFormatting.RED));
				break;
			}
		}
	}

	private void watch(String path, UIElement element) {
		IGuiTexture overlay = DynamicTexture.of(() -> {
			boolean error = errorLines.containsKey(path);
			if (path.equals(selected)) return error ? ERROR_PICKED : OUTLINE;
			return error ? ERROR : IGuiTexture.EMPTY;
		});
		overlays.put(element, overlay);
		element.style(s -> s.overlay(overlay));
		tips.put(element, explain(element, path, infos.getOrDefault(path, List::of)));
	}

	private UIEventListener explain(UIElement element, String path, Supplier<List<Component>> info) {
		UIEventListener tip = e -> {
			List<Component> lines = new ArrayList<>(errorLines.getOrDefault(path, List.of()));
			lines.addAll(info.get());
			if (!lines.isEmpty()) e.hoverTooltips = new HoverTooltips(lines, null, null, null);
		};
		element.addEventListener(UIEvents.HOVER_TOOLTIPS, tip);
		return tip;
	}

	Component where(String path) {
		String input = null;
		for (String at = file.path(path); at != null; at = parent(at)) {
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
		return !advanced && switch (file.kind()) {
			case GOAL -> FOLDED.contains(path);
			case ATTACK -> AttackForm.FOLDED.contains(path);
			default -> false;
		};
	}

	private Label section(String key) {
		Label label = named(plain(Component.empty()), folder(), key);
		label.layout(l -> l.marginTop(3));
		overrides.spot(label, key, null);
		return label;
	}

	private static Label named(Label label, String folder, String key) {
		label.setText(Component.translatable("ucm.editor." + folder + "." + key));
		label.style(s -> s.tooltips(Header.help(folder, key)));
		return label;
	}

	private String folder() {
		String path = schema.file().getPath();
		return path.substring(0, path.indexOf('/'));
	}

	private void goal(Map<String, Slot> roots) {
		for (String name : List.of("can_start", "can_continue")) {
			addScrollViewChild(section(name));
			addScrollViewChild(value(name, roots.get(name), condition(name)));
		}
		Label cooldown = section("cooldown");
		overrides.spot(cooldown, "cooldown", new JsonPrimitive(0));
		addScrollViewChild(cooldown);
		var number = new NodeType.Input("cooldown", InputKind.VALUE, ValueType.NUMBER, false, new JsonPrimitive(0), null);
		addScrollViewChild(value("cooldown", roots.get("cooldown"), number));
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
		if (editable) addScrollViewChild(button(Themes.ADD, "ucm.editor.phase.add", () -> host.prompt("ucm.editor.phase.name", "", ".*", name -> {
			if (name.isBlank()) return;
			file.addPhase(name.trim());
			edited(true);
		})));
	}

	private void formula(Map<String, Slot> roots) {
		if (roots.get("statements") instanceof ListOf list) addScrollViewChild(actions("statements", list));
		else addScrollViewChild(value("value", roots.get("value"), new NodeType.Input("value", InputKind.VALUE, ValueType.NUMBER, false, null, null)));
	}

	private void attack(Map<String, Slot> roots) {
		addScrollViewChild(section("can_start"));
		addScrollViewChild(value("can_start", roots.get("can_start"), condition("can_start")));
		addScrollViewChild(section("start"));
		UIElement start = actions("start", roots.get("start") instanceof ListOf list ? list : null);
		fields.put("start", start);
		addScrollViewChild(start);
	}

	private UIElement phase(int index, int count, Slot slot) {
		String path = "phases[" + index + "]";
		if (!(slot instanceof MapOf phase)) return raw(path, slot.encode());
		UIElement frame = new UIElement().layout(l -> l.gapAll(2).paddingAll(3).marginBottom(3));
		frame.style(s -> s.background(sprite(0, 2, 0x5A5A5A)));
		elements.put(path, frame);

		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
		row.addChildren(stepName(path, "name"), phaseField(path, "name", phase.entries().get("name")));
		row.addChildren(stepName(path, "duration"), phaseField(path, "duration", phase.entries().get("duration")));
		Switch windup = new Switch().setOn(phase.entries().get("windup") instanceof Raw raw && raw.encode().equals(new JsonPrimitive(true)), false);
		windup.setOnSwitchChanged(on -> {
			flush();
			file.set(path + ".windup", on ? new Raw(new JsonPrimitive(true)) : null);
			edited(false);
		});
		windup.setActive(editable);
		overrides.spot(windup, path + ".windup", new JsonPrimitive(false));
		row.addChildren(stepName(path, "windup"), windup);
		if (editable) {
			if (index > 0) row.addChild(button(Themes.UP, "ucm.editor.phase.up", () -> movePhase(index, index - 1)));
			if (index < count - 1) row.addChild(button(Themes.DOWN, "ucm.editor.phase.down", () -> movePhase(index, index + 1)));
			row.addChild(button(Themes.REMOVE, "ucm.editor.phase.remove", () -> remove(path)));
		}
		frame.addChild(row);

		frame.addChildren(stepName(path, "until"), value(path + ".until", phase.entries().get("until"), condition("until")));
		for (String name : List.of("start", "tick")) {
			frame.addChildren(stepName(path, name), actions(path + "." + name, phase.entries().get(name) instanceof ListOf list ? list : null));
		}
		return frame;
	}

	private Label stepName(String phasePath, String key) {
		Label label = named(inputName(Component.empty()), "phases", key);
		overrides.spot(label, phasePath + "." + key, key.equals("windup") ? new JsonPrimitive(false) : null);
		return label;
	}

	private UIElement phaseField(String phasePath, String key, @Nullable Slot slot) {
		String path = phasePath + "." + key;
		JsonElement value = slot == null ? null : slot.encode();
		if (value != null && !(value instanceof JsonPrimitive)) return raw(path, value);
		boolean numeric = key.equals("duration");
		TextField field = new TextField();
		field.layout(l -> l.width(56));
		Predicate<String> fits = text -> !numeric || text.isEmpty() || number(text).isNumber();
		commitOn(field, value == null ? "" : value.getAsString(), fits,
			text -> file.set(path, text.isEmpty() ? null : new Raw(numeric ? number(text) : new JsonPrimitive(text))));
		overrides.spot(field, path, null);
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

	void reveal(String loaded) {
		String path = file.path(loaded);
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
			// a search opens its dropdown on focus, wait for the scroll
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

	private void bringIntoView(UIElement element) {
		nudge(horizontalScroller, element.getPositionX() - viewContainer.getPositionX(), element.getSizeWidth(), viewPort.getContentWidth(), getContainerWidth());
		nudge(verticalScroller, element.getPositionY() - viewContainer.getPositionY(), element.getSizeHeight(), viewPort.getContentHeight(), getContainerHeight());
	}

	private static void nudge(Scroller scroller, float at, float size, float port, float all) {
		float range = all - port;
		if (range <= 0) return;
		float target = Math.min(at, Math.max(scroller.getValue() * range, at + size - port));
		scroller.setValue(Math.clamp(target / range, 0, 1), true);
	}

	@Override
	public float getContainerWidth() {
		float width = super.getContainerWidth();
		for (Collection<UIElement> inside : List.of(elements.values(), fields.values())) {
			for (UIElement element : inside) width = Math.max(width, element.getPositionX() + element.getSizeWidth() - viewContainer.getPositionX());
		}
		return width;
	}

	boolean shortcut(int key, int modifiers) {
		boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
		if (ctrl && key == GLFW.GLFW_KEY_C) return clipboard.copy();
		if (!editable) return false;
		if (ctrl && key == GLFW.GLFW_KEY_X) {
			clipboard.cut();
			return true;
		}
		if (ctrl && key == GLFW.GLFW_KEY_V) {
			clipboard.paste();
			return true;
		}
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
		// an empty phases list fails to load
		boolean phase = path.startsWith("phases[") && path.endsWith("]");
		if (phase && file.get("phases") instanceof ListOf phases && phases.items().size() == 1) path = "phases";
		if (removers.containsKey(path)) removers.get(path).run();
		else file.clear(path);
		selected = null;
		edited(true);
	}

	void edited(boolean rebuild) {
		if (host.status().getText().equals(refusal)) host.status().setText(Component.empty());
		host.blocksEdited(rebuild);
		if (rebuild) later(this::rebuild);
	}

	static void later(Runnable task) {
		Minecraft.getInstance().execute(task);
	}

	private void pick(@Nullable String path) {
		selected = path;
	}

	private UIElement actions(String path, @Nullable ListOf list) {
		UIElement column = new UIElement().layout(l -> l.paddingLeft(8));
		overrides.spot(column, path, null);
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
		if (size == 0 && editable) gap.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 1) return;
			e.stopPropagation();
			flush();
			new BlockMenu(this).openEmpty(e, listPath);
		});
		String to = list == null ? listPath : listPath + "[" + index + "]";
		Function<Slot, Slot> put = list == null ? slot -> new ListOf(new ArrayList<>(List.of(slot))) : Function.identity();
		if (box && editable) blockList.at(listPath, gap, to, list != null, put);
		if (index == size) gap.setId(listPath + "_end");
		drops.target(gap, to, list != null, drag -> put.apply(drag.slot()));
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
		int shade = shaded(path) ? FastColor.ARGB32.multiply(0xFF000000 | color, 0xFFB8B8B8) : color;
		body.style(s -> s.background(sprite(0, 2, shade)));
		String key = "ucm.node." + type.getNamespace() + "." + type.getPath();
		boolean sign = Language.getInstance().has(key + ".sign");
		Label name = white(sign ? Component.translatable(key + ".sign") : Component.translatableWithFallback(key + ".short", name(type).getString()));
		explain(name, path, () -> Language.getInstance().has(key + ".desc")
			? List.of(name(type), Component.translatable(key + ".desc").withStyle(ChatFormatting.GRAY))
			: List.of(name(type)));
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
			UIElement pair = row().addChildren(inputName(type, input, slot == null), value(path + "." + input.name(), slot, input));
			pair.layout(l -> l.maxWidthPercent(100));
			pairs.add(pair);
			overrides.spot(pair, path + "." + input.name(), input.fallback());
			row.addChild(pair);
		}
		if (collapsed) row.addChild(white(Component.translatable("ucm.editor.block.collapsed")));
		rows.forEach(body::addChild);
		for (NodeType.Input input : lists) {
			Slot slot = block.inputs().get(input.name());
			Label label = inputName(type, input, slot == null);
			overrides.spot(label, path + "." + input.name(), null);
			body.addChild(label);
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
		overrides.spot(body, path, null);
		body.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			UIElement at = e.target instanceof Label ? e.target.getParent() : e.target;
			if (at != body && !rows.contains(at) && !pairs.contains(at)) return;
			e.stopPropagation();
			flush();
			pick(path);
			if (e.button == 1) new BlockMenu(this).open(e, path, block);
			else if (e.button == 0 && editable) {
				body.startDrag(new Drag(block, path), dragTexture(block)).setDragTexture(4, 4, 90, 14);
			}
		});
		return body;
	}

	static UIElement row() {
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

	private UIElement value(String path, @Nullable Slot slot, NodeType.Input input) {
		UIElement holder;
		// a $ string in a name or id loads as Raw
		boolean named = input.kind() == InputKind.NAME || input.kind() == InputKind.ID;
		if (slot instanceof Block block) holder = block(path, block);
		else if (slot instanceof Raw raw) holder = named && raw.json() instanceof JsonPrimitive p && p.isString()
			? literal(path, slot, input) : raw(path, raw.json());
		else if (slot instanceof ListOf list) holder = list(path, list);
		else if (slot instanceof MapOf || input.kind() == InputKind.ARGS) holder = args(path, (MapOf) slot);
		else if (slot instanceof Literal literal && literal.value().isBoolean()) holder = toggle(path, literal.value().getAsBoolean());
		else if (slot == null && input.type() == ValueType.BOOLEAN && input.fallback() != null) holder = toggle(path, input.fallback().getAsBoolean());
		else if (input.ids() != null) holder = ids(path, slot, input);
		else holder = literal(path, slot, input);
		overrides.spot(holder, path, input.fallback());
		if (input.kind() == InputKind.VALUE) drops.target(holder, path, false, drag -> {
			// only a new block from the palette wraps the old value
			Slot current = file.find(path);
			boolean keeps = drag.from() == null && drag.slot() instanceof Block && (current instanceof Block || current instanceof Var);
			Block around = keeps ? Block.around((Block) drag.slot(), current, host.palette()::type) : null;
			return around == null ? drag.slot() : around;
		});
		return holder;
	}

	private UIElement literal(String path, @Nullable Slot slot, NodeType.Input input) {
		// no validator, a refused keystroke would keep the old value
		TextField field = variables.field(path, input);
		field.textFieldStyle(s -> s.placeholder(placeholder(input)));
		field.layout(l -> l.width(56));
		if (file.kind() == ScriptFile.Kind.OVERRIDE && path.equals("replace")) field.layout(l -> l.widthPercent(100));
		infos.put(path, () -> {
			Component variable = field.getValue().startsWith("$") ? host.palette().describe(field.getValue()) : null;
			return variable == null ? List.of() : List.of(variable);
		});
		Predicate<String> fits = switch (input.kind()) {
			case NAME -> typed -> typed.isEmpty() || (file.kind() == ScriptFile.Kind.FORMULA ? MolangBlocks.isName(typed) : Parser.isName(typed));
			case ID -> typed -> !typed.startsWith("$");
			default -> {
				if (input.type() != ValueType.NUMBER) yield typed -> true;
				yield typed -> typed.isEmpty() || typed.startsWith("$") && !typed.startsWith("$$") || number(typed).isNumber();
			}
		};
		commitOn(field, TypedSlot.text(slot), fits, typed -> {
			Slot parsed = TypedSlot.of(input, typed);
			file.set(path, parsed);
			if (parsed == null) later(this::rebuild);
		});
		field.setId(path);
		fields.put(path, field);
		return field;
	}

	private static Component placeholder(NodeType.Input input) {
		if (input.fallback() != null) return Component.literal(input.fallback().getAsString());
		if (input.kind() == InputKind.VALUE) return typeName(input.type());
		return Component.translatable("ucm.editor.input." + input.kind().name().toLowerCase(Locale.ROOT));
	}

	static Component typeName(ValueType type) {
		if (type.isObject()) return ClientIds.typeName(type.toString());
		return Component.translatable("ucm.editor.type." + (type.isList() ? "list" : type.isMap() ? "map" : type));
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
		Map<String, Component> known = IdSearch.known(input.ids());
		// copy, offer() adds variables into the map
		if (input.kind() == InputKind.VALUE || input.ids() == IdKind.FIELD) known = new LinkedHashMap<>(known);
		if (input.ids() == IdKind.MOLANG_QUERY) {
			known = new LinkedHashMap<>(known);
			known.putAll(host.queries());
		}
		IdSearch search = IdSearch.of(input.ids(), known, input.fallback() == null ? Component.translatable("ucm.editor.id.pick") : placeholder(input));
		if (input.kind() == InputKind.VALUE) search.offer(() -> variables.at(path));
		if (input.ids() == IdKind.FIELD) search.only(() -> schema.fields(file.encode().toString(), path));
		infos.put(path, () -> input.ids() == IdKind.PROPERTY && search.getValue() != null ? IdSearch.property(search.getValue()) : List.of());
		if (input.kind() != InputKind.VALUE) search.textField.setTextRegexValidator("(?!\\$).*");
		String current = TypedSlot.text(slot);
		if (!current.isEmpty()) search.setSelected(current, false);
		search.setOnValueChanged(picked -> {
			flush();
			Slot parsed = TypedSlot.of(input, picked);
			file.set(path, parsed);
			edited(parsed == null || input.ids() == IdKind.PROPERTY);
		});
		search.setActive(editable);
		// room for the after reopening mark
		float width = input.ids() == IdKind.DAMAGE_TYPE ? 200 : 120;
		search.layout(l -> l.width(width)).setId(path);
		fields.put(path, search);
		return search;
	}

	private UIElement list(String path, ListOf list) {
		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP)
			.alignItems(AlignItems.CENTER).gapAll(2).paddingAll(2));
		row.style(s -> s.background(sprite(16, 1, 0x404040)));
		elements.put(path, row);
		int size = list.items().size();
		for (int i = 0; i <= size; i++) {
			UIElement gap = new UIElement().layout(l -> l.width(3).height(14));
			drops.target(gap, path + "[" + i + "]", true, Drag::slot);
			row.addChild(gap);
			if (i == size) break;
			String at = path + "[" + i + "]";
			Slot item = list.items().get(i);
			if (editable && !(item instanceof Block)) row.addChild(grip(at, item));
			row.addChild(value(at, item, input(at)));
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
			TextField name = new TextField();
			name.layout(l -> l.width(50));
			commitOn(name, key, typed -> typed.isEmpty() || Parser.isName(typed), typed -> {
				// paths can't address keys containing . or [
				if (!typed.isEmpty() && !typed.contains(".") && !typed.contains("[")
						&& file.get(path) instanceof MapOf current && !current.entries().containsKey(typed)) {
					file.edit(() -> rename(current.entries(), key, typed));
				}
				later(this::rebuild);
			});
			row.addChildren(name, value(path + "." + key, slot, input(key)));
			if (editable) {
				row.addChild(button(Themes.REMOVE, "ucm.editor.arg.remove", () -> remove(map.entries().size() == 1 ? path : path + "." + key)));
			}
			column.addChild(row);
		});
		if (editable) column.addChild(button(Themes.ADD, "ucm.editor.arg.add", () -> variables.addArg(path)));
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
			later(click);
		});
		return button;
	}

	UIElement raw(String path, JsonElement json) {
		Component text = Component.translatable("ucm.editor.raw", json.toString()).withStyle(s -> s.withFont(EditorTheme.current().font));
		Label label = white(text);
		label.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveWidth(false));
		// a wrapping label in a row shrinks to one letter without a width
		label.layout(l -> l.paddingAll(3).width(Math.min(260, Minecraft.getInstance().font.width(text) + 8)));
		label.style(s -> s.background(sprite(0, 2, 0x707070)));
		elements.put(path, label);
		overrides.spot(label, path, null);
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			e.stopPropagation();
			flush();
			pick(path);
		});
		return label;
	}

	void commitOn(TextField field, String text, Consumer<String> commit) {
		commitOn(field, text, typed -> true, commit);
	}

	void commitOn(TextField field, String text, Predicate<String> fits, Consumer<String> commit) {
		field.setText(text, false);
		field.setActive(editable);
		tint(field, text, fits);
		field.setTextResponder(typed -> {
			tint(field, typed, fits);
			pend(typed, commit);
		});
		field.addEventListener(UIEvents.BLUR, e -> {
			// clicking a suggestion blurs the field, don't commit a half typed $
			if (!(field instanceof SuggestField s && s.onList())) flush();
		});
		field.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode == GLFW.GLFW_KEY_ENTER) flush();
		});
	}

	private static void tint(TextField field, String text, Predicate<String> fits) {
		EditorTheme theme = EditorTheme.current();
		int color = !fits.test(text) ? 0xFF000000 | theme.errorText() : text.startsWith("$") ? 0xFF000000 | theme.syntax.variable() : theme.text;
		field.textFieldStyle(s -> s.textColor(color));
	}

	// a string "2" looks like a number, focus and leave fixes it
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

	boolean refuse(String path, Slot slot) {
		Block refused = schema.refused(path, slot);
		if (refused == null) return false;
		say(Component.translatable("ucm.editor.drop.can_start", name(refused.typeId())));
		return true;
	}

	void say(Component message) {
		refusal = message;
		host.status().setText(message);
	}

	IGuiTexture dragTexture(Slot slot) {
		if (slot instanceof Block block) {
			IGuiTexture back = sprite(0, 2, color(Nodes.category(block.typeId())));
			return new GuiTextureGroup(back, new TextTexture(name(block.typeId()).getString()));
		}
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
		boolean missing = input.required() && empty && !name.getString().isEmpty();
		Label label = inputName(missing ? name.copy().append("*") : name);
		String desc = "ucm.node." + type.getNamespace() + "." + type.getPath() + "." + input.name() + ".desc";
		if (missing) label.style(s -> s.tooltips(Component.translatable("ucm.editor.input.required")));
		else if (Language.getInstance().has(desc)) label.style(s -> s.tooltips(Component.translatable(desc)));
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

	static boolean collapsed(Block block) {
		return block.meta() != null && block.meta().get("collapsed") instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean();
	}

	static boolean isRoot(String path) {
		return path.indexOf('.') < 0 && path.indexOf('[') < 0;
	}

	@Nullable
	static String parent(String path) {
		int cut = path.endsWith("]") ? path.lastIndexOf('[') : path.lastIndexOf('.');
		return cut < 0 ? null : path.substring(0, cut);
	}
}
