package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.WeaponDraft;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DraftsTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("test", path);
	}

	@AfterEach
	void reset() {
		ClientMoves.reset();
	}

	@Test
	void savedVersionFollowsItsOpenParent() {
		ClientMoves.load(Map.of(id("moves/slash"), "{\"phases\": [{\"name\": \"a\", \"duration\": 4}]}",
			id("weapons/swords"), "{\"items\": [\"minecraft:iron_sword\", \"minecraft:diamond_sword\"], \"attacks\": [\"test:slash\"]}",
			id("weapons/katana"), "{\"parent\": \"test:swords\", \"items\": [\"minecraft:iron_sword\"]}"), JsonOps.INSTANCE);
		Drafts drafts = new Drafts();
		drafts.reload();
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		WeaponDraft swords = drafts.weapon(id("weapons/swords"));
		assertNull(swords.priority(5));
		assertEquals(id("katana"), drafts.find(sword).id());
		assertEquals(6, drafts.find(sword).priority());
		swords.undo();
		assertEquals(1, drafts.find(sword).priority());
	}
}
