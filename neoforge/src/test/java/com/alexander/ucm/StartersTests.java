package com.alexander.ucm;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StartersTests {
	private static Scripts load(String path, String json) {
		Scripts scripts = Scripts.load(Map.of(ResourceLocation.parse("ucmtest:" + path), JsonParser.parseString(json)), Side.SERVER, null);
		assertEquals(List.of(), scripts.errors(), json);
		return scripts;
	}

	@Test
	void everyTriggerLoads() {
		assertEquals(11, Triggers.REGISTRY.size());
		for (Trigger trigger : Triggers.REGISTRY) {
			String id = Triggers.REGISTRY.getKey(trigger).getPath();
			load("events/starter", Starters.event(id, "", "starter"));
			if (trigger.self() == ValueType.LEVEL) continue;
			load("events/starter", Starters.event(id, "minecraft:zombie", "starter"));
			load("events/starter", Starters.event(id, "#minecraft:undead", "starter"));
		}
	}

	@Test
	void goalsLoad() {
		assertEquals(1, load("goals/starter", Starters.goal("minecraft:zombie")).goals().size());
		assertEquals(1, load("goals/starter", Starters.playing("minecraft:zombie", ResourceLocation.parse("ucmtest:wave"))).goals().size());
	}

	@Test
	void namesFromWhatWasTyped() {
		assertEquals("zombie_jump", EditorFiles.name("Zombie jump"));
		assertEquals("mobs/big-one", EditorFiles.name(" Mobs / Big-one! "));
		assertEquals("a", EditorFiles.name("../a/"));
		assertEquals("", EditorFiles.name("!?"));
	}
}
