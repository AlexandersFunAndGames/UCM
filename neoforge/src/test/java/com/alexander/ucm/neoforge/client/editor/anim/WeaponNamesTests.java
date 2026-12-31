package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.move.Weapon;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WeaponNamesTests {
	@Test
	void emptyTagWithComponentsStillHasAName() {
		ResourceLocation tag = ResourceLocation.parse("some:tag");
		Weapon.Items tagged = new Weapon.Items(Set.of(), List.of(TagKey.create(Registries.ITEM, tag)), List.of(), List.of());
		Weapon.Items special = new Weapon.Items(Set.of(), List.of(), List.of(new Weapon.Special(tagged, DataComponentPatch.EMPTY)), List.of());
		assertEquals(tag, WeaponNames.unresolved(special));
	}
}
