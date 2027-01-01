package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.mixin.RecipeBookAccessor;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.PackKeys;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class MoveTooltip {
	public static final KeyMapping KEY = new KeyMapping("key.ucm.next_attack", KeyConflictContext.GUI,
		InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SPACE, "key.categories.ucm");
	private static final int WIDTH = 200;
	private static final long ON_SCREEN = 250;
	// by attacks and not by item, two swords can have different ones
	private static final Map<List<ResourceLocation>, Page> PAGES = new HashMap<>();
	private static boolean held;

	private static final class Page {
		private int index;
		private long seen;
	}

	public static void add(ItemTooltipEvent event) {
		// creative search builds tooltips off thread, without a player
		if (event.getEntity() == null) return;
		ItemStack stack = event.getItemStack(), off = event.getEntity().getOffhandItem();
		Weapon weapon = ClientMoves.moves().weapon(stack, stack == off ? event.getEntity().getMainHandItem() : off);
		boolean twoHanded = weapon != null && weapon.twoHanded();
		AttackTooltips shown = UCMClientConfig.ATTACK_TOOLTIPS.get();
		List<Attack> attacks = shown == AttackTooltips.OFF ? List.of() : ClientAttacks.attacks().listed(stack);
		if (!twoHanded && attacks.isEmpty()) return;
		List<Component> lines = event.getToolTip();
		lines.add(Component.empty());
		if (twoHanded) lines.add(Component.translatable("ucm.tooltip.two_handed").withStyle(ChatFormatting.GRAY));
		if (attacks.isEmpty()) return;
		// recipe viewers read tooltips on their own threads for the search, the font is not for those
		boolean drawn = Minecraft.getInstance().isSameThread();
		if (drawn && attacks.size() == 1) {
			lines.add(Component.translatable("ucm.tooltip.attack").withStyle(ChatFormatting.GRAY));
			describe(attacks.getFirst(), lines);
		} else if (drawn && shown == AttackTooltips.ONE && turns()) {
			Page page = PAGES.computeIfAbsent(attacks.stream().map(Attack::id).toList(), ids -> new Page());
			page.seen = Util.getMillis();
			page.index = Math.floorMod(page.index, attacks.size());
			lines.add(Component.translatable("ucm.tooltip.attacks.page", page.index + 1, attacks.size()).withStyle(ChatFormatting.GRAY));
			describe(attacks.get(page.index), lines);
			lines.add(Component.translatable("ucm.tooltip.next", KEY.getTranslatedKeyMessage()).withStyle(ChatFormatting.DARK_GRAY));
		} else {
			lines.add(Component.translatable("ucm.tooltip.attacks").withStyle(ChatFormatting.GRAY));
			for (Attack attack : attacks) {
				MutableComponent line = CommonComponents.space().append(attack.name().copy().withStyle(ChatFormatting.GREEN));
				Component how = how(attack);
				lines.add(how == null ? line : line.append(Component.literal(": ").withStyle(ChatFormatting.GRAY)).append(how));
			}
		}
	}

	private static void describe(Attack attack, List<Component> lines) {
		lines.add(CommonComponents.space().append(attack.name().copy().withStyle(ChatFormatting.GREEN)));
		Component how = how(attack);
		if (how != null) wrap(how, lines);
		if (attack.description() != null) wrap(attack.description().copy().withStyle(ChatFormatting.GRAY), lines);
		if (attack.cooldown() > 0) {
			String seconds = ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(attack.cooldown() / 20.0);
			wrap(Component.translatable("ucm.tooltip.cooldown", seconds).withStyle(ChatFormatting.GRAY), lines);
		}
	}

	private static void wrap(Component text, List<Component> lines) {
		for (FormattedText line : Minecraft.getInstance().font.getSplitter().splitLines(text, WIDTH, Style.EMPTY)) {
			MutableComponent part = CommonComponents.space();
			line.visit((style, string) -> {
				part.append(Component.literal(string).withStyle(style));
				return Optional.empty();
			}, Style.EMPTY);
			lines.add(part);
		}
	}

	@Nullable
	private static Component how(Attack attack) {
		Move.Trigger input = attack.input();
		Component previous = previous(attack);
		if (input == null) return previous == null ? null : Component.translatable("ucm.tooltip.input.script", previous).withStyle(ChatFormatting.GRAY);
		if (input.equals(Move.Trigger.HIT) || input.equals(Move.Trigger.LAND)) {
			return Component.translatable("ucm.tooltip.input." + input.name(), previous).withStyle(ChatFormatting.GRAY);
		}
		KeyMapping key = key(input);
		// a pack key this client doesn't have
		if (key == null) return null;
		Component button = key.isUnbound() ? Component.translatable("ucm.tooltip.unbound", Component.translatable(key.getName())).withStyle(ChatFormatting.RED)
			: key.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.WHITE);
		boolean plain = !input.equals(Move.Trigger.HOLD) && !input.equals(Move.Trigger.RELEASE);
		MutableComponent how = Component.translatable("ucm.tooltip.input." + (plain ? "press" : input.name()), button);
		return (previous == null ? how : Component.translatable("ucm.tooltip.after", how, previous)).withStyle(ChatFormatting.GRAY);
	}

	@Nullable
	private static Component previous(Attack attack) {
		if (attack.after().isEmpty()) return null;
		List<Component> names = attack.after().stream().map(after -> ClientAttacks.attacks().attack(after.attack()))
			.filter(Objects::nonNull).map(Attack::name).filter(Objects::nonNull).distinct().toList();
		if (names.isEmpty()) return Component.translatable("ucm.tooltip.another");
		return ComponentUtils.formatList(names, Component.literal(", "));
	}

	@Nullable
	private static KeyMapping key(Move.Trigger input) {
		if (input.key() != null) return PackKeys.mapping(input.name());
		Options options = Minecraft.getInstance().options;
		return switch (input.name()) {
			case "use" -> options.keyUse;
			case "key_1" -> LocalMoves.KEYS[0];
			case "key_2" -> LocalMoves.KEYS[1];
			case "key_3" -> LocalMoves.KEYS[2];
			case "key_4" -> LocalMoves.KEYS[3];
			default -> options.keyAttack;
		};
	}

	// space belongs to a text field while you type, and plays the preview in the editors
	private static boolean turns() {
		if (KEY.isUnbound()) return false;
		Screen screen = Minecraft.getInstance().screen;
		if (screen == null || EditorClient.drawingWindow || screen == EditorClient.listener) return false;
		// creative search focuses its box without telling the screen
		if (screen.children().stream().anyMatch(MoveTooltip::typing)) return false;
		GuiEventListener focused = screen.getFocused();
		while (focused instanceof ContainerEventHandler container && container.getFocused() != null) focused = container.getFocused();
		return !typing(focused);
	}

	private static boolean typing(@Nullable GuiEventListener widget) {
		if (widget instanceof RecipeBookComponent book) return book.isVisible() && typing(((RecipeBookAccessor) book).ucm$getSearchBox());
		return widget instanceof EditBox box && box.canConsumeInput() || widget instanceof MultiLineEditBox text && text.isFocused();
	}

	public static void key(ScreenEvent.KeyPressed.Pre event) {
		if (!KEY.matches(event.getKeyCode(), event.getScanCode()) || !turn()) return;
		held = true;
		event.setCanceled(true);
	}

	public static void mouse(ScreenEvent.MouseButtonPressed.Pre event) {
		if (KEY.matchesMouse(event.getButton()) && turn()) event.setCanceled(true);
	}

	// every item on screen turns, tooltip mods can show two to compare
	private static boolean turn() {
		KeyModifier modifier = KEY.getKeyModifier();
		if (modifier != KeyModifier.NONE && !modifier.isActive(KeyConflictContext.GUI) || !turns()) return false;
		long now = Util.getMillis();
		List<Page> visible = PAGES.values().stream().filter(page -> now - page.seen < ON_SCREEN).toList();
		boolean back = modifier != KeyModifier.SHIFT && Screen.hasShiftDown();
		if (!held) visible.forEach(page -> page.index += back ? -1 : 1);
		return !visible.isEmpty();
	}

	public static void released(ScreenEvent.KeyReleased.Pre event) {
		if (KEY.matches(event.getKeyCode(), event.getScanCode())) held = false;
	}

	public static void closed() {
		PAGES.clear();
		held = false;
	}

	private MoveTooltip() {
	}
}
