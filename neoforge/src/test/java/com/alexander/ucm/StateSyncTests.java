package com.alexander.ucm;

import com.alexander.ucm.state.States;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StateSyncTests {
	@Test
	void timeLeftAndAgeSurviveAnotherClock() {
		ResourceLocation rage = ResourceLocation.parse("test:rage"), charged = ResourceLocation.parse("test:charged");
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
		new States(Map.of(rage, new States.On(30, 990), charged, new States.On(-1, 1000))).write(buf, 1000);
		States read = States.read(buf, 500);
		assertEquals(0, buf.readableBytes());
		assertEquals(2, read.on().size());
		assertEquals(30, read.on().get(rage).ticks());
		assertEquals(490, read.on().get(rage).start());
		assertEquals(-1, read.on().get(charged).ticks());
		assertEquals(500, read.on().get(charged).start());
	}
}
