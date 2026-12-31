package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.editor.EditorScreen;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

public final class StartAnimator {
	private static AnimationScreen on(@Nullable EntityType<?> mob) {
		AnimationScreen.open();
		AnimationScreen screen = (AnimationScreen) EditorClient.listener;
		screen.pick(mob);
		return screen;
	}

	public static void animation(EntityType<?> mob, String name, UsedFor use, @Nullable EditorFiles.Edit goal) {
		AnimationScreen screen = on(mob);
		// there can be an unsaved one the dialog didn't know about
		Component why = use.refused(mob, screen.drafts.all());
		if (why != null) screen.say(why);
		else if (use == UsedFor.PLAY) {
			Clip made = make(screen, name, goal);
			if (made != null) screen.openNew(made);
		} else if (!screen.make(name, use)) screen.say(Component.translatable("ucm.animator.new.taken", name));
	}

	public static void attack(String name, EditorFiles.Edit attack) {
		AnimationScreen screen = on(null);
		Clip made = make(screen, name, attack);
		if (made == null) return;
		screen.drafts.startRow(made, Rows.Kind.HITBOXES);
		screen.openNew(made);
	}

	public static void imported(String name, JsonObject file, List<Component> leftOut) {
		EntityType<?> mob = Who.of(Drafts.inPack("animations/" + name));
		AnimationScreen screen;
		if (EditorClient.listener instanceof AnimationScreen open) {
			screen = open;
			if (mob != null) screen.pick(mob);
		}
		else screen = on(mob);
		screen.importFile(name, file, leftOut);
	}

	@Nullable
	public static Component mobName(String name) {
		return Who.of(Drafts.inPack("animations/" + name)) == null ? null : Component.translatable("ucm.animator.new.mob", name);
	}

	@Nullable
	private static Clip make(AnimationScreen screen, String name, @Nullable EditorFiles.Edit playedBy) {
		Clip made = screen.drafts.make(screen.who.file(), name);
		if (made == null) screen.say(Component.translatable("ucm.animator.new.taken", name));
		else made.playedBy(playedBy);
		return made;
	}

	public static void file(ResourceLocation file) {
		AnimationScreen screen = on(Who.of(file));
		Optional<Entry> found = screen.list().stream().filter(row -> file.equals(screen.drafts.file(row.id()))).findFirst();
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
