package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNull;

class DraftsTests {
	@Test
	void rowsGoWithTheirOutdatedClip() {
		ResourceLocation file = ResourceLocation.parse("ucmtest:animations/swings");
		Clip kept = new Clip(file, "animation.swing", JsonParser.parseString("{\"animation_length\": 1}").getAsJsonObject());
		EditorClient.HISTORY.addAll(List.of(kept, new Rows(file, "animation.swing", new JsonObject(), 1)));
		Drafts drafts = new Drafts();
		ClientAnimations.load(Map.of(file, "{\"animations\": {\"animation.swing\": {\"animation_length\": 2}}}"), Map.of());
		drafts.reload();
		assertNull(drafts.rows(drafts.clip(kept.animation().id())));
	}
}
