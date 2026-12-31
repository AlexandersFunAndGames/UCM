package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.neoforge.client.PackKeys;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.compile.Parser;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.SearchComponent;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import com.lowdragmc.lowdraglib2.utils.search.IResultHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

public class IdSearch extends SearchComponent<String> {
	private static final Set<IdKind> NAMED = EnumSet.of(IdKind.HAND, IdKind.HOLDING_HAND, IdKind.HITBOX_SHAPE, IdKind.FIRST_PERSON, IdKind.SLOT, IdKind.SLOT_GROUP, IdKind.OPERATION, IdKind.COMBINE, IdKind.VALUE_TYPE,
		IdKind.SOUND_SOURCE, IdKind.ENTITY_KINDS, IdKind.DATA_TYPE,
		IdKind.ENTITY_MATERIAL, IdKind.ITEM_MATERIAL);
	private static final Map<IdKind, Map<String, Component>> KNOWN = new EnumMap<>(IdKind.class);
	// search runs off thread, translated with the names
	private static final Map<String, String> DESCRIPTIONS = new HashMap<>();

	private final Map<String, Component> known;
	private final boolean named;

	IdSearch(Map<String, Component> known, Component empty) {
		this(known, empty, id -> List.of(), false, Map.of());
	}

	private IdSearch(Map<String, Component> known, Component empty, Function<String, List<Component>> info, boolean named,
			Map<String, String> descriptions) {
		super(new ISearchUI<>() {
			@Override
			public String resultText(String value) {
				return named && known.containsKey(value) ? known.get(value).getString() : value;
			}

			@Override
			public void onResultSelected(@Nullable String value) {
			}

			@Override
			public void search(String word, IResultHandler<String> find) {
				String typed = word.trim().toLowerCase(Locale.ROOT);
				List<String> described = new ArrayList<>();
				known.forEach((id, name) -> {
					if (id.startsWith("$") && !typed.startsWith("$")) return;
					int rank = Completion.rank(typed, descriptions.getOrDefault(id, ""), id, name.getString());
					if (rank < 3) find.accept(id);
					else if (rank == 3) described.add(id);
				});
				described.forEach(find::accept);
			}
		});
		this.known = known;
		this.named = named;
		dialog.style(s -> s.zIndex(3));
		searchStyle(s -> s.maxItemCount(10).scrollerViewHeight(94));
		UIElementProvider<String> names = UIElementProvider.text(id -> known.getOrDefault(id, Component.literal(id)));
		setCandidateUIProvider(id -> {
			UIElement row = names.apply(id);
			row.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
				List<Component> lines = info.apply(id);
				if (!lines.isEmpty() && !preview.isAncestorOf(row)) e.hoverTooltips = new HoverTooltips(lines, null, null, null);
			});
			return row;
		});
		preview.addChild(new Label().setText(empty).textStyle(s -> s.textColor(ColorPattern.LIGHT_GRAY.color).textShadow(false)));
		textField.textFieldStyle(s -> s.placeholder(empty));
		dialog.layout(l -> l.minWidth(240));
		textField.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode != GLFW.GLFW_KEY_ENTER) return;
			String picked = typed();
			if (picked == null) picked = onlyMatch();
			if (picked == null) return;
			pick(picked);
			textField.blur();
		});
		// capture phase runs before SearchComponent restores the old value on blur
		textField.addEventListener(UIEvents.BLUR, e -> {
			if (e.relatedTarget != null && dialog.isAncestorOf(e.relatedTarget)) return;
			if (isOpen() && dialog.isMouseOver(getModularUI().getLastMouseDownX(), getModularUI().getLastMouseDownY())) return;
			String picked = left();
			if (picked != null) pick(picked);
		}, true);
	}

	static IdSearch named(Map<String, Component> known, Component empty) {
		return new IdSearch(known, empty, id -> List.of(), true, Map.of());
	}

	// closed lists show the name in the open field too, the rest show the id people type
	public static IdSearch of(IdKind kind, Map<String, Component> known, Component empty) {
		Function<String, List<Component>> info = kind == IdKind.PROPERTY ? IdSearch::property : id -> List.of();
		return new IdSearch(known, empty, info, NAMED.contains(kind), kind == IdKind.PROPERTY ? DESCRIPTIONS : Map.of());
	}

	void offer(Supplier<List<Completion>> variables) {
		textField.addEventListener(UIEvents.FOCUS, e -> {
			known.keySet().removeIf(id -> id.startsWith("$"));
			variables.get().forEach(variable -> known.put(variable.name(), Component.literal(variable.name())));
		}, true);
	}

	// asked when opened, what it lists depends on other inputs
	void only(Supplier<List<String>> offered) {
		textField.addEventListener(UIEvents.FOCUS, e -> {
			known.clear();
			offered.get().forEach(id -> known.put(id, Component.literal(id)));
		}, true);
	}

	@Override
	protected void updateDialogPosition() {
		super.updateDialogPosition();
		Dropdown.fit(dialog, this);
	}

	@Override
	public String name() {
		return "search-component";
	}

	@Nullable
	String left() {
		return typed();
	}

	@Nullable
	private String typed() {
		String text = textField.getValue().trim();
		if (named) {
			// an untouched field keeps its value, two options can have the same name
			String value = getValue();
			if (value != null && known.containsKey(value) && known.get(value).getString().equals(text)) return value;
			for (Map.Entry<String, Component> entry : known.entrySet()) {
				if (entry.getValue().getString().equalsIgnoreCase(text)) return entry.getKey();
			}
		}
		if (text.isEmpty() || text.equals(getValue()) || known.containsKey(text) || text.contains(":") || text.startsWith("$")) return text;
		return text.matches(".+\\.[A-Z][\\w$]*") ? text : null;
	}

	@Nullable
	String onlyMatch() {
		String typed = textField.getValue().trim().toLowerCase(Locale.ROOT);
		if (known.containsKey("minecraft:" + typed)) return "minecraft:" + typed;
		List<String> hits = known.entrySet().stream().filter(e -> matches(e.getKey(), e.getValue(), typed)).limit(2).map(Map.Entry::getKey).toList();
		return hits.size() == 1 ? hits.getFirst() : null;
	}

	boolean isKnown() {
		return known.containsKey(getValue());
	}

	private void pick(String id) {
		if (!id.equals(getValue() == null ? "" : getValue())) setSelected(id);
	}

	static boolean matches(String id, Component name, String typed) {
		return id.contains(typed) || name.getString().toLowerCase(Locale.ROOT).contains(typed);
	}

	// search runs off thread, resolve names up front
	public static Map<String, Component> known(IdKind kind) {
		return kind == IdKind.KEY ? names(kind) : KNOWN.computeIfAbsent(kind, IdSearch::names);
	}

	static void clear() {
		KNOWN.clear();
		DESCRIPTIONS.clear();
	}

	private static Map<String, Component> names(IdKind kind) {
		Map<String, Component> names = new LinkedHashMap<>();
		for (String id : ClientIds.ids(kind)) {
			names.put(id, switch (kind) {
				case ENTITY, ENTITIES -> entityName(id);
				case ITEM, ITEM_ID -> id.startsWith("#") ? Component.literal(id)
					: Component.translatable("ucm.editor.header.entities.entry", shortName(id), itemName(id));
				case PROPERTY -> {
					ResourceLocation key = Parser.id(id);
					String desc = key == null ? null : "ucm.property." + key.getNamespace() + "." + key.getPath() + ".desc";
					if (desc != null && Language.getInstance().has(desc)) DESCRIPTIONS.put(id, Component.translatable(desc).getString());
					yield key == null ? Component.literal(id)
						: Component.translatableWithFallback("ucm.property." + key.getNamespace() + "." + key.getPath(), id);
				}
				case OPERATION -> Component.translatable("ucm.editor.operation." + id);
				case COMBINE -> Component.translatable("ucm.editor.combine." + id);
				case ENTITY_KINDS -> Component.translatable("ucm.editor.kind." + id);
				case FIRST_PERSON, HAND, HITBOX_SHAPE, HOLDING_HAND, VALUE_TYPE, DATA_TYPE, MOLANG_ANGLE, MOLANG_BLEND, MOLANG_DICE, MOLANG_NUMBER, MOLANG_PAIR, MOLANG_QUERY,
					MOLANG_RANDOM -> ClientIds.SOURCE.label(kind, id);
				case KEY -> Component.literal(PackKeys.name(id));
				// packs add their own, those show the id
				case ENTITY_MATERIAL, ITEM_MATERIAL -> Component.translatableWithFallback("ucm.material." + id.replace(':', '.'), id);
				case SLOT -> Component.translatable("ucm.editor.slot." + id);
				case SLOT_GROUP -> Component.translatable("ucm.editor.slot_group." + id);
				case SOUND_SOURCE -> Component.translatable("soundCategory." + id);
				case DAMAGE_TYPE -> ClientIds.loadedDamageType(id) ? Component.literal(shortName(id))
					: Component.translatable("ucm.editor.damage_type.unloaded", shortName(id));
				default -> Component.literal(shortName(id));
			});
		}
		return names;
	}

	static List<Component> property(String id) {
		ResourceLocation key = Parser.id(id);
		Property property = key == null ? null : ScriptRegistries.PROPERTIES.get(key);
		if (property == null) return List.of();
		Component type = BlockView.typeName(property.type());
		Component desc = Component.translatableWithFallback("ucm.property." + key.getNamespace() + "." + key.getPath() + ".desc", id);
		MutableComponent typeLine = property.settable() ? type.copy() : Component.translatable("ucm.editor.property.read_only", type);
		Component from = Completion.from(key);
		if (from == null) return List.of(desc, typeLine.withStyle(ChatFormatting.GRAY));
		return List.of(desc, typeLine.withStyle(ChatFormatting.GRAY), from);
	}

	static Component entityName(String id) {
		ResourceLocation key = ResourceLocation.tryParse(id);
		if (key == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(key)) return Component.literal(id);
		return Component.translatable("ucm.editor.header.entities.entry", shortName(id), BuiltInRegistries.ENTITY_TYPE.get(key).getDescription());
	}

	static Component itemName(String id) {
		ResourceLocation key = ResourceLocation.tryParse(id);
		return key == null || !BuiltInRegistries.ITEM.containsKey(key) ? Component.literal(id) : BuiltInRegistries.ITEM.get(key).getDescription();
	}

	private static String shortName(String id) {
		return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
	}
}
