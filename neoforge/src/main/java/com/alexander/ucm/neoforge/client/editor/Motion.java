package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Clip;

import java.util.List;

public record Motion(boolean fresh, float time, boolean playing, boolean held, int keys, int times, boolean eased) {
	public static Motion of(Clip clip, String bone, float time, boolean playing, boolean held) {
		List<Clip.Key> keys = clip.keys();
		int times = (int) keys.stream().filter(key -> key.track().bone().equals(bone)).map(Clip.Key::time).distinct().count();
		boolean eased = keys.stream().anyMatch(key -> clip.easing(key.track().bone(), key.track().kind(), key.time()) != Easing.LINEAR);
		return new Motion(clip.isNew(), time, playing, held, keys.size(), times, eased);
	}
}
