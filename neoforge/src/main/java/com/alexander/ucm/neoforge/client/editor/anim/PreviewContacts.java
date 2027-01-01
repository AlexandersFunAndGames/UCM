package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationContact;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Touch;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.BiConsumer;

// the contact rows against the preview's blocks, a tick at a time
final class PreviewContacts {
	private final Rows rows;
	private final List<AnimationContact> contacts;
	private final Watch[] watches;

	PreviewContacts(Rows rows) {
		this.rows = rows;
		contacts = rows.contacts();
		watches = new Watch[contacts.size()];
		for (int i = 0; i < watches.length; i++) watches[i] = new Watch();
	}

	void tick(PreviewPlayer player, Animation animation, float seconds, int tick, Level level, BiConsumer<AnimationContact, Touch> touched) {
		for (int i = 0; i < watches.length; i++) {
			AnimationContact row = contacts.get(i);
			Watch watch = watches[i];
			if (seconds > row.to()) {
				watch.last = null;
				continue;
			}
			Blade blade = blade(player, animation, Hits.hand(player, row.hand()), seconds);
			// no sweep across a jump
			if (watch.last != null && watch.last.tip().distanceToSqr(blade.tip()) > 16) watch.last = null;
			Blade before = watch.last == null ? blade : watch.last;
			boolean clear = watch.last != null && watch.clear;
			watch.last = blade;
			if (seconds < row.from()) {
				watch.inside = false;
				watch.clear = false;
				continue;
			}
			Touch touch = Touch.of(before, blade, before == blade ? 0 : 0.05, clear, pos -> level.getBlockState(pos).getCollisionShape(level, pos));
			watch.clear = touch == null;
			if (touch == null) {
				watch.inside = false;
				continue;
			}
			boolean again = row.every() > 0 && tick - watch.playedAt >= row.every() * 20 && touch.at().distanceTo(watch.point) >= 0.1;
			if (watch.inside && !again) continue;
			watch.inside = true;
			watch.playedAt = tick;
			watch.point = touch.at();
			touched.accept(row, touch);
		}
	}

	private Blade blade(PreviewPlayer player, Animation animation, InteractionHand hand, float seconds) {
		Blade blade = Hits.scaled(player, BladeSampler.sample(player, hand, animation, rows.defaults(), List.of(seconds))).getFirst();
		for (HitboxRow row : rows.hitboxes().values()) {
			if (!row.blade() || Hits.hand(player, row.hit().hand()) != hand) continue;
			blade = blade.reaching(player.reach(row.hit()));
			break;
		}
		return blade.facing(player.getEyePosition(), 0, 0);
	}

	private static final class Watch {
		@Nullable
		private Blade last;
		private int playedAt;
		private Vec3 point = Vec3.ZERO;
		private boolean inside, clear;
	}
}
