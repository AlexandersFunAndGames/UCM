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
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class NewAttack extends SearchList {
	private static final int LISTS = Weapon.State.values().length;

	private final AnimationScreen screen;
	private final Drafts drafts;
	private final Label refused = Dialogs.text(Component.empty());
	private List<ItemStack> items = List.of();
	@Nullable
	private Weapon weapon;
	@Nullable
	private ItemStack item;
	private final Selector<Integer> slot = new Selector<>();

	private NewAttack(AnimationScreen screen) {
		this.screen = screen;
		drafts = screen.drafts;
		listWidth = 300;
		button.layout(l -> l.widthPercent(100));
		layout(l -> l.widthPercent(100)).addChild(button);
		ItemStack held = HeldItem.player();
		ResourceLocation open = screen.entry() == null ? null : screen.entry().weapon();
		Weapon start = open == null ? drafts.find(held) : drafts.weapons().stream().filter(each -> each.id().equals(open)).findFirst().orElse(null);
		if (start == null) name(Component.translatable("ucm.animator.new_attack.pick"));
		else pick(start);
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

	private void pick(ItemStack picked) {
		weapon = null;
		item = picked;
		refused.setText(Component.empty());
		name(Component.translatable("ucm.animator.new_attack.new_weapon", picked.getHoverName()));
	}

	private void pick(Weapon group, ItemStack only) {
		weapon = group;
		item = only;
		refused.setText(Component.empty());
		name(Component.translatable("ucm.animator.new_attack.only", only.getHoverName()));
	}

	private static Component weaponName(Weapon weapon) {
		ItemStack first = HeldItem.first(weapon.items());
		Component name = first == null ? Component.literal(weapon.id().getPath()) : Component.translatable("ucm.animator.new_attack.weapon.name", weapon.id().getPath(), first.getHoverName());
		if (weapon.offhand() == null) return name;
		ItemStack off = HeldItem.first(weapon.offhand());
		return Component.translatable("ucm.animator.new_attack.weapon.offhand", name, off == null ? Component.translatable("ucm.animator.new_attack.weapon.offhand.missing") : off.getHoverName());
	}

	@Override
	void show() {
		items = HeldItem.all();
		super.show();
	}

	@Override
	protected void fill() {
		Collection<Weapon> weapons = drafts.weapons();
		ItemStack held = HeldItem.player().copy();
		Weapon group = drafts.group(held);
		Component only = Component.translatable("ucm.animator.new_attack.only", held.getHoverName());
		String heldId = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
		boolean offered = group != null && matches(only.getString() + " " + heldId);
		if (offered || weapons.stream().anyMatch(this::matches)) header(Component.translatable("ucm.animator.new_attack.weapons"));
		weapons.forEach(each -> {
			boolean picked = weapon != null && weapon.id().equals(each.id());
			if (matches(each)) row(weaponName(each), each.id().toString(), picked && item == null, 8, () -> pick(each));
			if (offered && each.equals(group)) row(only, heldId, picked && item != null, 14, () -> pick(each, held));
		});
		if (search.getText().isBlank()) {
			note("ucm.animator.item.type");
			return;
		}
		Stream<ItemStack> all = WeaponDraft.entry(held).isJsonObject() ? Stream.concat(Stream.of(held), items.stream()) : items.stream();
		List<ItemStack> free = all.filter(stack -> matches(stack.getHoverName().getString() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem())))
			.filter(stack -> weapons.stream().noneMatch(each -> each.matches(stack))).toList();
		if (free.isEmpty()) return;
		header(Component.translatable("ucm.animator.new_attack.new"));
		free.stream().limit(MOST).forEach(stack -> row(Component.translatable("ucm.animator.new_attack.new_weapon", stack.getHoverName()), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
			weapon == null && item != null && ItemStack.isSameItemSameComponents(item, stack), 8, () -> pick(stack)));
		if (free.size() > MOST) note("ucm.animator.search.more");
	}

	private boolean matches(Weapon each) {
		return matches(weaponName(each).getString() + " " + each.id());
	}

	@Nullable
	private Component refusedSlot() {
		if (weapon == null && item == null) return Component.translatable("ucm.animator.new_attack.no_weapon");
		int key = slot.getValue() - LISTS + 1;
		if (item == null && weapon.keys().containsKey(key)) return Component.translatable("ucm.animator.new_attack.key_taken", key);
		return null;
	}

	@Nullable
	private String put(ResourceLocation move) {
		int picked = slot.getValue(), key = picked - LISTS + 1;
		WeaponDraft on = item == null ? drafts.weapon(weapon.file()) : weapon == null ? drafts.makeWeapon(item, move) : drafts.makeVersion(weapon, item);
		String failed = null;
		if (key > 0) failed = on.key(key, move);
		else if (weapon != null || picked > 0) failed = on.add(Weapon.State.values()[picked], move);
		if (failed != null && item != null) drafts.drop(on);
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
}
