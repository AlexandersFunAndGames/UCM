package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.editor.EditorScreen;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.FileMenu;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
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
	private final UIElement tabs = new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).gapAll(2));
	private final Map<Filter, Button> filters = new EnumMap<>(Filter.class);
	private Filter filter = Filter.ALL;
	private final Button previous = new Button(), next = new Button(), create = new Button(), duplicate = new Button(), delete = new Button();
	private final Map<Button, ResourceLocation> toggles = new HashMap<>();
	private int mobRows;
	private List<Entry> entries = List.of();

	Picker(AnimationScreen screen, Drafts drafts) {
		this.screen = screen;
		this.drafts = drafts;
		button.layout(l -> l.flex(1).minWidth(24).maxWidth(260));
		previous.noText().addPreIcon(Icons.LEFT).setOnClick(e -> step(-1)).style(s -> s.tooltips(Component.translatable("ucm.animator.previous")));
		next.noText().addPreIcon(Icons.RIGHT).setOnClick(e -> step(1)).style(s -> s.tooltips(Component.translatable("ucm.animator.next")));
		layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2)).addChildren(button, previous, next, screen.along.count);
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.search.tooltip")));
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
		create.setOnClick(e -> {
			hide();
			askName();
		});
		duplicate.setText("ucm.animator.duplicate").setOnClick(e -> {
			hide();
			askCopy();
		});
		delete.setText("ucm.editor.delete").setOnClick(e -> {
			hide();
			screen.delete(screen.entry());
		});
		create.layout(l -> l.flexGrow(1));
		duplicate.layout(l -> l.flexGrow(1));
		list.addChild(new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).gapAll(2)).addChildren(create, duplicate, delete));
		Button blockbench = new Button();
		blockbench.setText("ucm.import.button").setOnClick(e -> {
			hide();
			screen.importBlockbench();
		}).layout(l -> l.widthPercent(100));
		list.addChild(blockbench);
	}

	private void filter(Filter picked) {
		filter = picked;
		filters.forEach((each, tab) -> Themes.mark(tab, each == picked));
		if (!isOpen()) return;
		refill();
		search.focus();
	}

	void refreshAlong() {
		screen.along.refresh(entries);
	}

	private void askName() {
		EntityType<?> mob = screen.mob() == null ? EntityType.PLAYER : screen.mob();
		Component title = Component.translatable("ucm.animator.new.title", mob.getDescription());
		Selector<UsedFor> used = UsedFor.selector();
		UIElement usedRow = EditorScreen.field("ucm.animator.used_for", used);
		usedRow.setDisplay(screen.mob() != null);
		Dialogs.name(screen, title, EntityType.getKey(mob).getPath() + "_", name -> {
			Component mobName = screen.mob() == null && NAME.matcher(name).matches() ? StartAnimator.mobName(name) : null;
			if (mobName != null) return mobName;
			UsedFor use = used.getValue();
			Component why = use.refused(mob, drafts.all());
			return why != null ? why : refused(name, n -> screen.make(n, use));
		}, Dialogs.text(Component.empty()), usedRow);
	}

	private void askCopy() {
		Clip clip = screen.clip();
		String from = clip.animation().id().getPath();
		Dialogs.name(screen, Component.translatable("ucm.animator.duplicate.title", from), from.substring(from.lastIndexOf('/') + 1) + "_copy",
			name -> refused(name, n -> {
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
		create.setText("ucm.animator.new");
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
		duplicate.setActive(screen.clip() != null);
		delete.setDisplay(screen.entry() != null && screen.canDelete(screen.entry()));
		toggles.clear();
		tabs.setDisplay(hasTabs());
		rows(entries, screen.mob());
		if (screen.mob() != null && search.getText().isBlank() && filter != Filter.ATTACKS && drafts.originals().isEmpty())
			note("ucm.animator.native.none");
		if (screen.mob() != null || search.getText().isBlank()) return;
		mobRows = 0;
		EditorClient.mobAttacks.stream().flatMap(attack -> attack.types().stream()).distinct().filter(Who::isMob)
			.sorted(Comparator.comparing(mob -> mob.getDescription().getString()))
			.forEach(mob -> rows(Entry.attacks(mob, EditorClient.mobAttacks, drafts), mob));
		if (mobRows > MOST) note("ucm.animator.search.more");
	}

	private boolean hasTabs() {
		return screen.mob() != null || !search.getText().isBlank();
	}

	private void rows(List<Entry> found, @Nullable EntityType<?> mob) {
		Filter shown = hasTabs() ? filter : Filter.ALL;
		Component group = null;
		for (Entry entry : found) {
			boolean attack = entry.goal() != null;
			if (shown == (attack ? Filter.ANIMATIONS : Filter.ATTACKS) || !finds(entry, mob)) continue;
			if (mob != screen.mob() && ++mobRows > MOST) continue;
			Component header = mob == screen.mob() ? entry.group() : mob.getDescription();
			if (!header.equals(group)) header(header);
			group = header;
			Component label = label(found, entry);
			Component name = screen.unsaved(entry) ? Component.translatable("ucm.animator.unsaved.mark", label) : label;
			UIElement row = row(name, entry.id().toString(), entry.equals(screen.entry()), entry.phase() == null ? 8 : 18, () -> {
				screen.pick(mob);
				screen.open(entry);
			});
			if (mob == screen.mob()) row.addEventListener(UIEvents.MOUSE_DOWN, e -> {
				if (e.button != 1 || !screen.canDelete(entry)) return;
				hide();
				FileMenu.open(screen.getModularUI(), e, TreeBuilder.Menu.start().leaf("ucm.editor.file.delete", () -> screen.delete(entry)));
			});
			if (mob == screen.mob() && (screen.entry() == null || !entry.id().equals(screen.entry().id()))) row.addChild(toggle(entry.id()));
		}
	}

	private Button toggle(ResourceLocation id) {
		Button toggle = new Button();
		toggle.noText().addPreIcon(DynamicTexture.of(() -> screen.along.has(id) && EditorTheme.current() == EditorTheme.LIGHT ? Themes.PLAY_ON_BLUE : Themes.PLAY))
			.setOnClick(e -> {
				screen.along.flip(id);
				toggles.forEach((each, of) -> Themes.mark(each, screen.along.has(of)));
				screen.refreshValues();
				search.focus();
			}).style(s -> s.tooltips(Component.translatable("ucm.animator.along"), Component.translatable("ucm.animator.along.tooltip")));
		toggle.layout(l -> l.width(12).height(12).paddingAll(1));
		Themes.mark(toggle, screen.along.has(id));
		toggles.put(toggle, id);
		return toggle;
	}

	private Component label(List<Entry> found, Entry entry) {
		Component label = entry.label();
		boolean ambiguous = found.stream().anyMatch(other -> !other.namespace().equals(entry.namespace()) &&
			other.group().equals(entry.group()) && other.label().equals(label));
		return ambiguous ? Component.translatable("ucm.animator.namespace", label, entry.namespace()) : label;
	}

	private boolean finds(Entry entry, @Nullable EntityType<?> mob) {
		String text = entry.group().getString() + " " + entry.title().getString() + " " + entry.id();
		if (entry.goal() != null) text += " " + entry.goal().goal() + " " + mob.getDescription().getString() + " " + EntityType.getKey(mob);
		return matches(text);
	}
}
