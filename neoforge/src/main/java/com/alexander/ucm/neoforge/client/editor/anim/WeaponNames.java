package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.move.Weapon;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// tags are only resolved once per opening of the picker
final class WeaponNames {
	private final Map<Weapon.Items, List<ItemStack>> items = new HashMap<>();
	private final Map<Weapon.Items, String> searched = new HashMap<>();

	List<ItemStack> items(Weapon.Items asked) {
		return items.computeIfAbsent(asked, a -> HeldItem.stacks(a).toList());
	}

	Component name(Weapon.Items asked) {
		if (asked.ids().isEmpty() && asked.special().isEmpty() && asked.tags().size() == 1) {
			String key = Tags.getTagTranslationKey(asked.tags().getFirst());
			return I18n.exists(key) ? Component.translatable(key) : cleaned(asked.tags().getFirst().location());
		}
		List<ItemStack> stacks = items(asked);
		if (stacks.isEmpty()) return cleaned(unresolved(asked));
		Component first = stacks.getFirst().getHoverName();
		return stacks.size() == 1 ? first : Component.translatable("ucm.animator.browser.more", first, stacks.size() - 1);
	}

	// a components entry only lists its tags inside the special part
	static ResourceLocation unresolved(Weapon.Items asked) {
		if (!asked.missing().isEmpty()) return asked.missing().getFirst();
		if (!asked.tags().isEmpty()) return asked.tags().getFirst().location();
		return unresolved(asked.special().getFirst().of());
	}

	String searched(Weapon.Items asked) {
		return searched.computeIfAbsent(asked, a -> name(a).getString() + " " +
			items(a).stream().map(stack -> stack.getHoverName().getString()).distinct().collect(Collectors.joining(" ")));
	}

	static String key(Weapon.Items asked) {
		String listed = Stream.concat(asked.tags().stream().map(tag -> "#" + tag.location()),
			asked.ids().stream().map(item -> BuiltInRegistries.ITEM.getKey(item).toString()).sorted()).collect(Collectors.joining(","));
		return asked.special().isEmpty() ? listed : listed + "+" + asked.special().hashCode();
	}

	private static Component cleaned(ResourceLocation id) {
		String path = id.getPath().substring(id.getPath().lastIndexOf('/') + 1).replace('_', ' ');
		return Component.literal(Character.toUpperCase(path.charAt(0)) + path.substring(1));
	}

	void clear() {
		items.clear();
		searched.clear();
	}
}
