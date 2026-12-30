package com.alexander.ucm;

import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Where;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScriptExceptionTests {
	@Test
	void keepsWhereAndBareMessage() {
		Where where = new Where(ResourceLocation.parse("ucmtest:events/hurt"), "where.of");
		ScriptException e = new ScriptException("there's nothing to read the property of", where);
		assertEquals(where, e.where());
		assertEquals("there's nothing to read the property of", e.detail());
		assertEquals("ucmtest:events/hurt at where.of: there's nothing to read the property of", e.getMessage());
	}
}
