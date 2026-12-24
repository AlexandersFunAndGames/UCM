package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;

import javax.annotation.Nullable;
import java.util.List;

public record Motion(boolean fresh, float time, boolean playing, boolean held, int keys, int times, boolean eased,
	boolean later, float hit, double reach, boolean atZero, boolean moves) {
	public static Motion of(Clip clip, @Nullable Rows rows, String bone, float time, boolean playing, boolean held) {
		List<Clip.Key> keys = clip.keys();
		int times = (int) keys.stream().filter(key -> key.track().bone().equals(bone)).map(Clip.Key::time).distinct().count();
		boolean eased = keys.stream().anyMatch(key -> clip.easing(key.track().bone(), key.track().kind(), key.time()) != Easing.LINEAR);
		boolean later = keys.stream().anyMatch(key -> key.time() > 0);
		boolean atZero = keys.stream().anyMatch(key -> key.time() == 0);
		float hit = -1;
		double reach = -1;
		boolean moves = false;
		if (rows != null) {
			for (Rows.Row row : rows.rows()) {
				if (row.spot().kind() == Rows.Kind.MOVEMENT) moves = true;
				if (row.spot().kind() != Rows.Kind.HITBOXES || hit >= 0) continue;
				hit = row.from();
				var area = rows.keys().area(row.spot(), row.from());
				if (area != null) reach = area.range();
			}
		}
		return new Motion(clip.isNew(), time, playing, held, keys.size(), times, eased, later, hit, reach, atZero, moves);
	}
}
