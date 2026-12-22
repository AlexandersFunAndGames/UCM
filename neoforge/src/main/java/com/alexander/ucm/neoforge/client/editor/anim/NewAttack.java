package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.WeaponDraft;
import com.alexander.ucm.move.Weapon;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

final class NewAttack extends SearchList {
	private static final int LISTS = Weapon.State.values().length;

	private final AnimationScreen screen;
	private final Drafts drafts;
	private final Label refused = Dialogs.text(Component.empty());
	private List<ItemStack> items = List.of();
	@Nullable
	private Weapon weapon;
	@Nullable
	private Item item;
	private final Selector<Integer> slot = new Selector<>();

	private NewAttack(AnimationScreen screen) {
		this.screen = screen;
		drafts = screen.drafts;
		button.layout(l -> l.widthPercent(100));
		layout(l -> l.widthPercent(100)).addChild(button);
		ItemStack held = HeldItem.player();
		ResourceLocation open = screen.entry() == null ? null : screen.entry().weapon();
		drafts.weapons().stream().filter(each -> open == null ? each.matches(held) : each.id().equals(open)).findFirst().ifPresentOrElse(this::pick, () -> name(Component.translatable("ucm.animator.new_attack.pick")));
		slot.setCandidates(IntStream.range(0, LISTS + 4).boxed().toList()).setSelected(0, false);
		slot.setCandidateUIProvider(s -> new Label().setText(slotName(s == null ? 0 : s)));
		slot.layout(l -> l.widthPercent(100));
		slot.style(s -> s.tooltips(Component.translatable("ucm.animator.new_attack.slot.tooltip")));
		slot.setOnValueChanged(value -> refused.setText(Component.empty()));
	}

	static void open(AnimationScreen screen) {
		NewAttack form = new NewAttack(screen);
		Dialog dialog = Dialogs.name(screen, Component.translatable("ucm.animator.new_attack"), "", form::make, form.refused,
			Dialogs.text(Component.translatable("ucm.animator.new_attack.weapon")), form, Dialogs.text(Component.translatable("ucm.animator.new_attack.slot")), form.slot);
		form.keepOpen(dialog);
	}

	static void add(AnimationScreen screen) {
		NewAttack form = new NewAttack(screen);
		ResourceLocation move = screen.attack().move().id();
		Dialog dialog = new Dialog();
		dialog.titleBar.setDisplay(false);
		dialog.addContent(Dialogs.text(Component.translatable("ucm.animator.weapons.add")))
			.addContent(Dialogs.text(Component.translatable("ucm.animator.new_attack.weapon"))).addContent(form)
			.addContent(Dialogs.text(Component.translatable("ucm.animator.new_attack.slot"))).addContent(form.slot).addContent(form.refused);
		dialog.addButton(new Button().setText("ucm.animator.weapons.add.confirm").setOnClick(e -> {
			Component why = form.refusedSlot();
			if (why == null) {
				String failed = form.put(move);
				if (failed != null) why = Component.literal(failed);
			}
			if (why != null) {
				form.refused.setText(why);
				return;
			}
			dialog.close();
			screen.changeMove(() -> null);
		}));
		dialog.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> dialog.close()));
		screen.show(dialog);
		form.keepOpen(dialog);
	}

	private void keepOpen(Dialog dialog) {
		dialog.addExternalElement(list).addExternalElement(slot.dialog);
		dialog.setOnClose(() -> {
			hide();
			slot.hide();
		});
	}

	static void show(AnimationScreen screen, ResourceLocation move) {
		screen.list().stream().filter(row -> move.equals(row.move())).findFirst().ifPresent(screen::open);
	}

	private static Component slotName(int slot) {
		if (slot >= LISTS) return Component.translatable("ucm.animator.slot.key", slot - LISTS + 1);
		return Component.translatable("ucm.animator.new_attack.slot." + Weapon.State.values()[slot].name().toLowerCase(Locale.ROOT));
	}

	private void pick(Weapon picked) {
		weapon = picked;
		item = null;
		refused.setText(Component.empty());
		name(weaponName(picked));
	}

	private void pick(Item picked) {
		weapon = null;
		item = picked;
		refused.setText(Component.empty());
		name(Component.translatable("ucm.animator.new_attack.new_weapon", picked.getDescription()));
	}

	private static Component weaponName(Weapon weapon) {
		ItemStack first = HeldItem.first(weapon);
		if (first == null) return Component.literal(weapon.id().getPath());
		return Component.translatable("ucm.animator.new_attack.weapon.name", weapon.id().getPath(), first.getHoverName());
	}

	@Override
	void show() {
		items = HeldItem.all();
		super.show();
	}

	@Override
	protected void fill() {
		Collection<Weapon> weapons = drafts.weapons();
		List<Weapon> found = weapons.stream().filter(each -> matches(weaponName(each).getString() + " " + each.id())).toList();
		if (!found.isEmpty()) header(Component.translatable("ucm.animator.new_attack.weapons"));
		found.forEach(each -> row(weaponName(each), each.id().toString(), weapon != null && weapon.id().equals(each.id()), 8, () -> pick(each)));
		if (search.getText().isBlank()) {
			note("ucm.animator.item.type");
			return;
		}
		List<ItemStack> free = items.stream().filter(stack -> matches(stack.getHoverName().getString() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem())))
			.filter(stack -> weapons.stream().noneMatch(each -> each.matches(stack))).toList();
		if (free.isEmpty()) return;
		header(Component.translatable("ucm.animator.new_attack.new"));
		free.stream().limit(MOST).forEach(stack -> row(Component.translatable("ucm.animator.new_attack.new_weapon", stack.getHoverName()), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
			item == stack.getItem(), 8, () -> pick(stack.getItem())));
		if (free.size() > MOST) note("ucm.animator.search.more");
	}

	@Nullable
	private Component refusedSlot() {
		if (weapon == null && item == null) return Component.translatable("ucm.animator.new_attack.no_weapon");
		int key = slot.getValue() - LISTS + 1;
		if (weapon != null && weapon.keys().containsKey(key)) return Component.translatable("ucm.animator.new_attack.key_taken", key);
		return null;
	}

	@Nullable
	private String put(ResourceLocation move) {
		int picked = slot.getValue(), key = picked - LISTS + 1;
		WeaponDraft on = weapon != null ? drafts.weapon(weapon.file()) : newWeapon(move);
		String failed = null;
		if (key > 0) failed = on.key(key, move);
		else if (weapon != null || picked > 0) failed = on.add(Weapon.State.values()[picked], move);
		if (failed != null && weapon == null) drafts.drop(on);
		return failed;
	}

	@Nullable
	private Component make(String name) {
		Component why = refusedSlot();
		if (why == null) why = Picker.refused(name, n -> true);
		if (why != null) return why;
		Attack made = drafts.makeAttack(name);
		if (made == null) return Component.translatable("ucm.animator.new.taken", name);
		ResourceLocation move = made.move().id();
		String failed = put(move);
		if (failed != null) {
			drafts.drop(made);
			return Component.literal(failed);
		}
		HeldItem.own();
		show(screen, move);
		screen.tab(Tab.MOVE);
		return null;
	}

	private WeaponDraft newWeapon(ResourceLocation attack) {
		ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
		String base = id.getPath().replace('/', '_');
		WeaponDraft made = drafts.makeWeapon(base, id, attack);
		for (int i = 2; made == null; i++) made = drafts.makeWeapon(base + "_" + i, id, attack);
		return made;
	}
}
