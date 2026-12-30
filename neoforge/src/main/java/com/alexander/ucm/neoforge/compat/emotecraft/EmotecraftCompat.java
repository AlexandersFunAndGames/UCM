package com.alexander.ucm.neoforge.compat.emotecraft;

import io.github.kosmx.emotes.api.events.client.ClientEmoteAPI;

public final class EmotecraftCompat {
	public static void stop() {
		ClientEmoteAPI.stopEmote();
	}

	private EmotecraftCompat() {
	}
}
