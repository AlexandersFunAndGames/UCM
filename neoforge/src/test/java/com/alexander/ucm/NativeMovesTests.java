package com.alexander.ucm;

import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.fake.anim.AnimationHandler;
import com.alexander.ucm.fake.anim.FakeAnimatedMob;
import com.alexander.ucm.fake.anim.FakeAttackMob;
import com.alexander.ucm.fake.anim.IAnimatedEntity;
import com.alexander.ucm.fake.geo.FakeBrokenGeoMob;
import com.alexander.ucm.fake.geo.FakeGeoMob;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeMovesTests {
	private static String names(Object entity) {
		return NativeMoves.list(entity).stream().map(move -> move.name() + ":" + move.kind() + ":" + move.duration()).toList().toString();
	}

	@Test
	void animatedEntityListsItsStaticAnimations() {
		FakeAnimatedMob mob = new FakeAnimatedMob();
		assertEquals("[smash:ANIMATION:40, swing_attack:ANIMATION:25]", names(mob));
		assertNull(NativeMoves.find(mob, "unlisted"));
		assertNull(NativeMoves.find(mob, "no_animation"));
	}

	@Test
	void playGoesThroughTheLibraryHandler() {
		FakeAnimatedMob mob = new FakeAnimatedMob();
		AnimationHandler.INSTANCE.sent.clear();
		assertFalse(NativeMoves.playing(mob, null));
		NativeMoves.play(mob, NativeMoves.find(mob, "smash"));
		assertEquals(List.of(FakeAnimatedMob.SMASH), AnimationHandler.INSTANCE.sent);
		assertSame(FakeAnimatedMob.SMASH, mob.getAnimation());
		assertTrue(NativeMoves.playing(mob, null));
		assertTrue(NativeMoves.playing(mob, NativeMoves.find(mob, "smash")));
		assertFalse(NativeMoves.playing(mob, NativeMoves.find(mob, "swing_attack")));
		mob.setAnimation(IAnimatedEntity.NO_ANIMATION);
		assertFalse(NativeMoves.playing(mob, null));
	}

	@Test
	void attackStateAndAnimationStates() {
		FakeAttackMob mob = new FakeAttackMob();
		assertEquals("[attack_state/<n>:ATTACK_STATE:-1, charge:STATE:-1, idle:STATE:-1, sonic_boom:STATE:-1]", names(mob));
		assertNull(NativeMoves.find(mob, "attack_state/<n>"));
		assertNull(NativeMoves.find(mob, "attack_state/-1"));
		NativeMoves.Move move = NativeMoves.find(mob, "attack_state/3");
		assertFalse(NativeMoves.playing(mob, null));
		NativeMoves.play(mob, move);
		assertEquals(3, mob.getAttackState());
		assertTrue(NativeMoves.playing(mob, null));
		assertTrue(NativeMoves.playing(mob, move));
		assertFalse(NativeMoves.playing(mob, NativeMoves.find(mob, "attack_state/4")));
		assertFalse(NativeMoves.playing(mob, NativeMoves.find(mob, "idle")));
	}

	@Test
	void geckolibTriggerables() {
		FakeGeoMob mob = new FakeGeoMob();
		assertEquals("[attack/bite:GECKOLIB:-1, attack/slam:GECKOLIB:-1]", names(mob));
		NativeMoves.play(mob, NativeMoves.find(mob, "attack/slam"));
		assertEquals(List.of("attack/slam"), mob.triggered);
		assertNull(NativeMoves.find(mob, "idle/walk"));
	}

	@Test
	void brokenDetectorLeavesTheRest() {
		FakeBrokenGeoMob mob = new FakeBrokenGeoMob();
		assertEquals("[attack_state/<n>:ATTACK_STATE:-1, roar:STATE:-1]", names(mob));
		assertNull(NativeMoves.find(mob, "attack/bite"));
		NativeMoves.MoveException e = assertThrows(NativeMoves.MoveException.class, () -> NativeMoves.play(mob, NativeMoves.find(mob, "attack_state/2")));
		assertTrue(e.getMessage().contains("no attack 2"), e.getMessage());
	}
}
