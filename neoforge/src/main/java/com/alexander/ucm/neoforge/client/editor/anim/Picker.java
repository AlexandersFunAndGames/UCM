package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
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

final class Picker extends SearchList {
	private static final Pattern NAME = Pattern.compile("(?=.{1,64}$)[a-z0-9_-]+(\\.[a-z0-9_-]+)*");

	private enum Filter {
		ALL, ATTACKS, ANIMATIONS
	}

	private final AnimationScreen screen;
	private final Drafts drafts;
	private final Map<Filter, Button> filters = new EnumMap<>(Filter.class);
	private Filter filter = Filter.ALL;
	private final Button previous = new Button(), next = new Button(), make = new Button(), duplicate = new Button();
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
		make.setOnClick(e -> {
			hide();
			if (screen.mob() == null) NewAttack.open(screen);
			else askName();
		});
		duplicate.setText("ucm.animator.duplicate").setOnClick(e -> {
			hide();
			askCopy();
		}).style(s -> s.tooltips(Component.translatable("ucm.animator.duplicate.tooltip")));
		make.layout(l -> l.flexGrow(1));
		duplicate.layout(l -> l.flexGrow(1));
		list.addChild(new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).gapAll(2)).addChildren(make, duplicate));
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

	private void askCopy() {
		Attack attack = screen.attack();
		if (attack != null) {
			ResourceLocation from = attack.move().id();
			String start = from.getPath().replace('/', '_') + "_copy";
			Dialogs.name(screen, Component.translatable("ucm.animator.duplicate.title", from.getPath()), start, name -> {
				Component why = refused(name, n -> true);
				if (why == null) why = drafts.copy(attack, name);
				if (why == null) NewAttack.show(screen, Drafts.inPack(name));
				return why;
			});
			return;
		}
		Clip clip = screen.clip();
		String from = clip.animation().id().getPath();
		Dialogs.name(screen, Component.translatable("ucm.animator.duplicate.title", from), from.substring(from.lastIndexOf('/') + 1) + "_copy", name -> refused(name, n -> {
			if (drafts.original(screen.entry().id()) != null) return screen.makeCopy(n);
			Clip made = drafts.copy(clip, Drafts.inPack(clip.file().getPath()), n);
			if (made != null) screen.openNew(made);
			return made != null;
		}));
	}

	@Nullable
	static Component refused(String name, Predicate<String> make) {
		if (!NAME.matcher(name).matches()) return Component.translatable("ucm.animator.new.bad_name");
		return make.test(name) ? null : Component.translatable("ucm.animator.new.taken", name);
	}

	void entries(List<Entry> found) {
		entries = found;
		items.clear();
		make.setText(screen.mob() == null ? "ucm.animator.new_attack" : "ucm.animator.new");
		make.style(s -> s.tooltips(Component.translatable(screen.mob() == null ? "ucm.animator.new_attack.tooltip" : "ucm.animator.new.tooltip")));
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
		duplicate.setActive(screen.attack() != null || screen.clip() != null);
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
			Component label = label(found, entry);
			Component name = screen.unsaved(entry) ? Component.translatable("ucm.animator.unsaved.mark", label) : label;
			ResourceLocation tooltip = entry.move() != null && entry.phase() == null ? entry.move() : entry.id();
			row(name, tooltip.toString(), entry.equals(screen.entry()), entry.phase() == null ? 8 : 18, () -> {
				screen.pick(mob);
				screen.open(entry);
			});
		}
	}

	private Component label(List<Entry> found, Entry entry) {
		Component label = entry.label(drafts);
		boolean twice = found.stream().anyMatch(other -> !other.namespace().equals(entry.namespace()) && other.group().equals(entry.group()) && other.label(drafts).equals(label));
		return twice ? Component.translatable("ucm.animator.namespace", label, entry.namespace()) : label;
	}

	private boolean finds(Entry entry, @Nullable EntityType<?> mob) {
		String text = entry.group().getString() + " " + entry.title(drafts).getString() + " " + entry.id() + " " + entry.move() + " " + entry.weapon();
		if (entry.goal() != null) text += " " + entry.goal().goal() + " " + mob.getDescription().getString() + " " + EntityType.getKey(mob);
		if (matches(text)) return true;
		String words = text;
		return items.computeIfAbsent(entry.weapon(), this::itemNames).stream().anyMatch(item -> matches(words + " " + item));
	}

	private List<String> itemNames(@Nullable ResourceLocation id) {
		return drafts.weapons().stream().filter(weapon -> weapon.id().equals(id))
			.flatMap(weapon -> HeldItem.stacks(weapon.items())).map(stack -> stack.getHoverName().getString()).distinct().toList();
	}
}
