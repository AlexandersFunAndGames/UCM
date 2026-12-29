package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.neoforge.EditorBatchPayload;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SavingTests {
	@Test
	void aBigImportGoesOverInParts() {
		List<EditorFiles.Edit> edits = IntStream.range(0, 150).mapToObj(i -> new EditorFiles.Edit("ucmtest:animations/swings",
			"animation." + i, i < 100 ? "{}" : "x".repeat(EditorFiles.MAX_JSON), "null", i % 2 == 1)).toList();
		List<EditorFiles.Edit> received = new ArrayList<>();
		for (List<EditorFiles.Edit> part : Saving.split(edits)) {
			assertTrue(part.stream().mapToInt(edit -> edit.json().length() + edit.base().length()).sum() <= EditorFiles.MAX_JSON * 8);
			var buffer = Unpooled.buffer();
			// the codec refuses a part that is too long
			EditorBatchPayload.CODEC.encode(buffer, new EditorBatchPayload(1, "pack", part));
			received.addAll(EditorBatchPayload.CODEC.decode(buffer).edits());
		}
		assertEquals(edits, received);
	}
}
