package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.editor.TagFiles;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.editor.anim.StartAnimator;
import com.alexander.ucm.neoforge.client.editor.anim.UsedFor;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

class NewKinds extends Dialog {
	static final List<String> FOLDERS = List.of("events", "functions", "queries", "data", "tables", "types", "goals", "ai", "attacks", "weapons", "animations",
		"particles", "effects", "states", "keys", "tags", "damage_type", "textures", "sounds", "lang");

	private final EditorScreen screen;
	private final Consumer<String> plain;
	private final UIElement kinds = new UIElement();

	NewKinds(EditorScreen screen, Consumer<String> plain) {
		this.screen = screen;
		this.plain = plain;
		setTitle("ucm.editor.new");
		setId("new_kinds");
		overlay.layout(l -> l.width(392).maxWidthPercent(92).maxHeightPercent(92));
		ScrollerView rows = new ScrollerView();
		rows.scrollerStyle(s -> s.adaptiveHeight(true)).layout(l -> l.widthPercent(100).flexShrink(1).minHeight(30));
		rows.viewPort.layout(l -> l.paddingAll(0)).style(s -> s.background(IGuiTexture.EMPTY));
		kinds.layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).gapAll(4));
		FOLDERS.forEach(this::kind);
		contentContainer.layout(l -> l.flexShrink(1).minHeight(0));
		addContent(rows.addScrollViewChild(kinds));
		addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> close()));
	}

	private void kind(String folder) {
		// same hues on every theme, dark enough for white text
		int color = EditorTheme.Kinds.ON_DARK.of(folder);
		IGuiTexture fill = BlockView.sprite(0, 2, FastColor.ARGB32.lerp(0.42F, 0, color));
		IGuiTexture hover = new GuiTextureGroup(BlockView.sprite(0, 2, FastColor.ARGB32.lerp(0.52F, 0, color)),
			new ColorBorderTexture(-1, 0xFFFFFFFF));
		Button pick = new Button().setText("ucm.editor.new.folder." + folder);
		pick.setId("kind_" + folder);
		pick.style(s -> s.tooltips(Component.translatable("ucm.editor.new.folder." + folder + ".desc")));
		pick.buttonStyle(s -> s.baseTexture(fill).hoverTexture(hover).pressedTexture(hover));
		pick.textStyle(s -> s.textColor(0xFFFFFF).textShadow(true));
		// hover only shows when the button itself is what's under the mouse
		pick.text.setAllowHitTest(false);
		pick.layout(l -> l.width(120).height(18).paddingAll(0));
		kinds.addChild(pick.setOnClick(e -> {
			close();
			pick(folder);
		}));
	}

	void pick(String folder) {
		switch (folder) {
			case "events" -> askEvent();
			case "goals" -> askBehavior();
			case "attacks" -> askAttack();
			case "animations" -> askAnimation();
			case "tags" -> askTag();
			case "textures", "sounds" -> screen.assets.choose(folder);
			case "lang" -> screen.assets.language();
			default -> screen.show(new NewFile(folder, plain));
		}
	}

	private static String inPack(String path) {
		return PackPicker.namespace() + ":" + path;
	}

	private void askBehavior() {
		IdSearch mob = mobs();
		NewThing ask = new NewThing("ucm.editor.start.behavior", "ucm.editor.start.behavior.hint",
			name -> mob.isKnown() ? taken("goals/" + name) : noMob(), name -> {
			screen.leave(() -> {
				screen.open(inPack("goals/" + name), Starters.goal(mob.getValue()));
				EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(mob.getValue()));
				screen.say(Component.translatable("ucm.editor.start.behavior.next", type.getDescription()));
			});
		}, EditorScreen.field("ucm.editor.start.mob", mob));
		mob.setId("new_mob");
		ask.setId("new_behavior");
		show(ask, mob, "goals");
		mob.setOnValueChanged(picked -> mob.setId(picked.equals("minecraft:zombie") ? "new_mob" : ""));
	}

	private void askEvent() {
		IdSearch who = new IdSearch(IdSearch.known(IdKind.ENTITIES), Component.translatable("ucm.editor.header.entities.hint"));
		who.setSelected("minecraft:zombie", false);
		UIElement whoRow = EditorScreen.field("ucm.editor.start.who", who);
		Selector<String> trigger = Header.triggers("entity_hurt");
		trigger.setOnValueChanged(picked -> whoRow.setDisplay(!onWorld(picked)));
		NewThing ask = new NewThing("ucm.editor.start.event", "ucm.editor.new.name_hint",
			name -> who.getValue().isEmpty() || who.isKnown() ? taken("events/" + name) : noMob(), name -> {
			screen.leave(() -> {
				screen.open(inPack("events/" + name), Starters.event(trigger.getValue(), onWorld(trigger.getValue()) ? "" : who.getValue(), name));
				screen.say(Component.translatable("ucm.editor.start.event.next"));
			});
		}, EditorScreen.field("ucm.editor.start.when", trigger), whoRow);
		ask.setId("new_event");
		show(ask, who, "events");
	}

	private static boolean onWorld(String trigger) {
		Trigger picked = Triggers.REGISTRY.get(Parser.id(trigger));
		return picked.self() == ValueType.WORLD;
	}

	private void askAnimation() {
		IdSearch mob = mobs();
		Switch play = new Switch();
		Label about = new Label();
		about.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		about.setText("ucm.editor.start.animation.play").layout(l -> l.flex(1));
		UIElement playRow = new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4))
			.addChildren(play, about);
		playRow.setDisplay(false);
		Selector<UsedFor> used = UsedFor.selector();
		UIElement advanced = new UIElement().layout(l -> l.widthPercent(100).gapAll(4)).addChildren(NewFile.advanced(playRow), playRow);
		NewThing ask = new NewThing("ucm.editor.start.animation", "ucm.editor.start.animation.hint", name -> {
			if (!mob.isKnown()) return noMob();
			ResourceLocation id = ResourceLocation.parse(inPack(name));
			if (ClientAnimations.ids().contains(id)) return Component.translatable("ucm.animator.new.taken", name);
			Component why = used.getValue().refused(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(mob.getValue())),
				ClientAnimations.ids().stream().map(ClientAnimations::animation));
			if (why != null) return why;
			return used.getValue() == UsedFor.PLAY && play.isOn() ? taken("goals/" + name) : null;
		}, name -> {
			ResourceLocation id = ResourceLocation.parse(inPack(name));
			EditorFiles.Edit goal = used.getValue() == UsedFor.PLAY && play.isOn() ? new EditorFiles.Edit(inPack("goals/" + name), "", Starters.playing(mob.getValue(), id), "null") : null;
			EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(mob.getValue()));
			screen.leave(() -> StartAnimator.animation(type, name, used.getValue(), goal));
		}, EditorScreen.field("ucm.editor.start.mob", mob), EditorScreen.field("ucm.animator.used_for", used), advanced);
		ask.addButton(new Button().setText("ucm.import.button").setOnClick(e -> {
			ask.close();
			screen.importBlockbench();
		}));
		play.setOnSwitchChanged(on -> ask.check());
		used.setOnValueChanged(use -> {
			advanced.setDisplay(use == UsedFor.PLAY);
			ask.check();
		});
		ask.setId("new_animation");
		show(ask, mob, "");
	}

	private void askAttack() {
		Map<String, Component> items = new LinkedHashMap<>(IdSearch.known(IdKind.ITEM));
		items.keySet().removeIf(id -> id.startsWith("#"));
		IdSearch item = new IdSearch(items, Component.translatable("ucm.editor.start.attack.pick"));
		ItemStack held = Minecraft.getInstance().player.getMainHandItem();
		item.setSelected(BuiltInRegistries.ITEM.getKey(held.isEmpty() ? Items.IRON_SWORD : held.getItem()).toString(), false);
		NewThing ask = new NewThing("ucm.editor.start.attack", "ucm.editor.start.attack.hint", name -> {
			if (!item.isKnown()) return Component.translatable("ucm.editor.start.attack.no_item");
			if (ClientAnimations.ids().contains(ResourceLocation.parse(inPack(name)))) return Component.translatable("ucm.animator.new.taken", name);
			Component mobs = StartAnimator.mobName(name);
			return mobs != null ? mobs : taken("attacks/" + name);
		}, name -> {
			String starter = Starters.attack(item.getValue(), ResourceLocation.parse(inPack(name)));
			EditorFiles.Edit attack = new EditorFiles.Edit(inPack("attacks/" + name), "", starter, "null");
			screen.leave(() -> StartAnimator.attack(name, attack));
		}, EditorScreen.field("ucm.editor.start.attack.item", item));
		ask.setId("new_attack");
		show(ask, item, "attacks");
	}

	private void askTag() {
		Selector<String> tagType = new Dropdown<String>().setCandidates(List.of(TagFiles.ENTITIES, TagFiles.ITEMS, TagFiles.DAMAGE_TYPES))
			.setSelected(TagFiles.ENTITIES, false);
		tagType.setCandidateUIProvider(folder -> new Label().setText(FileLabels.tagKind(folder)));
		List<Completion> damageTags = ClientIds.damageTags().stream()
			.map(tag -> tag.substring(1))
			.map(tag -> new Completion(tag, tag, Component.empty(), "", false, null, null))
			.toList();
		SuggestField typed = new SuggestField(word -> tagType.getValue().equals(TagFiles.DAMAGE_TYPES)
			? SuggestField.matching(damageTags, word) : List.of());
		// new names have to stay as typed
		typed.preselects = (first, word) -> false;
		NewThing ask = new NewThing(typed, "ucm.editor.new.folder.tags", "ucm.editor.start.tag.hint", name -> {
			boolean taken = EditorClient.files.stream()
				.anyMatch(file -> file.id().equals(tag(tagType.getValue(), name)) && file.packs().containsKey(EditorClient.pack));
			return taken ? Component.translatable("ucm.animator.new.taken", name) : null;
		}, name -> screen.leave(() -> screen.open(tag(tagType.getValue(), name), Starters.of("tags"))),
			Assets.wrapped(Component.translatable("ucm.editor.start.tag")), EditorScreen.field("ucm.editor.start.tag.of", tagType)) {
			@Override
			String name(String typed) {
				int colon = typed.indexOf(':');
				String name = EditorFiles.name(typed.substring(colon + 1));
				if (colon < 0 || name.isEmpty()) return name;
				String namespace = typed.substring(0, colon).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]+", "");
				return namespace.matches("\\.*") ? "" : namespace + ":" + name;
			}
		};
		// added last so it runs first, enter only picks or closes while the list is open
		typed.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode != GLFW.GLFW_KEY_ENTER || !typed.open()) return;
			if (!typed.popup.key(e.keyCode)) typed.hide();
			e.stopImmediatePropagation();
		});
		tagType.setOnValueChanged(picked -> {
			typed.hide();
			String hint = picked.equals(TagFiles.DAMAGE_TYPES) ? "ucm.editor.start.tag.hint.damage_types" : "ucm.editor.start.tag.hint";
			typed.textFieldStyle(s -> s.placeholder(Component.translatable(hint)));
			ask.check();
		});
		ask.setId("new_tag");
		screen.show(ask);
	}

	private static String tag(String folder, String name) {
		return name.contains(":") ? name.replaceFirst(":", ":" + folder) : inPack(folder + name);
	}

	private void show(NewThing ask, IdSearch search, String folder) {
		search.setOnValueChanged(picked -> ask.check());
		ask.addExternalElement(search.dialog);
		if (!folder.isEmpty()) ask.addButton(new Button().setText("ucm.editor.new.empty").setOnClick(e -> {
			ask.close();
			screen.show(new NewFile(folder, plain));
		}));
		screen.show(ask);
	}

	private static Component noMob() {
		return Component.translatable("ucm.editor.start.no_mob");
	}

	@Nullable
	private static Component taken(String path) {
		boolean taken = EditorClient.files.stream().anyMatch(file -> file.id().equals(inPack(path)));
		return taken ? Component.translatable("ucm.animator.new.taken", path.substring(path.indexOf('/') + 1)) : null;
	}

	private static IdSearch mobs() {
		Map<String, Component> mobs = new LinkedHashMap<>(IdSearch.known(IdKind.ENTITY));
		mobs.keySet().removeIf(id -> !isMob(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id))));
		IdSearch search = new IdSearch(mobs, Component.translatable("ucm.editor.start.mob.pick")) {
			@Override
			String left() {
				String typed = textField.getValue().trim();
				String only = mobs.containsKey(typed) ? typed : onlyMatch();
				return only == null ? "" : only;
			}
		};
		search.setSelected("minecraft:zombie", false);
		return search;
	}

	@SuppressWarnings("unchecked")
	private static boolean isMob(EntityType<?> type) {
		return DefaultAttributes.hasSupplier(type)
			&& DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type).hasAttribute(Attributes.FOLLOW_RANGE);
	}
}
