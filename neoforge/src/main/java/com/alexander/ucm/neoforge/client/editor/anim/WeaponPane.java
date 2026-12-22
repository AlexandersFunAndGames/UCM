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
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

final class WeaponPane extends UIElement {
	private static final int NAMES = 56;

	final UIElement section = column();
	private final AnimationScreen screen;
	private final Drafts drafts;
	private final UIElement weapons = column(), items = column(), lists = column();
	private final Label title = new Label();
	private final NumberRow priority;
	private Map<ResourceLocation, Component> listed;
	@Nullable
	private List<Object> listedFrom;
	@Nullable
	private ResourceLocation file;
	@Nullable
	private JsonObject shown;
	@Nullable
	private ResourceLocation shownFor;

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
		addChildren(line().addChildren(title, back), header("ucm.animator.weapon.items"), items, new ItemSearch(), priority, lists);
	}

	@Nullable
	Draft draft() {
		return file != null && screen.onAttack() && !screen.onHits() && screen.attack() != null && drafts.has(file) ? weapon() : null;
	}

	private WeaponDraft weapon() {
		return drafts.weapon(file);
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
		JsonObject json = weapon().json();
		if (json != shown || !attack.move().id().equals(shownFor)) rebuild(json, attack.move().id());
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
		List<List<Move>> combos = List.of(weapon.attacks(), weapon.sprint(), weapon.jump(), weapon.air(), weapon.sneak());
		List<Component> slots = new ArrayList<>();
		for (Weapon.State state : Weapon.State.values()) {
			List<Move> combo = combos.get(state.ordinal());
			for (int i = 0; i < combo.size(); i++) {
				if (combo.get(i).id().equals(move)) slots.add(Component.translatable("ucm.animator.slot." + state.name().toLowerCase(Locale.ROOT), i + 1));
			}
		}
		weapon.keys().keySet().stream().sorted().filter(key -> weapon.keys().get(key).id().equals(move))
			.forEach(key -> slots.add(Component.translatable("ucm.animator.slot.key", key)));
		return slots;
	}

	private void rebuild(JsonObject json, ResourceLocation open) {
		shown = json;
		shownFor = open;
		title.setText(Component.literal(file.withPath(file.getPath().substring(Moves.WEAPONS.length())).toString()));
		int value = json.has("priority") ? json.get("priority").getAsInt() : 0;
		priority.show(value, 0, 200, 1, true);
		items.clearAllChildren();
		List<String> taken = strings(json, "items");
		for (int i = 0; i < taken.size(); i++) {
			int at = i;
			String id = taken.get(i);
			Label name = new Label();
			name.setText(id.startsWith("#") ? Component.literal(id) : BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)).getDescription());
			name.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL));
			name.style(s -> s.tooltips(Component.literal(id)));
			name.layout(l -> l.flex(1)).setOverflowVisible(false);
			items.addChild(line().addChildren(name, icon(Themes.REMOVE, "remove", () -> screen.changeMove(() -> {
				List<String> left = strings(weapon().json(), "items");
				left.remove(at);
				return left.isEmpty() ? reason("last_item") : weapon().items(left);
			}))));
		}
		lists.clearAllChildren();
		for (Weapon.State state : Weapon.State.values()) combo(json, state);
		lists.addChild(header("ucm.animator.weapon.keys"));
		for (int key = 1; key <= 4; key++) key(json, key, open);
	}

	private void combo(JsonObject json, Weapon.State state) {
		lists.addChild(header("ucm.animator.new_attack.slot." + state.name().toLowerCase(Locale.ROOT)));
		List<String> moves = strings(json, state == Weapon.State.ATTACK ? "attacks" : state.name().toLowerCase(Locale.ROOT));
		if (moves.isEmpty()) lists.addChild(Dialogs.text(Component.translatable("ucm.animator.weapon.none")));
		for (int i = 0; i < moves.size(); i++) {
			int at = i;
			Button up = icon(Themes.UP, "up", () -> screen.changeMove(() -> weapon().reorder(state, at, at - 1)));
			Button down = icon(Themes.DOWN, "down", () -> screen.changeMove(() -> weapon().reorder(state, at, at + 1)));
			up.setActive(i > 0);
			down.setActive(i < moves.size() - 1);
			Button remove = icon(Themes.REMOVE, "remove", () -> screen.changeMove(() -> state == Weapon.State.ATTACK && moves.size() == 1 ? reason("last_attack") : weapon().remove(state, at)));
			lists.addChild(line().addChildren(move(ResourceLocation.parse(moves.get(i))), up, down, remove));
		}
	}

	private void key(JsonObject json, int key, ResourceLocation open) {
		JsonElement bound = json.has("keys") ? json.getAsJsonObject("keys").get(String.valueOf(key)) : null;
		ResourceLocation move = bound == null ? null : ResourceLocation.parse(bound.getAsString());
		Button set = icon(Themes.ADD, "set", () -> screen.changeMove(() -> weapon().key(key, open)));
		set.setActive(!open.equals(move));
		Button clear = icon(Themes.REMOVE, "clear", () -> screen.changeMove(() -> weapon().key(key, null)));
		clear.setActive(move != null);
		UIElement name = move == null ? new Label().setText("ucm.animator.weapon.none").layout(l -> l.flex(1)) : move(move);
		lists.addChild(line().addChildren(new Label().setText(Component.translatable("ucm.animator.slot.key", key)).layout(l -> l.width(30)), name, set, clear));
	}

	private UIElement move(ResourceLocation move) {
		String name = move.getNamespace().equals(file.getNamespace()) ? move.getPath() : move.toString();
		return named(Component.literal(name), move.toString(), () -> {
			ResourceLocation from = file;
			file = null;
			screen.list().stream().filter(row -> move.equals(row.move()))
				.min(Comparator.comparing(row -> row.weapon() == null || !from.equals(row.weapon().withPrefix(Moves.WEAPONS))))
				.ifPresent(screen::open);
			screen.changeMove(() -> null);
		}).layout(l -> l.flex(1));
	}

	private static List<String> strings(JsonObject json, String field) {
		List<String> strings = new ArrayList<>();
		if (json.get(field) instanceof JsonArray list) list.forEach(each -> strings.add(each.getAsString()));
		return strings;
	}

	private static String reason(String key) {
		return Component.translatable("ucm.animator.weapon." + key).getString();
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

	private class ItemSearch extends SearchList {
		private List<ItemStack> all = List.of();

		ItemSearch() {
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
			List<String> taken = strings(weapon().json(), "items");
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

		private void rows(List<String> taken, Stream<? extends Map.Entry<String, Component>> found) {
			List<? extends Map.Entry<String, Component>> rows = found.filter(row -> !taken.contains(row.getKey())).limit(MOST + 1).toList();
			rows.stream().limit(MOST).forEach(row -> row(row.getValue(), row.getKey(), false, 2, () -> screen.changeMove(() -> {
				List<String> items = strings(weapon().json(), "items");
				items.add(row.getKey());
				return weapon().items(items);
			})));
			if (rows.size() > MOST) note("ucm.animator.search.more");
		}
	}
}
