package com.alexander.ucm.editor.anim;

import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.Combos;
import com.alexander.ucm.move.Weapon;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

// what each of the animations is for. an empty weapon is an attack that takes anything
public record AnimationUses(Map<ResourceLocation, List<Attack>> attacks, Map<Optional<Weapon.Items>, Set<ResourceLocation>> weapons,
		List<List<Attack>> combos, Map<String, List<ResourceLocation>> packs) {

	public static AnimationUses of(Collection<Attack> loaded, List<ResourceLocation> animations) {
		List<Attack> sorted = loaded.stream().sorted(Comparator.comparing(Attack::id)).toList();
		Set<ResourceLocation> known = new LinkedHashSet<>(animations);
		Map<ResourceLocation, List<Attack>> attacks = new LinkedHashMap<>();
		Map<Optional<Weapon.Items>, Set<ResourceLocation>> weapons = new LinkedHashMap<>();
		for (Attack attack : sorted) {
			Stream.of(attack.animation() == null ? null : attack.animation().animation(), attack.charging() == null ? null : attack.charging().animation())
				.filter(Objects::nonNull).distinct().filter(known::contains).forEach(id -> {
					attacks.computeIfAbsent(id, i -> new ArrayList<>()).add(attack);
					weapons.computeIfAbsent(Optional.ofNullable(attack.holding()), h -> new LinkedHashSet<>()).add(id);
				});
		}
		List<List<Attack>> combos = Combos.all(sorted, attack -> attack.animation() != null && known.contains(attack.animation().animation()));
		Map<String, List<ResourceLocation>> packs = new TreeMap<>();
		for (ResourceLocation id : known) packs.computeIfAbsent(id.getNamespace(), n -> new ArrayList<>()).add(id);
		return new AnimationUses(attacks, weapons, combos, packs);
	}

	public static List<ResourceLocation> played(List<Attack> combo) {
		return combo.stream().map(attack -> attack.animation().animation()).toList();
	}
}
