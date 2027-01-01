package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.move.GunLooks;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

class WeaponForm {
	private static final Set<String> KEYS = Set.of("items", "offhand", "two_handed", "reach", "priority", "parent", "drag", "gun");

	private final BlockView view;
	// item rows are the same as on attacks
	private final AttackForm attack;
	private final Map<String, JsonElement> values;

	WeaponForm(BlockView view) {
		this.view = view;
		attack = new AttackForm(view);
		values = view.file.header();
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(4).paddingVertical(2));
		String empty = values.containsKey("parent") && values.containsKey("offhand") ? "ucm.editor.weapons.items.parent" : "ucm.editor.weapons.items.none";
		form.addChild(Header.row("weapons", "items", attack.items("items", empty)));
		form.addChild(Header.row("weapons", "offhand", offhand()));
		form.addChild(Header.row("weapons", "two_handed", twoHanded()));
		form.addChild(Header.row("weapons", "reach",
			decimal("reach", values.get("reach"), Component.translatable("ucm.editor.weapons.reach.empty"), 0, 64, this::set)));
		form.addChild(Header.row("weapons", "priority", priority()));
		form.addChild(Header.row("weapons", "parent", parent()));
		drag(form);
		gun(form);
		values.forEach((key, value) -> {
			if (!KEYS.contains(key)) form.addChild(attack.unknown(key, value));
		});
		return form;
	}

	// the loaded parent, for what this one takes from it
	@Nullable
	private Weapon parentWeapon() {
		if (!(values.get("parent") instanceof JsonPrimitive p)) return null;
		ResourceLocation id = Parser.id(p.getAsString());
		return ClientMoves.moves().weapons().stream().filter(weapon -> weapon.id().equals(id)).findFirst().orElse(null);
	}

	private UIElement priority() {
		Weapon parent = parentWeapon();
		int unset = parent == null ? 0 : Math.min(parent.priority(), Integer.MAX_VALUE - 1) + 1;
		return attack.number("priority", values.get("priority"), Integer.toString(unset), Integer.MIN_VALUE, Integer.MAX_VALUE, number -> set("priority", number));
	}

	private UIElement offhand() {
		boolean on = values.containsKey("offhand");
		Switch toggle = new Switch().setOn(on, false);
		toggle.setOnSwitchChanged(picked -> {
			JsonArray shield = new JsonArray();
			shield.add("minecraft:shield");
			// an empty list fails to load
			write("offhand", picked ? shield : null);
		});
		toggle.setActive(view.editable() && (on || !isTwoHanded()));
		toggle.setId("offhand_on");
		UIElement column = new UIElement().layout(l -> l.gapAll(2)).addChild(line(toggle));
		return on ? column.addChild(attack.items("offhand", "ucm.editor.weapons.offhand.none")) : column;
	}

	private UIElement twoHanded() {
		JsonElement value = values.get("two_handed");
		if (value != null && !(value instanceof JsonPrimitive p && p.isBoolean())) return view.raw("two_handed", value);
		Switch toggle = new Switch().setOn(isTwoHanded(), false);
		// a child has to say false to get out of its parent's
		JsonPrimitive off = values.containsKey("parent") ? new JsonPrimitive(false) : null;
		toggle.setOnSwitchChanged(on -> write("two_handed", on ? new JsonPrimitive(true) : off));
		toggle.setActive(view.editable() && (isTwoHanded() || !values.containsKey("offhand")));
		view.fields.put("two_handed", toggle);
		return line(toggle);
	}

	private boolean isTwoHanded() {
		if (values.get("two_handed") instanceof JsonPrimitive p) return p.isBoolean() && p.getAsBoolean();
		Weapon parent = parentWeapon();
		return parent != null && parent.twoHanded();
	}

	private UIElement parent() {
		JsonElement value = values.get("parent");
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw("parent", value);
		Map<String, Component> weapons = new LinkedHashMap<>();
		for (EditorFiles.File file : EditorClient.files) {
			ResourceLocation id = ResourceLocation.parse(file.id());
			if (!id.getPath().startsWith(Moves.WEAPONS) || id.equals(view.schema.file())) continue;
			String name = id.getPath().substring(Moves.WEAPONS.length());
			weapons.put(id.getNamespace() + ":" + name, Component.literal(name));
		}
		IdSearch search = new IdSearch(weapons, Component.translatable("ucm.editor.weapons.parent.none"));
		return picker(search, "parent", value, picked -> write("parent", picked));
	}

	private void drag(UIElement form) {
		JsonElement value = values.get("drag");
		if (value != null && !(value instanceof JsonObject)) {
			form.addChild(Header.row("weapons", "drag", view.raw("drag", value)));
			return;
		}
		Switch toggle = new Switch().setOn(value != null, false);
		toggle.setOnSwitchChanged(on -> write("drag", on ? new JsonObject() : null));
		toggle.setActive(view.editable());
		view.fields.put("drag", toggle);
		form.addChild(Header.row("weapons", "drag", line(toggle)));
		if (!(value instanceof JsonObject drag)) return;

		form.addChild(Header.row("weapons", "drag.when", when(drag.get("when"))));
		form.addChild(Header.row("weapons", "drag.effect", effect("effect", drag.get("effect"))));
		form.addChild(Header.row("weapons", "drag.touch", effect("touch", drag.get("touch"))));
		form.addChild(Header.row("weapons", "drag.every",
			decimal("drag.every", drag.get("every"), Component.literal("0.1"), 0.05F, 10, (path, number) -> setDrag("every", number))));
		form.addChild(Header.row("weapons", "drag.side",
			decimal("drag.side", drag.get("side"), Component.literal("0.4"), 0, 2, (path, number) -> setDrag("side", number))));
	}

	private UIElement when(@Nullable JsonElement value) {
		List<String> options = List.of("always", "moving", "sprinting");
		String current = value == null ? "moving" : value instanceof JsonPrimitive p ? p.getAsString() : "";
		if (!options.contains(current)) return view.raw("drag.when", value);
		Selector<String> selector = Header.picker(view, options, current, "ucm.editor.weapons.drag.when.",
			picked -> setDrag("when", picked.equals("moving") ? null : new JsonPrimitive(picked)));
		view.fields.put("drag.when", selector);
		return selector;
	}

	private UIElement effect(String key, @Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw("drag." + key, value);
		IdSearch search = IdSearch.of(IdKind.CUSTOM_EFFECT, IdSearch.known(IdKind.CUSTOM_EFFECT), Component.translatable("ucm.editor.weapons.drag.fx.none"));
		return picker(search, "drag." + key, value, picked -> {
			setDrag(key, picked);
			view.edited(false);
		});
	}

	private void gun(UIElement form) {
		JsonElement value = values.get("gun");
		if (value == null && !ModList.get().isLoaded("irons_artifice")) return;
		if (value != null && !(value instanceof JsonObject)) {
			form.addChild(Header.row("weapons", "gun", view.raw("gun", value)));
			return;
		}
		Switch toggle = new Switch().setOn(value != null, false);
		toggle.setOnSwitchChanged(on -> write("gun", on ? new JsonObject() : null));
		toggle.setActive(view.editable());
		view.fields.put("gun", toggle);
		form.addChild(Header.row("weapons", "gun", line(toggle)));
		if (!(value instanceof JsonObject gun)) return;

		for (GunLooks.Moment moment : GunLooks.Moment.values()) {
			String path = "gun." + moment.key();
			JsonElement look = gun.get(moment.key());
			if (look instanceof JsonArray) {
				form.addChild(Header.row("weapons", path, view.raw(path, look)));
				continue;
			}
			JsonObject parts = look instanceof JsonObject object ? object : new JsonObject();
			UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2));
			row.addChild(animation(moment, "animation", look instanceof JsonPrimitive ? look : parts.get("animation"), "ucm.editor.weapons.gun.default").layout(l -> l.flex(1)));
			if (!moment.reload()) {
				UIElement speed = decimal(path + ".speed", parts.get("speed"), Component.translatable("ucm.editor.weapons.gun.speed"), 0.01F, 100,
					(at, number) -> setLook(moment, "speed", number)).layout(l -> l.width(40));
				// a speed alone doesn't load
				speed.setActive(view.editable() && look != null);
				row.addChild(speed);
			}
			form.addChild(Header.row("weapons", path, row));
			if (moment.body) form.addChild(Header.row("weapons", path + ".body", animation(moment, "body", parts.get("body"), "ucm.editor.weapons.gun.body.none")));
		}
	}

	private UIElement animation(GunLooks.Moment moment, String key, @Nullable JsonElement value, String empty) {
		String path = "gun." + moment.key() + (key.equals("body") ? ".body" : "");
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw(path, value);
		IdSearch search = IdSearch.of(IdKind.ANIMATION, IdSearch.known(IdKind.ANIMATION), Component.translatable(empty));
		return picker(search, path, value, picked -> {
			boolean had = has(moment);
			setLook(moment, key, picked);
			view.edited(had != has(moment));
		});
	}

	private boolean has(GunLooks.Moment moment) {
		return view.file.header().get("gun").getAsJsonObject().has(moment.key());
	}

	private void setLook(GunLooks.Moment moment, String key, @Nullable JsonPrimitive value) {
		JsonObject gun = view.file.header().get("gun").getAsJsonObject().deepCopy();
		JsonObject look = new JsonObject();
		if (gun.get(moment.key()) instanceof JsonObject object) look = object;
		else if (gun.has(moment.key())) look.add("animation", gun.get(moment.key()));
		if (value == null) look.remove(key);
		else look.add(key, value);
		if (!look.has("animation") && !look.has("body")) gun.remove(moment.key());
		else gun.add(moment.key(), look.size() == 1 && look.has("animation") ? look.get("animation") : look);
		view.file.setHeader("gun", gun);
	}

	// an empty pick removes the key
	private IdSearch picker(IdSearch search, String path, @Nullable JsonElement value, Consumer<JsonPrimitive> write) {
		if (value != null) search.setSelected(value.getAsString(), false);
		search.setOnValueChanged(picked -> {
			view.flush();
			if (!picked.isEmpty() && Parser.id(picked) == null) {
				BlockView.later(view::rebuild);
				return;
			}
			write.accept(picked.isEmpty() ? null : new JsonPrimitive(picked));
		});
		search.setActive(view.editable());
		view.fields.put(path, search);
		return search;
	}

	private interface Decimal {
		void write(String path, @Nullable JsonPrimitive number);
	}

	private UIElement decimal(String path, @Nullable JsonElement value, Component empty, float min, float max, Decimal write) {
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw(path, value);
		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(empty));
		Predicate<String> fits = typed -> {
			if (typed.isBlank()) return true;
			JsonPrimitive number = BlockView.number(typed.trim());
			return number.isNumber() && number.getAsFloat() >= min && number.getAsFloat() <= max;
		};
		Consumer<String> commit = typed -> {
			if (fits.test(typed)) write.write(path, typed.isBlank() ? null : BlockView.number(typed.trim()));
		};
		view.commitOn(field, value == null ? "" : value.getAsString(), fits, commit);
		if (value != null && value.getAsJsonPrimitive().isString()) view.commitUntouched(field, commit);
		view.fields.put(path, field);
		return field;
	}

	private static UIElement line(Switch toggle) {
		return new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).height(14)).addChild(toggle);
	}

	private void set(String key, @Nullable JsonElement value) {
		if (value == null) view.file.clear(key);
		else view.file.setHeader(key, value);
	}

	// these change which rows show
	private void write(String key, @Nullable JsonElement value) {
		view.flush();
		set(key, value);
		view.edited(true);
	}

	// header() returns the file's own json, edit a copy
	private void setDrag(String key, @Nullable JsonPrimitive value) {
		JsonObject drag = view.file.header().get("drag").getAsJsonObject().deepCopy();
		if (value == null) drag.remove(key);
		else drag.add(key, value);
		view.file.setHeader("drag", drag);
	}
}
