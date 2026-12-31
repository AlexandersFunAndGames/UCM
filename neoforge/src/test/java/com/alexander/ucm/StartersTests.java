package com.alexander.ucm;

import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class StartersTests {
	private static Scripts load(String path, String json) {
		Scripts scripts = Scripts.load(Map.of(ResourceLocation.parse("ucmtest:" + path), JsonParser.parseString(json)), Side.SERVER, null);
		assertEquals(List.of(), scripts.errors(), json);
		return scripts;
	}

	@Test
	void everyTriggerLoads() {
		assertEquals(21, Triggers.REGISTRY.size());
		for (Trigger trigger : Triggers.REGISTRY) {
			String id = Triggers.REGISTRY.getKey(trigger).getPath();
			load("events/starter", Starters.event(id, "", "starter"));
			if (trigger.self() == ValueType.WORLD) continue;
			load("events/starter", Starters.event(id, "minecraft:zombie", "starter"));
			load("events/starter", Starters.event(id, "#minecraft:undead", "starter"));
		}
	}

	@Test
	void damageTypeIsReadByTheGame() {
		String json = Starters.damageType(ResourceLocation.parse("ucmtest:damage_type/acid"));
		DamageType type = DamageType.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
		assertEquals("ucmtest.acid", type.msgId());
	}

	@Test
	void goalsLoad() {
		assertEquals(1, load("goals/starter", Starters.goal("minecraft:zombie")).goals().size());
		assertEquals(1, load("goals/starter", Starters.playing("minecraft:zombie", ResourceLocation.parse("ucmtest:wave"))).goals().size());
	}

	@Test
	void attacksLoad() {
		Scripts scripts = Scripts.load(Map.of(
			ResourceLocation.parse("ucmtest:animations/swings"),
				JsonParser.parseString("{\"animations\": {\"animation.slash\": {\"animation_length\": 1}}}"),
			ResourceLocation.parse("ucmtest:attacks/starter"), JsonParser.parseString(Starters.attack("minecraft:iron_sword",
				ResourceLocation.parse("ucmtest:slash")))
		), Side.SERVER, null);
		assertEquals(List.of(), scripts.errors());
		Attack attack = scripts.attacks().attack(ResourceLocation.parse("ucmtest:starter"));
		assertEquals(Move.Trigger.CLICK, attack.input());
		assertEquals(Set.of(Items.IRON_SWORD), attack.holding().ids());
		assertNotNull(attack.start());
	}

	@Test
	void weaponLoads() {
		load("weapons/starter", Starters.of("weapons"));
	}

	@Test
	void namesFromWhatWasTyped() {
		assertEquals("zombie_jump", EditorFiles.name("Zombie jump"));
		assertEquals("mobs/big-one", EditorFiles.name(" Mobs / Big-one! "));
		assertEquals("a", EditorFiles.name("../a/"));
		assertEquals("", EditorFiles.name("!?"));
	}
}
