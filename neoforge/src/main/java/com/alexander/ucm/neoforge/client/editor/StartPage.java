package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.editor.anim.StartAnimator;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

class StartPage extends ScrollerView {
	private static final int RECENT = 8;
	private static final Set<String> ANIMATED = Set.of("animations");

	private final EditorScreen screen;
	private final Label pack = new Label(), count = new Label(), tutorial = new Label();
	private final Button export = new Button(), delete = new Button();
	private final UIElement recent = new UIElement();

	StartPage(EditorScreen screen) {
		this.screen = screen;
		layout(l -> l.flex(1).heightPercent(100));
		pack.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		count.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		UIElement name = new UIElement().layout(l -> l.flex(1).minWidth(100).gapAll(2)).addChildren(pack, count);
		export.setText("ucm.editor.start.export").setOnClick(e -> screen.zips.export(EditorClient.pack)).layout(l -> l.marginRight(8));
		delete.setText("ucm.editor.start.delete").setOnClick(e -> screen.deletePack(EditorClient.pack));
		UIElement buttons = new UIElement().layout(l -> l.maxWidthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).gapAll(4)).addChildren(
			new Button().setText("ucm.editor.pack.new").setOnClick(e -> screen.newPack(() -> {})),
			new Button().setText("ucm.editor.zip.confirm").setOnClick(e -> BlockView.later(screen.zips::choose)),
			export,
			delete);
		tutorial.setText(Guide.about());
		tutorial.addEventListener(UIEvents.TICK, e -> tutorial.setText(Guide.about()));
		recent.layout(l -> l.widthPercent(100).gapAll(2));
		addScrollViewChild(new UIElement().layout(l -> l.widthPercent(100).paddingAll(3).gapAll(4)).addChildren(
			row().addChildren(name, buttons),
			new Label().setText("ucm.editor.start.question").layout(l -> l.marginTop(8)),
			row().addChildren(maker(Items.RABBIT_FOOT, "behavior", this::askBehavior), maker(Items.BELL, "event", this::askEvent)),
			row().addChildren(maker(Items.ARMOR_STAND, "animation", this::askAnimation), maker(Items.IRON_SWORD, "attack", this::askAttack)),
			row().addChild(card(Items.BOOK, "tutorial", tutorial, () -> GuideDialogs.chapters(screen))),
			recent.layout(l -> l.marginTop(8))));
	}

	@Override
	public String name() {
		return "scroller-view";
	}

	private static UIElement row() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.STRETCH).gapAll(4));
	}

	private Button maker(Item icon, String what, Runnable ask) {
		Label about = new Label();
		about.setText("ucm.editor.start." + what + ".about");
		return card(icon, what, about, () -> screen.inPack(ask));
	}

	private static Button card(Item icon, String what, Label about, Runnable click) {
		Button card = new Button().noText();
		card.layout(l -> l.heightAuto().minHeight(32).flexGrow(1).flexShrink(1).flexBasis(180).paddingAll(5).gapAll(6).alignItems(AlignItems.CENTER).justifyContent(AlignContent.FLEX_START));
		Label name = new Label();
		name.setText(Component.translatable("ucm.editor.start." + what).withStyle(ChatFormatting.BOLD));
		about.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		card.addChildren(new UIElement().layout(l -> l.width(16).height(16).flexShrink(0)).style(s -> s.backgroundTexture(new ItemStackTexture(icon))),
			new UIElement().layout(l -> l.flex(1).gapAll(2)).addChildren(name, about));
		card.setId("start_" + what);
		return card.setOnClick(e -> click.run());
	}

	void refresh() {
		boolean none = !EditorClient.isListed(EditorClient.packs);
		List<EditorFiles.File> files = EditorClient.files.stream().filter(file -> file.pack().equals(EditorClient.pack))
			.sorted(Comparator.comparingLong(EditorFiles.File::changed).reversed()).toList();
		pack.setText(none ? Component.translatable("ucm.editor.start.no_pack") : PackPicker.name(EditorClient.pack, false));
		count.setText(none ? Component.translatable("ucm.editor.start.no_pack.about") : Component.translatable(files.size() == 1 ? "ucm.editor.start.file" : "ucm.editor.start.files", files.size()));
		export.setActive(!none);
		delete.setActive(!none);
		recent.clearAllChildren();
		if (files.isEmpty()) return;
		recent.addChild(new Label().setText("ucm.editor.start.recent"));
		files.stream().limit(RECENT).forEach(file -> recent.addChild(recent(file)));
	}

	private Button recent(EditorFiles.File file) {
		ResourceLocation id = ResourceLocation.parse(file.id());
		int slash = id.getPath().indexOf('/');
		String folder = id.getPath().substring(0, Math.max(slash, 0)), path = id.getPath().substring(slash + 1);
		Label name = new Label(), kind = new Label();
		name.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.flex(1));
		name.setText(file.errors() > 0 ? Component.translatable("ucm.editor.file.errors", path, file.errors()) : Component.literal(path));
		kind.textStyle(s -> s.adaptiveWidth(true));
		kind.setText(Component.translatableWithFallback("ucm.editor.start.kind." + folder, folder));
		Button row = new Button().noText();
		row.setId("recent_" + folder);
		row.layout(l -> l.widthPercent(100).paddingHorizontal(5).gapAll(4).alignItems(AlignItems.CENTER));
		row.addChildren(name, kind).style(s -> s.tooltips(Component.literal(file.id())));
		return row.setOnClick(e -> {
			if (ANIMATED.contains(folder)) screen.leave(() -> StartAnimator.file(id));
			else screen.load(file.id());
		});
	}

	private static String inPack(String path) {
		return PackPicker.namespace() + ":" + path;
	}

	private void askBehavior() {
		IdSearch mob = mobs();
		NewThing ask = new NewThing("ucm.editor.start.behavior", "ucm.editor.start.behavior.hint", name -> mob.isKnown() ? taken("goals/" + name) : noMob(), name -> {
			screen.open(inPack("goals/" + name), Starters.goal(mob.getValue()));
			screen.say(Component.translatable("ucm.editor.start.behavior.next", BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(mob.getValue())).getDescription()));
		}, EditorScreen.field("ucm.editor.start.mob", mob));
		ask.setId("new_behavior");
		show(ask, mob);
	}

	private void askEvent() {
		IdSearch who = new IdSearch(IdSearch.known(IdKind.ENTITIES), Component.translatable("ucm.editor.header.entities.hint"));
		who.setSelected("minecraft:zombie", false);
		UIElement whoRow = EditorScreen.field("ucm.editor.start.who", who);
		Selector<String> trigger = Header.triggers("entity_hurt");
		trigger.setOnValueChanged(picked -> whoRow.setDisplay(!onWorld(picked)));
		NewThing ask = new NewThing("ucm.editor.start.event", "ucm.editor.new.name_hint", name -> who.getValue().isEmpty() || who.isKnown() ? taken("events/" + name) : noMob(), name -> {
			screen.open(inPack("events/" + name), Starters.event(trigger.getValue(), onWorld(trigger.getValue()) ? "" : who.getValue(), name));
			screen.say(Component.translatable("ucm.editor.start.event.next"));
		}, EditorScreen.field("ucm.editor.start.when", trigger), whoRow);
		ask.setId("new_event");
		show(ask, who);
	}

	private static boolean onWorld(String trigger) {
		Trigger picked = Triggers.REGISTRY.get(Parser.id(trigger));
		return picked.self() == ValueType.LEVEL;
	}

	private void askAnimation() {
		IdSearch mob = mobs();
		Switch play = new Switch().setOn(true, false);
		Label about = new Label();
		about.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		about.setText("ucm.editor.start.animation.play").layout(l -> l.flex(1));
		UIElement playRow = new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4)).addChildren(play, about);
		NewThing ask = new NewThing("ucm.editor.start.animation", "ucm.editor.start.animation.hint", name -> {
			if (!mob.isKnown()) return noMob();
			ResourceLocation id = ResourceLocation.parse(inPack(name));
			if (ClientAnimations.ids().contains(id)) return Component.translatable("ucm.animator.new.taken", name);
			return play.isOn() ? taken("goals/" + name) : null;
		}, name -> {
			ResourceLocation id = ResourceLocation.parse(inPack(name));
			EditorFiles.Edit goal = play.isOn() ? new EditorFiles.Edit(inPack("goals/" + name), "", Starters.playing(mob.getValue(), id), "null") : null;
			EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(mob.getValue()));
			screen.leave(() -> StartAnimator.animation(type, name, goal));
		}, EditorScreen.field("ucm.editor.start.mob", mob), playRow);
		play.setOnSwitchChanged(on -> ask.check());
		playRow.addEventListener(UIEvents.TICK, e -> playRow.setId(play.isOn() && ask.isReady() ? "new_play" : ""));
		ask.setId("new_animation");
		show(ask, mob);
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
			EditorFiles.Edit attack = new EditorFiles.Edit(inPack("attacks/" + name), "", Starters.attack(item.getValue(), ResourceLocation.parse(inPack(name))), "null");
			screen.leave(() -> StartAnimator.attack(name, attack));
		}, EditorScreen.field("ucm.editor.start.attack.item", item));
		ask.setId("new_attack");
		show(ask, item);
	}

	private void show(NewThing ask, IdSearch search) {
		search.setOnValueChanged(picked -> ask.check());
		ask.addExternalElement(search.dialog);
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
		return DefaultAttributes.hasSupplier(type) && DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type).hasAttribute(Attributes.FOLLOW_RANGE);
	}
}
