package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.WeaponDraft;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.mojang.serialization.DynamicOps;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class WeaponPane extends UIElement {
	private static final int NAMES = 56;

	final UIElement section = column();
	private final AnimationScreen screen;
	private final Drafts drafts;
	private final UIElement weapons = column(), lists = column();
	private final ItemList items = new ItemList("items"), offhand = new ItemList("offhand");
	private final Toggle twoHanded = new Toggle();
	private final Label twoHandedFrom = Dialogs.text(Component.empty());
	private final Label title = new Label();
	private final Button parent, own, dual;
	private final NumberRow priority;
	private final Label priorityFrom = Dialogs.text(Component.empty());
	private Map<ResourceLocation, Component> listed;
	@Nullable
	private List<Object> listedFrom;
	@Nullable
	private ResourceLocation file;
	@Nullable
	private List<Object> shown;

	WeaponPane(AnimationScreen screen) {
		this.screen = screen;
		drafts = screen.drafts;
		layout(l -> l.widthPercent(100).gapAll(3));
		Button add = new Button();
		add.setText("ucm.animator.weapons.add").setOnClick(e -> NewAttack.add(screen));
		add.style(s -> s.tooltips(Component.translatable("ucm.animator.weapons.add.tooltip")));
		add.layout(l -> l.widthPercent(100));
		section.layout(l -> l.marginTop(3).marginBottom(3)).addChildren(header("ucm.animator.weapons"), weapons, add);
		Button back = new Button();
		back.setText("ucm.animator.weapon.back").setOnClick(e -> open(null));
		title.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL));
		title.layout(l -> l.flex(1)).setOverflowVisible(false);
		priority = new NumberRow(Component.translatable("ucm.animator.weapon.priority"), NAMES, -100000, 100000, (value, typed) -> {
			if (typed) draft().startDrag();
			screen.changeMove(() -> weapon().priority(Math.round(value)));
		});
		priority.style(s -> s.tooltips(Component.translatable("ucm.animator.weapon.priority.tooltip")));
		parent = named(Component.empty(), "", () -> open(weapon().parent()));
		parent.style(s -> s.tooltips(Component.translatable("ucm.animator.weapon.parent.tooltip")));
		parent.layout(l -> l.widthPercent(100));
		own = named(Component.empty(), "", () -> open(drafts.makeVersion(weapon().weapon(), HeldItem.player()).file()));
		own.style(s -> s.tooltips(Component.translatable("ucm.animator.weapon.own.tooltip")));
		own.layout(l -> l.widthPercent(100));
		dual = named(Component.translatable("ucm.animator.weapon.dual"), "", () -> open(drafts.makeDual(weapon()).file()));
		dual.style(s -> s.tooltips(Component.translatable("ucm.animator.weapon.dual.tooltip")));
		dual.layout(l -> l.widthPercent(100));
		twoHanded.setOnToggleChanged(on -> {
			if (!screen.changeMove(() -> weapon().twoHanded(on))) twoHanded.setOn(!on, false);
		});
		twoHanded.layout(l -> l.widthPercent(100));
		addChildren(line().addChildren(title, back), parent, items, offhand, twoHanded, twoHandedFrom, own, dual, priority, priorityFrom, lists);
	}

	@Nullable
	Draft draft() {
		return file != null && screen.onAttack() && !screen.onHits() && screen.attack() != null && drafts.has(file) ? weapon() : null;
	}

	private WeaponDraft weapon() {
		return drafts.weapon(file);
	}

	boolean canUndo(Draft last) {
		return screen.attack() != null && drafts.removable(last) != null;
	}

	void undo(Draft last) {
		WeaponDraft made = drafts.removable(last);
		drafts.remove(made);
		open(made.file().equals(file) ? made.parent() : file);
	}

	boolean canRedo(@Nullable Draft last) {
		return screen.attack() != null && drafts.canPutBack(last);
	}

	void redo() {
		screen.tab(Tab.MOVE);
		open(drafts.putBackWeapon().file());
	}

	private void open(@Nullable ResourceLocation picked) {
		file = picked;
		screen.changeMove(() -> null);
	}

	boolean refresh() {
		Attack attack = screen.attack();
		if (file != null && !drafts.has(file)) file = null;
		boolean up = file != null && attack != null;
		setDisplay(up);
		if (attack == null) return false;
		if (!up) {
			list(attack.move().id());
			return false;
		}
		ItemStack held = HeldItem.player();
		List<Object> from = List.of(file, attack.move().id(), held.getItem(), held.getComponentsPatch(), drafts.moves(), Draft.edits(), drafts.chain(file));
		if (!from.equals(shown)) rebuild(attack.move().id(), held);
		shown = from;
		return true;
	}

	private void list(ResourceLocation move) {
		List<Object> from = List.of(move, drafts.moves(), Draft.edits(), drafts.weaponCount());
		if (from.equals(listedFrom)) return;
		listedFrom = from;
		Map<ResourceLocation, Component> found = new LinkedHashMap<>();
		for (Weapon weapon : drafts.weapons()) {
			List<Component> slots = slots(weapon, move);
			if (!slots.isEmpty()) found.put(weapon.file(), Component.translatable("ucm.animator.weapons.row", weapon.id().toString(), ComponentUtils.formatList(slots, Component.literal(", "))));
		}
		if (found.equals(listed)) return;
		listed = found;
		weapons.clearAllChildren();
		if (found.isEmpty()) weapons.addChild(Dialogs.text(Component.translatable("ucm.animator.weapons.none")));
		found.forEach((weapon, name) -> weapons.addChild(named(name, weapon.toString(), () -> open(weapon)).layout(l -> l.widthPercent(100))));
	}

	private static List<Component> slots(Weapon weapon, ResourceLocation move) {
		List<Component> slots = new ArrayList<>();
		for (Weapon.State state : Weapon.State.values()) {
			List<Move> combo = weapon.list(state);
			for (int i = 0; i < combo.size(); i++) {
				if (combo.get(i).id().equals(move)) slots.add(Component.translatable("ucm.animator.slot." + state.name().toLowerCase(Locale.ROOT), i + 1));
			}
		}
		weapon.keys().keySet().stream().sorted().filter(key -> weapon.keys().get(key).id().equals(move))
			.forEach(key -> slots.add(Component.translatable("ucm.animator.slot.key", key)));
		return slots;
	}

	private void rebuild(ResourceLocation open, ItemStack held) {
		JsonObject json = weapon().json();
		Weapon weapon = weapon().weapon();
		ResourceLocation from = weapon().parent();
		title.setText(Component.literal(id(file).toString()));
		parent.setDisplay(from != null);
		if (from != null) parent.setText(Component.translatable("ucm.animator.weapon.parent", id(from).toString())).setActive(drafts.has(from));
		own.setText(Component.translatable("ucm.animator.weapon.own", held.getHoverName()));
		own.setDisplay(weapon != null && weapon.equals(drafts.group(held)));
		boolean both = weapon != null && weapon.twoHanded(), canSwitch = weapon == null || weapon.offhand() == null;
		dual.setDisplay(weapon != null && !both && canSwitch && !drafts.hasDual(file));
		Component name = Component.translatable("ucm.animator.weapon.two_handed");
		twoHanded.setText(canSwitch ? name : name.copy().withColor(EditorTheme.current().faded)).setOn(both, false).setActive(canSwitch);
		twoHanded.style(s -> s.tooltips(Component.translatable(canSwitch ? "ucm.animator.weapon.two_handed.tooltip" : "ucm.animator.weapon.two_handed.offhand")));
		twoHandedFrom.setDisplay(from != null && both && !json.has("two_handed"));
		if (from != null) twoHandedFrom.setText(Component.translatable("ucm.animator.weapon.from", id(from).getPath()));
		int typed = json.has("priority") ? json.get("priority").getAsInt() : 0;
		priority.show(weapon == null ? typed : weapon.priority(), 0, 200, 1, true);
		priorityFrom.setDisplay(from != null && !json.has("priority"));
		if (from != null) priorityFrom.setText(Component.translatable("ucm.animator.weapon.priority.from", id(from).getPath()));
		items.refresh(from, false);
		offhand.refresh(from, both);
		lists.clearAllChildren();
		for (Weapon.State state : Weapon.State.values()) combo(json, state, weapon, from);
		JsonObject keys = json.has("keys") ? json.getAsJsonObject("keys") : new JsonObject();
		boolean theirs = weapon != null && weapon.keys().size() > keys.size();
		lists.addChild(top("ucm.animator.weapon.keys", theirs ? from(from) : null));
		for (int key = 1; key <= 4; key++) key(keys.get(String.valueOf(key)), key, open, weapon, from);
	}

	private void combo(JsonObject json, Weapon.State state, @Nullable Weapon weapon, @Nullable ResourceLocation from) {
		boolean own = json.has(WeaponDraft.field(state));
		List<String> moves = own || weapon == null ? strings(json, WeaponDraft.field(state)) : weapon.list(state).stream().map(move -> move.id().toString()).toList();
		boolean theirs = !own && !moves.isEmpty();
		lists.addChild(top("ucm.animator.new_attack.slot." + state.name().toLowerCase(Locale.ROOT), theirs ? from(from) : own && from != null ? reset(state, from) : null));
		if (moves.isEmpty()) lists.addChild(Dialogs.text(Component.translatable("ucm.animator.weapon.none")));
		for (int i = 0; i < moves.size(); i++) {
			int at = i;
			Button up = icon(Themes.UP, "up", () -> screen.changeMove(() -> weapon().reorder(state, at, at - 1)));
			Button down = icon(Themes.DOWN, "down", () -> screen.changeMove(() -> weapon().reorder(state, at, at + 1)));
			up.setActive(i > 0);
			down.setActive(i < moves.size() - 1);
			Button remove = icon(Themes.REMOVE, "remove", () -> screen.changeMove(() -> state == Weapon.State.ATTACK && moves.size() == 1 ? reason("last_attack") : weapon().remove(state, at)));
			lists.addChild(line().addChildren(move(ResourceLocation.parse(moves.get(i)), theirs ? from : null), up, down, remove));
		}
	}

	private UIElement top(String key, @Nullable UIElement beside) {
		UIElement top = line().addChild(header(key).layout(l -> l.flex(1).marginTop(0)));
		if (beside != null) top.addChild(beside);
		return top.layout(l -> l.marginTop(4));
	}

	private Label from(ResourceLocation parent) {
		Label from = new Label();
		from.setText(Component.translatable("ucm.animator.weapon.from", id(parent).getPath()));
		from.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL));
		from.layout(l -> l.flex(2)).setOverflowVisible(false);
		return from;
	}

	private Button reset(Weapon.State state, ResourceLocation parent) {
		Button reset = new Button();
		reset.setText("ucm.animator.weapon.reset").setOnClick(e -> screen.changeMove(() -> weapon().inherit(state)));
		reset.style(s -> s.tooltips(Component.translatable("ucm.animator.weapon.reset.tooltip", id(parent).toString())));
		return reset;
	}

	private void key(@Nullable JsonElement bound, int key, ResourceLocation open, @Nullable Weapon weapon, @Nullable ResourceLocation from) {
		boolean theirs = bound == null && weapon != null && weapon.keys().containsKey(key);
		ResourceLocation move = theirs ? weapon.keys().get(key).id() : bound == null ? null : ResourceLocation.parse(bound.getAsString());
		Button set = icon(Themes.ADD, "set", () -> screen.changeMove(() -> weapon().key(key, open)));
		set.setActive(!open.equals(move));
		Button clear = icon(Themes.REMOVE, from == null ? "clear" : "clear.parent", () -> screen.changeMove(() -> weapon().key(key, null)));
		clear.setActive(bound != null);
		UIElement name = move == null ? new Label().setText("ucm.animator.weapon.none").layout(l -> l.flex(1)) : move(move, theirs ? from : null);
		lists.addChild(line().addChildren(new Label().setText(Component.translatable("ucm.animator.slot.key", key)).layout(l -> l.width(30)), name, set, clear));
	}

	private UIElement move(ResourceLocation move, @Nullable ResourceLocation from) {
		Component name = Component.literal(move.getNamespace().equals(file.getNamespace()) ? move.getPath() : move.toString());
		return named(from == null ? name : name.copy().withColor(EditorTheme.current().syntax.punctuation()), move.toString(), () -> {
			ResourceLocation weapon = file;
			file = null;
			screen.list().stream().filter(row -> move.equals(row.move()))
				.min(Comparator.comparing(row -> row.weapon() == null || !weapon.equals(row.weapon().withPrefix(Moves.WEAPONS))))
				.ifPresent(screen::open);
			screen.changeMove(() -> null);
		}).layout(l -> l.flex(1));
	}

	private static ResourceLocation id(ResourceLocation file) {
		return file.withPath(file.getPath().substring(Moves.WEAPONS.length()));
	}

	private static List<String> strings(JsonObject json, String field) {
		List<String> strings = new ArrayList<>();
		if (json.get(field) instanceof JsonArray list) list.forEach(each -> strings.add(each.getAsString()));
		return strings;
	}

	private static String reason(String key) {
		return Component.translatable("ucm.animator.weapon." + key).getString();
	}

	private DynamicOps<JsonElement> ops() {
		return screen.drafts.moves().ops();
	}

	private static String names(ItemEnchantments enchantments) {
		return enchantments.entrySet().stream().map(each -> Enchantment.getFullname(each.getKey(), each.getIntValue()).getString()).collect(Collectors.joining(", "));
	}

	private static UIElement column() {
		return new UIElement().layout(l -> l.widthPercent(100).gapAll(3));
	}

	private static UIElement line() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
	}

	private static UIElement header(String key) {
		Label header = new Label();
		header.setText(Component.translatable(key).withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)));
		return header.layout(l -> l.widthPercent(100).marginTop(4));
	}

	private static Button named(Component name, String id, Runnable click) {
		Button button = new Button();
		button.setText(name).setOnClick(e -> click.run());
		button.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.HOVER_ROLL));
		button.text.layout(l -> l.flex(1)).setOverflowVisible(false);
		button.style(s -> s.tooltips(Component.literal(id)));
		return button;
	}

	private static Button icon(IGuiTexture icon, String name, Runnable click) {
		Button button = new Button();
		button.noText().addPreIcon(icon).setOnClick(e -> click.run());
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.weapon." + name)));
		button.layout(l -> l.width(14));
		return button;
	}

	private final class ItemList extends UIElement {
		private final String field;
		private final UIElement rows = column();
		private final ItemSearch search = new ItemSearch(this);

		ItemList(String field) {
			this.field = field;
			layout(l -> l.widthPercent(100).gapAll(3)).addChildren(rows, search);
		}

		void refresh(@Nullable ResourceLocation from, boolean away) {
			JsonArray ids = weapon().items(field);
			boolean theirs = !weapon().json().has(field) && !ids.isEmpty();
			rows.clearAllChildren();
			rows.addChild(top("ucm.animator.weapon." + field, theirs ? from(from) : null));
			if (ids.isEmpty()) rows.addChild(Dialogs.text(Component.translatable(away ? "ucm.animator.weapon.offhand.away" : "ucm.animator.weapon.offhand.any")));
			for (int i = 0; i < ids.size(); i++) {
				int at = i;
				Button remove = icon(Themes.REMOVE, "remove", () -> screen.changeMove(() -> {
					JsonArray left = weapon().items(field);
					left.remove(at);
					String refused = weapon().items(field, left);
					return refused != null && left.isEmpty() ? reason("last_item") : refused;
				}));
				remove.setActive(!theirs || ids.size() > 1);
				rows.addChild(line().addChildren(name(ids.get(i), theirs), remove));
			}
			search.button.setActive(!away);
		}

		private UIElement name(JsonElement entry, boolean theirs) {
			Label label = new Label();
			String id = (entry instanceof JsonObject special ? special.get("item") : entry).getAsString();
			boolean installed = !id.startsWith("#") && BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(id));
			Component name = installed ? BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)).getDescription() : Component.literal(id);
			if (entry instanceof JsonObject special && special.get("components") instanceof JsonObject components) name = special(name, components);
			label.setText(theirs ? name.copy().withStyle(s -> s.withItalic(true).withColor(EditorTheme.current().faded)) : name);
			label.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL));
			label.style(s -> s.tooltips(Component.literal(entry.isJsonObject() ? entry.toString() : id)));
			return label.layout(l -> l.flex(1)).setOverflowVisible(false);
		}

		private Component special(Component name, JsonObject components) {
			Optional<? extends Component> own = DataComponentPatch.CODEC.parse(ops(), components).result().orElse(DataComponentPatch.EMPTY).get(DataComponents.ITEM_NAME);
			boolean named = own != null && own.isPresent();
			List<String> rest = new ArrayList<>();
			for (Map.Entry<String, JsonElement> each : components.entrySet()) {
				String key = each.getKey().replace("minecraft:", "");
				if (key.endsWith("enchantments")) rest.add(ItemEnchantments.CODEC.parse(ops(), each.getValue()).result().map(WeaponPane::names).orElse(each.getValue().toString()));
				else if (!named) rest.add(key + "=" + each.getValue());
			}
			Component base = named ? own.get() : name;
			return rest.isEmpty() ? base : base.copy().append(rest.stream().collect(Collectors.joining(", ", " [", "]")));
		}
	}

	private final class ItemSearch extends SearchList {
		private final ItemList list;
		private List<ItemStack> all = List.of();

		ItemSearch(ItemList list) {
			this.list = list;
			name(Component.translatable("ucm.animator.weapon.add_item"));
			button.layout(l -> l.widthPercent(100));
			layout(l -> l.widthPercent(100)).addChild(button);
		}

		@Override
		void show() {
			all = HeldItem.all();
			super.show();
		}

		@Override
		protected void fill() {
			JsonArray taken = weapon().items(list.field);
			exact(taken);
			String typed = search.getText().trim().toLowerCase(Locale.ROOT);
			if (typed.isEmpty()) {
				note("ucm.animator.weapon.type");
			} else if (typed.startsWith("#")) {
				Stream<String> known = BuiltInRegistries.ITEM.getTagNames().map(tag -> "#" + tag.location()).filter(this::matches).sorted();
				ResourceLocation own = ResourceLocation.tryParse(typed.substring(1));
				if (own != null && !own.getPath().isEmpty()) known = Stream.concat(known, Stream.of("#" + own)).distinct();
				rows(taken, known.map(tag -> Map.entry(tag, Component.literal(tag))));
			} else {
				rows(taken, all.stream().map(stack -> Map.entry(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getHoverName()))
					.filter(item -> matches(item.getValue().getString() + " " + item.getKey())));
			}
		}

		private void exact(JsonArray taken) {
			ItemStack held = Minecraft.getInstance().player.getMainHandItem();
			JsonElement entry = WeaponDraft.entry(held);
			Component name = Component.translatable("ucm.animator.weapon.exact", held.getHoverName());
			if (entry.isJsonObject() && !taken.contains(entry) && matches(name.getString() + " " + entry)) row(name, entry.toString(), false, 2, () -> add(entry));

			JsonObject enchanted = WeaponDraft.enchanted(held, ops());
			if (enchanted == null || taken.contains(enchanted)) return;
			Component full = Component.translatable("ucm.animator.weapon.enchanted", held.getHoverName(), names(EnchantmentHelper.getEnchantmentsForCrafting(held)));
			if (matches(full.getString() + " " + enchanted)) row(full, enchanted.toString(), false, 2, () -> add(enchanted));
		}

		private void rows(JsonArray taken, Stream<? extends Map.Entry<String, Component>> found) {
			List<? extends Map.Entry<String, Component>> rows = found.filter(row -> !taken.contains(new JsonPrimitive(row.getKey()))).limit(MOST + 1).toList();
			rows.stream().limit(MOST).forEach(row -> row(row.getValue(), row.getKey(), false, 2, () -> add(new JsonPrimitive(row.getKey()))));
			if (rows.size() > MOST) note("ucm.animator.search.more");
		}

		private void add(JsonElement entry) {
			screen.changeMove(() -> {
				JsonArray items = weapon().items(list.field);
				items.add(entry);
				return weapon().items(list.field, items);
			});
		}
	}
}
