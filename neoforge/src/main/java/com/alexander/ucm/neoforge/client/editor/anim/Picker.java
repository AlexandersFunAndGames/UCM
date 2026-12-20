package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class Picker extends SearchList {
	private static final Pattern NAME = Pattern.compile("[a-z0-9_.-]{1,64}");

	private enum Filter {
		ALL, ATTACKS, ANIMATIONS
	}

	private final AnimationScreen screen;
	private final Drafts drafts;
	private final Map<Filter, Button> filters = new EnumMap<>(Filter.class);
	private Filter filter = Filter.ALL;
	private final Button previous = new Button(), next = new Button(), make = new Button();
	private int mobRows;
	private List<Entry> entries = List.of();
	private final Map<ResourceLocation, List<String>> items = new HashMap<>();

	Picker(AnimationScreen screen, Drafts drafts) {
		this.screen = screen;
		this.drafts = drafts;
		button.layout(l -> l.flex(1).minWidth(70).maxWidth(260));
		previous.noText().addPreIcon(Icons.LEFT).setOnClick(e -> step(-1)).style(s -> s.tooltips(Component.translatable("ucm.animator.previous")));
		next.noText().addPreIcon(Icons.RIGHT).setOnClick(e -> step(1)).style(s -> s.tooltips(Component.translatable("ucm.animator.next")));
		layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2)).addChildren(button, previous, next);
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.search.tooltip"), Component.translatable("ucm.animator.search.words")));
		UIElement tabs = new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).gapAll(2));
		for (Filter each : Filter.values()) {
			String key = "ucm.animator.filter." + each.name().toLowerCase(Locale.ROOT);
			Button tab = new Button();
			tab.setText(key).setOnClick(e -> filter(each)).style(s -> s.tooltips(Component.translatable(key + ".tooltip")));
			tab.layout(l -> l.flexGrow(1));
			filters.put(each, tab);
			tabs.addChild(tab);
		}
		filter(Filter.ALL);
		list.addChildAt(tabs, 1);
		make.setText("ucm.animator.new").setOnClick(e -> {
			hide();
			askName();
		});
		list.addChild(make.layout(l -> l.widthPercent(100)));
	}

	private void filter(Filter picked) {
		filter = picked;
		filters.forEach((each, tab) -> Themes.mark(tab, each == picked));
		if (!isOpen()) return;
		refill();
		search.focus();
	}

	private void askName() {
		Component title = Component.translatable("ucm.animator.new.title", screen.mob().getDescription());
		Dialogs.name(screen, title, EntityType.getKey(screen.mob()).getPath() + "_", name -> refused(name, screen::make));
	}

	@Nullable
	static Component refused(String name, Predicate<String> make) {
		if (!NAME.matcher(name).matches()) return Component.translatable("ucm.animator.new.bad_name");
		return make.test(name) ? null : Component.translatable("ucm.animator.new.taken", name);
	}

	void entries(List<Entry> found) {
		entries = found;
		items.clear();
		make.setDisplay(screen.mob() != null);
		if (isOpen()) refill();
	}

	List<Entry> entries() {
		return entries;
	}

	void step(int by) {
		Entry open = screen.entry();
		if (open == null) return;
		int i = entries.indexOf(open) + by;
		while (i >= 0 && i < entries.size() && entries.get(i).samePart(open)) i += by;
		if (i < 0 || i >= entries.size()) return;
		hide();
		screen.open(entries.get(i));
	}

	@Override
	protected void fill() {
		rows(entries, screen.mob());
		if (screen.mob() != null && search.getText().isBlank() && filter != Filter.ATTACKS && drafts.originals().isEmpty()) note("ucm.animator.native.none");
		if (screen.mob() != null || search.getText().isBlank()) return;
		mobRows = 0;
		EditorClient.mobAttacks.stream().flatMap(attack -> attack.types().stream()).distinct().filter(Who::isMob).sorted(Comparator.comparing(mob -> mob.getDescription().getString()))
			.forEach(mob -> rows(Entry.attacks(mob, EditorClient.mobAttacks, drafts), mob));
		if (mobRows > MOST) note("ucm.animator.search.more");
	}

	private void rows(List<Entry> found, @Nullable EntityType<?> mob) {
		Component group = null;
		for (Entry entry : found) {
			boolean attack = entry.move() != null || entry.goal() != null;
			if (filter == (attack ? Filter.ANIMATIONS : Filter.ATTACKS) || !finds(entry, mob)) continue;
			if (mob != screen.mob() && ++mobRows > MOST) continue;
			Component header = mob == screen.mob() ? entry.group() : mob.getDescription();
			if (!header.equals(group)) header(header);
			group = header;
			Component name = screen.unsaved(entry) ? Component.translatable("ucm.animator.unsaved.mark", entry.label()) : entry.label();
			row(name, entry.id().toString(), entry.equals(screen.entry()), entry.phase() == null ? 8 : 18, () -> {
				screen.pick(mob);
				screen.open(entry);
			});
		}
	}

	private boolean finds(Entry entry, @Nullable EntityType<?> mob) {
		String text = entry.group().getString() + " " + entry.title().getString() + " " + entry.id() + " " + entry.move() + " " + entry.weapon();
		if (entry.goal() != null) text += " " + entry.goal().goal() + " " + mob.getDescription().getString() + " " + EntityType.getKey(mob);
		if (matches(text)) return true;
		String words = text;
		return items.computeIfAbsent(entry.weapon(), Picker::itemNames).stream().anyMatch(item -> matches(words + " " + item));
	}

	private static List<String> itemNames(@Nullable ResourceLocation id) {
		return ClientMoves.moves().weapons().stream().filter(weapon -> weapon.id().equals(id))
			.flatMap(weapon -> Stream.concat(weapon.items().stream(), weapon.tags().stream().flatMap(tag -> BuiltInRegistries.ITEM.getOrCreateTag(tag).stream()).map(Holder::value)))
			.map(item -> item.getDescription().getString()).distinct().toList();
	}
}
