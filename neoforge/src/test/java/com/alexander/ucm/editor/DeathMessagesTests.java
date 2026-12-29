package com.alexander.ucm.editor;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DeathMessagesTests {
	@TempDir
	Path pack;

	@Test
	void writesAllKeysAndKeepsHandWrittenAndSharedOnes() throws IOException, PackJson.Refused {
		ResourceLocation acid = ResourceLocation.parse("a:damage_type/acid");
		write("data/a/damage_type/acid.json", "{\"message_id\": \"a.acid\"}");
		write("assets/a/lang/en_us.json", "{\"death.attack.a.acid.item\": \"by hand\"}");

		change(acid, "%1$s melted");
		assertEquals("%1$s melted", lang("death.attack.a.acid"));
		assertEquals("%1$s melted", lang("death.attack.a.acid.player"));
		assertEquals("by hand", lang("death.attack.a.acid.item"));
		change(acid, "%1$s dissolved");
		assertEquals("%1$s dissolved", lang("death.attack.a.acid.player"));

		write("data/b/damage_type/copy.json", "{\"neoforge:value\": {\"message_id\": \"a.acid\"}}");
		assertThrows(PackJson.Refused.class, () -> change(acid, ""));
		PackJson.Refused shared = assertThrows(PackJson.Refused.class, () -> change(acid, "%1$s gone"));
		assertEquals(List.of("b:copy"), shared.named);
		assertEquals("%1$s dissolved", lang("death.attack.a.acid"));
		Files.delete(pack.resolve("data/b/damage_type/copy.json"));
		change(acid, "");
		assertEquals("", lang("death.attack.a.acid"));
		assertEquals("", lang("death.attack.a.acid.player"));
		assertEquals("by hand", lang("death.attack.a.acid.item"));
	}

	@Test
	void copyGetsItsOwnMessage() {
		ResourceLocation copy = ResourceLocation.parse("a:damage_type/sub/acid_copy");
		JsonObject plain = GsonHelper.parse(Starters.copiedDamageType("{\"message_id\": \"a.acid\"}", copy));
		assertEquals("a.sub.acid_copy", plain.get("message_id").getAsString());
		JsonObject wrapped = GsonHelper.parse(Starters.copiedDamageType("{\"neoforge:value\": {\"message_id\": \"a.acid\"}}", copy));
		assertEquals("a.sub.acid_copy", wrapped.getAsJsonObject("neoforge:value").get("message_id").getAsString());
		assertEquals("{", Starters.copiedDamageType("{", copy));
	}

	private void change(ResourceLocation file, String text) throws IOException, PackJson.Refused {
		DeathMessages messages = new DeathMessages(pack.resolve("."));
		messages.change(file, text);
		messages.save();
	}

	private String lang(String key) throws IOException {
		JsonObject texts = GsonHelper.parse(Files.readString(pack.resolve("assets/a/lang/en_us.json")));
		return texts.has(key) ? texts.get(key).getAsString() : "";
	}

	private void write(String path, String text) throws IOException {
		Files.createDirectories(pack.resolve(path).getParent());
		Files.writeString(pack.resolve(path), text);
	}
}
