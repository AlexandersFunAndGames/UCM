package com.alexander.ucm.move;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public record Weapon(ResourceLocation id, Items items, @Nullable Items offhand, boolean twoHanded, int priority, List<Move> attacks, List<Move> sprint, List<Move> jump, List<Move> air, List<Move> sneak,
	Map<Integer, Move> keys, int comboReset, float reach, List<Move.Branch> branches) {

	public record Items(Set<Item> ids, List<TagKey<Item>> tags, List<Special> special, List<ResourceLocation> missing) {
		public boolean matches(ItemStack stack) {
			return plain(stack) || exact(stack) > 0;
		}

		public int exact(ItemStack stack) {
			int most = 0;
			for (Special each : special) {
				if (each.of.plain(stack) && each.has(stack)) most = Math.max(most, each.weight());
			}
			return most;
		}

		boolean lists(ItemStack stack) {
			for (Special each : special) {
				if (each.of.plain(stack)) return true;
			}
			return plain(stack);
		}

		boolean plain(ItemStack stack) {
			if (ids.contains(stack.getItem())) return true;
			for (TagKey<Item> tag : tags) {
				if (stack.is(tag)) return true;
			}
			return false;
		}
	}

	public record Special(Items of, DataComponentPatch components) {
		private boolean has(ItemStack stack) {
			for (Map.Entry<DataComponentType<?>, Optional<?>> entry : components.entrySet()) {
				Object want = entry.getValue().orElse(null), have = stack.get(entry.getKey());
				if (entry.getKey() == DataComponents.CUSTOM_DATA && want instanceof CustomData data) {
					if (have == null || !within(data.getUnsafe(), ((CustomData) have).getUnsafe())) return false;
				} else if (want instanceof ItemEnchantments enchantments) {
					if (have == null || !within(enchantments, (ItemEnchantments) have)) return false;
				} else if (!Objects.equals(want, have)) {
					return false;
				}
			}
			return true;
		}

		private int weight() {
			int levels = 0;
			for (Map.Entry<DataComponentType<?>, Optional<?>> entry : components.entrySet()) {
				if (entry.getValue().orElse(null) instanceof ItemEnchantments enchantments) {
					for (var each : enchantments.entrySet()) levels += each.getIntValue();
				}
			}
			return components.size() * 256 + Math.min(levels, 255);
		}

		private static boolean within(ItemEnchantments want, ItemEnchantments have) {
			if (want.isEmpty()) return have.isEmpty();
			for (var each : want.entrySet()) {
				if (have.getLevel(each.getKey()) < each.getIntValue()) return false;
			}
			return true;
		}

		private static boolean within(Tag want, @Nullable Tag have) {
			if (want instanceof NumericTag a && have instanceof NumericTag b) return fraction(a) || fraction(b) ? a.getAsFloat() == b.getAsFloat() : a.getAsLong() == b.getAsLong();
			if (want instanceof CompoundTag a && have instanceof CompoundTag b) {
				for (String key : a.getAllKeys()) {
					if (!within(a.get(key), b.get(key))) return false;
				}
				return true;
			}
			if (want instanceof CollectionTag<?> a && have instanceof CollectionTag<?> b) {
				for (Tag each : a) {
					if (!in(each, b)) return false;
				}
				return !a.isEmpty() || b.isEmpty();
			}
			return want.equals(have);
		}

		private static boolean fraction(NumericTag tag) {
			return tag instanceof FloatTag || tag instanceof DoubleTag;
		}

		private static boolean in(Tag want, CollectionTag<?> list) {
			for (Tag each : list) {
				if (within(bare(want), bare(each))) return true;
			}
			return false;
		}

		private static Tag bare(Tag tag) {
			return tag instanceof CompoundTag wrapped && wrapped.size() == 1 && wrapped.contains("") ? wrapped.get("") : tag;
		}
	}

	public enum State {
		ATTACK, SPRINT, JUMP, AIR, SNEAK
	}

	public List<Move> list(State state) {
		return switch (state) {
			case ATTACK -> attacks;
			case SPRINT -> sprint;
			case JUMP -> jump;
			case AIR -> air;
			case SNEAK -> sneak;
		};
	}

	public boolean hasMoves() {
		return !attacks.isEmpty();
	}

	public List<Move> combo(State state) {
		List<Move> list = list(state == State.JUMP && jump.isEmpty() ? State.AIR : state);
		return list.isEmpty() ? attacks : list;
	}

	public boolean has(Move move, int index) {
		for (State state : State.values()) {
			List<Move> list = combo(state);
			if (index >= 0 && index < list.size() && list.get(index).equals(move)) return true;
		}
		return false;
	}

	public boolean matches(ItemStack stack) {
		return items.matches(stack);
	}

	int exact(ItemStack main, ItemStack off) {
		return (items.exact(main) << 16) + (offhand == null ? 0 : offhand.exact(off));
	}

	public ResourceLocation file() {
		return id.withPrefix(Moves.WEAPONS);
	}
}
