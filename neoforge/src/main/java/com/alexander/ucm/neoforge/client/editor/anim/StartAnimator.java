package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.editor.EditorScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.Optional;

public final class StartAnimator {
	private static AnimationScreen on(@Nullable EntityType<?> mob) {
		AnimationScreen.open();
		AnimationScreen screen = (AnimationScreen) EditorClient.listener;
		screen.pick(mob);
		return screen;
	}

	public static void animation(EntityType<?> mob, String name, @Nullable EditorFiles.Edit goal) {
		AnimationScreen screen = on(mob);
		Clip made = screen.drafts.make(screen.who.file(), name);
		if (made == null) {
			screen.say(Component.translatable("ucm.animator.new.taken", name));
			return;
		}
		made.playedBy(goal);
		screen.openNew(made);
	}

	public static void attack() {
		NewAttack.open(on(null));
	}

	public static void file(ResourceLocation file) {
		AnimationScreen screen = on(Who.of(file));
		Optional<Entry> found = screen.list().stream().filter(row -> file.equals(screen.drafts.file(row.id())) || row.move() != null && file.equals(row.move().withPrefix(Moves.MOVES))
			|| row.weapon() != null && file.equals(row.weapon().withPrefix(Moves.WEAPONS))).findFirst();
		if (found.isPresent()) {
			screen.open(found.get());
			return;
		}
		EditorScreen.open();
		((EditorScreen) EditorClient.listener).load(file.toString());
	}

	private StartAnimator() {
	}
}
