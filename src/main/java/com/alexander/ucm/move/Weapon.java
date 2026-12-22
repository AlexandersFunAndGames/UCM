package com.alexander.ucm.move;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record Weapon(ResourceLocation id, Items items, @Nullable Items offhand, boolean twoHanded, int priority, List<Move> attacks, List<Move> sprint, List<Move> jump, List<Move> air, List<Move> sneak,
	Map<Integer, Move> keys, int comboReset, float reach, List<Move.Branch> branches) {

	public record Items(Set<Item> ids, List<TagKey<Item>> tags, List<ResourceLocation> missing) {
		public boolean matches(ItemStack stack) {
			if (ids.contains(stack.getItem())) return true;
			for (TagKey<Item> tag : tags) {
				if (stack.is(tag)) return true;
			}
			return false;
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

	public ResourceLocation file() {
		return id.withPrefix(Moves.WEAPONS);
	}
}
