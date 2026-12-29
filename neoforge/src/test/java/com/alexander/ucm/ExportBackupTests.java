package com.alexander.ucm;

import com.alexander.ucm.neoforge.client.anim.ModelExport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class ExportBackupTests {
	@Test
	void takesTheFirstFreeNumber(@TempDir Path dir) throws IOException {
		Path project = dir.resolve("player.bbmodel");
		assertNull(ModelExport.backUp(project));
		Files.writeString(dir.resolve("player_backup_1.bbmodel"), "oldest");
		Files.writeString(project, "keys");
		Path kept = ModelExport.backUp(project);
		assertEquals(dir.resolve("player_backup_2.bbmodel"), kept);
		assertEquals("keys", Files.readString(kept));
		assertEquals("oldest", Files.readString(dir.resolve("player_backup_1.bbmodel")));
		assertFalse(Files.exists(project));
	}
}
