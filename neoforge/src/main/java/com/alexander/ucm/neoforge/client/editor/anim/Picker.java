package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.Attacks;
import com.alexander.ucm.editor.anim.AnimationUses;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.client.editor.EditorScreen;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.FileMenu;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.neoforge.client.move.ClientAttacks;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.alexander.ucm.platform.PlatformHelper;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class Picker extends Browser {
	private static final Pattern NAME = Pattern.compile("(?=.{1,64}$)[a-z0-9_-]+(\\.[a-z0-9_-]+)*");

	private record Chosen(@Nullable EntityType<?> mob, Entry entry) {
	}

	private final AnimationScreen screen;
	private final Drafts drafts;
	private final Button previous = new Button(), next = new Button(), open = new Button(), create = new Button(), duplicate = new Button(),
		delete = new Button();
	private final WeaponNames weapons = new WeaponNames();
	private final TileModels models;
	private List<Entry> entries = List.of();
	@Nullable
	private AnimationUses uses;
	// the attacks the uses came from
	@Nullable
	private Attacks usedIn;
	private final Map<EntityType<?>, Map<Entry, String>> searchText = new HashMap<>();

	Picker(AnimationScreen screen, Drafts drafts) {
		super(96, 104, 90, 170);
		this.screen = screen;
		this.drafts = drafts;
		models = new TileModels(screen, drafts);
		button.layout(l -> l.flex(1).minWidth(24).maxWidth(260));
		previous.noText().addPreIcon(Themes.PREVIOUS).setOnClick(e -> step(-1)).style(s -> s.tooltips(Component.translatable("ucm.animator.previous", EditorKeys.name(EditorKeys.PREVIOUS_ANIMATION))));
		next.noText().addPreIcon(Themes.NEXT).setOnClick(e -> step(1)).style(s -> s.tooltips(Component.translatable("ucm.animator.next", EditorKeys.name(EditorKeys.NEXT_ANIMATION))));
		layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2)).addChildren(button, previous, next);
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.search.tooltip", EditorKeys.name(EditorKeys.FIND))));
		open.setText("ucm.animator.browser.open").setOnClick(e -> take(chosen()));
		open.setId("browser_open");
		open.layout(l -> l.flexGrow(1));
		create.setOnClick(e -> {
			hide();
			askName();
		});
		duplicate.setText("ucm.animator.duplicate").setOnClick(e -> {
			Entry entry = picked();
			hide();
			askCopy(entry);
		});
		delete.setText("ucm.editor.delete").setOnClick(e -> {
			Entry entry = picked();
			hide();
			screen.delete(entry);
		});
		create.layout(l -> l.flexGrow(1));
		duplicate.layout(l -> l.flexGrow(1));
		Button blockbench = new Button();
		blockbench.setText("ucm.import.button").setOnClick(e -> {
			hide();
			screen.importBlockbench();
		});
		button(open);
		button(duplicate);
		button(delete);
		button(create);
		button(blockbench);
	}

	private Entry picked() {
		return ((Chosen) chosen().key()).entry();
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

	private void askCopy(Entry entry) {
		Clip clip = drafts.clip(entry.id());
		String from = clip.animation().id().getPath();
		Dialogs.name(screen, Component.translatable("ucm.animator.duplicate.title", from), from.substring(from.lastIndexOf('/') + 1) + "_copy",
			name -> refused(name, n -> {
				ResourceLocation file = drafts.original(entry.id()) != null ? screen.who.file() : Drafts.inPack(clip.file().getPath());
				Clip made = drafts.copy(clip, file, n);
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
		forget();
		create.setText("ucm.animator.new");
		if (isOpen()) reload();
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
	public void show() {
		selected = screen.entry() == null ? null : new Chosen(screen.mob(), screen.entry());
		super.show();
	}

	// search results can be another mob's, those only open
	@Override
	protected void chose() {
		Tile tile = chosen();
		Chosen chosen = tile == null ? null : (Chosen) tile.key();
		boolean here = chosen != null && chosen.mob() == screen.mob();
		open.setActive(chosen != null);
		// a mob's own one has no clip while it loads or if it can't be read
		duplicate.setActive(here && drafts.clip(chosen.entry().id()) != null);
		delete.setActive(here && screen.canDelete(chosen.entry()));
	}

	@Override
	protected void frame() {
		models.frame();
	}

	@Override
	void hide() {
		super.hide();
		models.clear();
		forget();
	}

	private void forget() {
		uses = null;
		weapons.clear();
		searchText.clear();
	}

	@Override
	public void screenTick() {
		if (uses != null && usedIn != ClientAttacks.attacks()) entries(entries);
		super.screenTick();
	}

	@Override
	protected List<Category> categories() {
		return screen.mob() == null ? playerCategories() : mobCategories();
	}

	private List<Category> mobCategories() {
		List<Category> categories = new ArrayList<>();
		categories.add(mobCategory(ALL, Component.translatable("ucm.animator.browser.all"), entry -> true));
		categories.add(mobCategory("attacks", Component.translatable("ucm.animator.group.mob"), entry -> entry.goal() != null));
		categories.add(mobCategory("animations", Component.translatable("ucm.animator.group.animations"), Entry::loose));
		entries.stream().filter(entry -> entry.goal() == null && !entry.loose()).findFirst().ifPresent(first ->
			categories.add(mobCategory("native", first.group(), entry -> entry.goal() == null && !entry.loose())));
		return categories;
	}

	private Category mobCategory(String key, Component name, Predicate<Entry> shown) {
		return new Category(key, name, () -> entries.stream().filter(shown).map(entry -> tile(entry, screen.mob(), null, null)).toList());
	}

	private List<Category> playerCategories() {
		if (uses == null) {
			usedIn = ClientAttacks.attacks();
			uses = AnimationUses.of(usedIn.attacks().values(), entries.stream().map(Entry::id).toList());
		}
		Map<ResourceLocation, Entry> byId = entries.stream().collect(Collectors.toMap(Entry::id, Function.identity()));
		List<Category> categories = new ArrayList<>();
		categories.add(new Category(ALL, Component.translatable("ucm.animator.browser.all"), this::all));

		if (!uses.weapons().isEmpty()) categories.add(Category.heading("weapons", Component.translatable("ucm.animator.browser.weapons")));
		if (uses.weapons().containsKey(Optional.<Weapon.Items>empty()))
			categories.add(weaponCategory("weapon_any", Component.translatable("ucm.animator.browser.any"), null));
		uses.weapons().keySet().stream().flatMap(Optional::stream)
			.sorted(Comparator.comparing((Weapon.Items asked) -> weapons.name(asked).getString()))
			.forEach(asked -> categories.add(weaponCategory("weapon_" + WeaponNames.key(asked), weapons.name(asked), asked)));

		if (!uses.combos().isEmpty()) categories.add(Category.heading("combos", Component.translatable("ucm.animator.browser.combos")));
		for (List<Attack> combo : uses.combos()) {
			String key = "combo_" + combo.stream().map(attack -> attack.id().toString()).collect(Collectors.joining(">"));
			categories.add(new Category(key, ComboPreview.title(combo), null, 6, () -> combo.stream()
				.map(attack -> tile(byId.get(attack.animation().animation()), null, attack, attack.holding())).toList()));
		}

		categories.add(new Category("unused", Component.translatable("ucm.animator.browser.unused"),
			() -> entries.stream().filter(entry -> !uses.attacks().containsKey(entry.id())).map(this::tile).toList()));

		if (uses.packs().size() > 1) {
			categories.add(Category.heading("packs", Component.translatable("ucm.animator.browser.packs")));
			uses.packs().forEach((pack, ids) -> categories.add(new Category("pack_" + pack, Component.literal(PlatformHelper.getInstance().modName(pack)), null, 6,
				() -> ids.stream().map(byId::get).map(this::tile).toList())));
		}
		return categories;
	}

	private Category weaponCategory(String key, Component name, @Nullable Weapon.Items asked) {
		ItemStack icon = asked == null ? null : weapons.items(asked).stream().findFirst().orElse(null);
		Set<ResourceLocation> ids = uses.weapons().get(Optional.ofNullable(asked));
		return new Category(key, name, icon, 6, () -> entries.stream().filter(entry -> ids.contains(entry.id())).map(entry -> {
			Attack attack = uses.attacks().get(entry.id()).stream().filter(each -> Objects.equals(each.holding(), asked)).findFirst().orElseThrow();
			return tile(entry, null, attack, asked);
		}).toList());
	}

	// a search also finds the mobs' attacks
	private List<Tile> all() {
		List<Tile> tiles = new ArrayList<>(entries.stream().map(this::tile).toList());
		if (search.getText().isBlank()) return tiles;
		EditorClient.mobAttacks.stream().flatMap(attack -> attack.types().stream()).distinct().filter(Who::isMob)
			.sorted(Comparator.comparing(mob -> mob.getDescription().getString()))
			.forEach(mob -> Entry.attacks(mob, EditorClient.mobAttacks, drafts).forEach(entry -> tiles.add(tile(entry, mob, null, null))));
		return tiles;
	}

	private Tile tile(Entry entry) {
		Attack attack = uses.attacks().containsKey(entry.id()) ? uses.attacks().get(entry.id()).getFirst() : null;
		return tile(entry, null, attack, attack == null ? null : attack.holding());
	}

	// the attack and weapon are only for player animations
	private Tile tile(Entry entry, @Nullable EntityType<?> mob, @Nullable Attack attack, @Nullable Weapon.Items asked) {
		ResourceLocation id = entry.id();
		boolean here = mob == screen.mob();
		Component name = mob == null || entry.goal() != null || entry.loose() ? Component.literal(id.getPath()) : entry.label();
		if (here && screen.unsaved(entry)) name = Component.translatable("ucm.animator.unsaved.mark", name);
		Component line;
		if (!here) line = Component.translatable("ucm.animator.attack", mob.getDescription(), entry.title());
		else if (attack != null && attack.name() != null) line = attack.name();
		else if (asked != null) line = weapons.name(asked);
		else if (attack != null) line = Component.literal(attack.id().getPath());
		else if (entry.goal() != null) line = entry.title();
		else line = entry.loose() ? Component.literal(id.getNamespace()) : entry.group();
		float speed = attack != null && attack.animation() != null && attack.animation().animation().equals(id) ? attack.animation().speed() : 1;
		Consumer<UIEvent> menu = !here ? null : e -> {
			if (!screen.canDelete(entry)) return;
			FileMenu.open(screen.getModularUI(), e, TreeBuilder.Menu.start().leaf("ucm.editor.file.delete", () -> {
				hide();
				screen.delete(entry);
			}));
		};
		return new Tile(id.toString(), name, List.of(line), searched(entry, mob), false, () -> {
			ItemStack main = mob == null ? held(asked) : ItemStack.EMPTY;
			ItemStack off = mob == null ? offhand(main, attack) : ItemStack.EMPTY;
			UIElement picture = models.picture(id, mob, main, off, speed);
			if (here && (screen.entry() == null || !id.equals(screen.entry().id()))) picture.addChild(toggle(id));
			return picture;
		}, () -> {
			screen.pick(mob);
			screen.open(entry);
		}, new Chosen(mob, entry), menu);
	}

	// the picked item if the attack takes it, or else one that it does
	private ItemStack held(@Nullable Weapon.Items asked) {
		ItemStack picked = HeldItem.player();
		if (asked == null || asked.matches(picked)) return picked;
		return weapons.items(asked).stream().findFirst().orElse(picked);
	}

	private ItemStack offhand(ItemStack main, @Nullable Attack attack) {
		ItemStack own = Minecraft.getInstance().player.getOffhandItem();
		if (attack != null && attack.offhand() != null)
			return attack.offhand().matches(own) ? own : weapons.items(attack.offhand()).stream().findFirst().orElse(own);
		Weapon used = ClientMoves.moves().weapon(main, own);
		return used != null && used.twoHanded() ? ItemStack.EMPTY : own;
	}

	private String searched(Entry entry, @Nullable EntityType<?> mob) {
		if (search.getText().isBlank()) return "";
		return searchText.computeIfAbsent(mob, m -> new HashMap<>()).computeIfAbsent(entry, e -> searchable(e, mob));
	}

	private String searchable(Entry entry, @Nullable EntityType<?> mob) {
		StringBuilder text = new StringBuilder(entry.group().getString() + " " + entry.title().getString() + " " + entry.id()
			+ " " + PlatformHelper.getInstance().modName(entry.id().getNamespace()));
		if (entry.goal() != null) text.append(' ').append(entry.goal().goal()).append(' ').append(mob.getDescription().getString())
			.append(' ').append(EntityType.getKey(mob));
		if (mob == null) {
			for (Attack attack : uses.attacks().getOrDefault(entry.id(), List.of())) {
				text.append(' ').append(attack.id());
				if (attack.name() != null) text.append(' ').append(attack.name().getString());
				if (attack.holding() != null) text.append(' ').append(weapons.searched(attack.holding()));
			}
			for (List<Attack> combo : uses.combos()) {
				if (AnimationUses.played(combo).contains(entry.id())) text.append(' ').append(ComboPreview.title(combo).getString());
			}
		}
		return text.toString().toLowerCase(Locale.ROOT);
	}

	private Button toggle(ResourceLocation id) {
		Button toggle = new Button();
		toggle.setId("along");
		toggle.noText().addPreIcon(DynamicTexture.of(() -> screen.along.has(id) && EditorTheme.current() == EditorTheme.LIGHT ? Themes.PLAY_ON_BLUE : Themes.PLAY))
			.setOnClick(e -> {
				screen.along.flip(id);
				screen.refreshValues();
				search.focus();
			}).style(s -> s.tooltips(Component.translatable("ucm.animator.along"), Component.translatable("ucm.animator.along.tooltip")));
		// or the tile under it gets picked
		toggle.addEventListener(UIEvents.MOUSE_DOWN, UIEvent::stopPropagation);
		toggle.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(1).top(3).width(12).height(12).paddingAll(1));
		Themes.mark(toggle, screen.along.has(id));
		// the other tiles with this animation follow
		toggle.addEventListener(UIEvents.TICK, e -> Themes.mark(toggle, screen.along.has(id)));
		return toggle;
	}
}
