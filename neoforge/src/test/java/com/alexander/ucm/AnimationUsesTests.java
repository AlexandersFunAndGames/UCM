package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.editor.anim.AnimationUses;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AnimationUsesTests {
	private static final Weapon.Items SWORDS = tag("swords"), AXES = tag("axes");

	@Test
	void animationUsedByTwoWeapons() {
		AnimationUses uses = of(List.of(attack("slash", SWORDS, "swing"), attack("chop", AXES, "swing")), "swing");
		assertEquals(Set.of(id("swing")), uses.weapons().get(Optional.of(SWORDS)));
		assertEquals(Set.of(id("swing")), uses.weapons().get(Optional.of(AXES)));
		assertEquals(2, uses.attacks().get(id("swing")).size());
	}

	@Test
	void comboIsInOrder() {
		AnimationUses uses = of(List.of(attack("c", SWORDS, "third", "b"), attack("a", SWORDS, "first"), attack("b", SWORDS, "second", "a")),
			"first", "second", "third");
		assertEquals(1, uses.combos().size());
		assertEquals(List.of(id("first"), id("second"), id("third")), AnimationUses.played(uses.combos().getFirst()));
	}

	@Test
	void chargingAnimationCounts() {
		Attack charged = attack("heavy", SWORDS, "release", new Attack.Charging(id("windup"), 10, new Moves.View(null, false)));
		AnimationUses uses = of(List.of(charged), "release", "windup");
		assertEquals(Set.of(id("release"), id("windup")), uses.weapons().get(Optional.of(SWORDS)));
		assertEquals(List.of(charged), uses.attacks().get(id("windup")));
	}

	@Test
	void animationNothingUses() {
		AnimationUses uses = of(List.of(attack("slash", SWORDS, "swing")), "swing", "wave");
		assertFalse(uses.attacks().containsKey(id("wave")));
		assertEquals(List.of(id("swing"), id("wave")), uses.packs().get("test"));
	}

	@Test
	void attackWithoutHolding() {
		AnimationUses uses = of(List.of(attack("punch", null, "jab")), "jab");
		assertEquals(Map.of(Optional.empty(), Set.of(id("jab"))), uses.weapons());
	}

	@Test
	void combosAreCapped() {
		int count = 12;
		String[] names = IntStream.range(0, count).mapToObj(i -> "a" + i).toArray(String[]::new);
		List<Attack> attacks = new ArrayList<>(List.of(attack(names[0], SWORDS, names[0])));
		for (int i = 1; i < count; i++) {
			attacks.add(attack(names[i], SWORDS, names[i], names));
		}
		assertEquals(16, of(attacks, names).combos().size());
	}

	private static AnimationUses of(List<Attack> attacks, String... animations) {
		return AnimationUses.of(attacks, Arrays.stream(animations).map(AnimationUsesTests::id).toList());
	}

	private static Attack attack(String name, @Nullable Weapon.Items holding, String animation, String... after) {
		return attack(name, holding, animation, null, after);
	}

	private static Attack attack(String name, @Nullable Weapon.Items holding, String animation, @Nullable Attack.Charging charging, String... after) {
		Attack.Play play = new Attack.Play(id(animation), 1, false, InteractionHand.MAIN_HAND, new Moves.View(null, false), false, 0, 0, Animation.Loop.ONCE, 20);
		List<Attack.After> follows = Arrays.stream(after).map(other -> new Attack.After(id(other), "combo")).toList();
		return new Attack(id(name), null, null, null, holding, null, follows, null, false, 0, 0, charging, play, null);
	}

	private static Weapon.Items tag(String path) {
		return new Weapon.Items(Set.of(), List.of(TagKey.create(Registries.ITEM, id(path))), List.of(), List.of());
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("test", path);
	}
}
