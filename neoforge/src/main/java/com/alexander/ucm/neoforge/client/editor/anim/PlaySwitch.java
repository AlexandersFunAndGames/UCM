package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorDeletePayload;
import com.alexander.ucm.neoforge.EditorLoadPayload;
import com.alexander.ucm.neoforge.EditorSavePayload;
import com.alexander.ucm.neoforge.client.editor.Asks;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;

// whether the animation has the goal that plays it while its mob is aggressive
final class PlaySwitch extends Toggle {
	private final AnimationScreen screen;
	@Nullable
	private EditorFiles.Source loaded;
	private String asked = "";
	@Nullable
	private String sent;

	PlaySwitch(AnimationScreen screen) {
		this.screen = screen;
		setText("ucm.editor.start.animation.play").setOnToggleChanged(this::turn);
		style(s -> s.tooltips(Component.translatable("ucm.animator.play.goal.tooltip")));
		layout(l -> l.widthPercent(100));
		AnimationScreen.wrap(this);
		setId("play_aggressive");
	}

	void refresh() {
		Clip clip = screen.clip();
		boolean shown = screen.mob() != null && clip != null && screen.canEdit() && clip.animation().copyOf() == null
			&& screen.canDelete(screen.entry());
		setDisplay(shown);
		if (!shown) return;
		EditorFiles.File goal = goal(clip);
		if (goal != null) {
			// asks again when the file was saved since
			String version = goal.id() + " " + goal.changed();
			if (!version.equals(asked)) {
				asked = version;
				loaded = null;
				PacketDistributor.sendToServer(new EditorLoadPayload(EditorClient.pack, goal.id()));
			}
		}
		boolean pending = clip.goal() != null && (clip.isNew() || screen.saving());
		setOn(pending || goal != null && loaded(goal) && Starters.plays(loaded.json(), clip.animation().id()), false);
		setActive(sent == null && !screen.saving() && (goal == null || loaded(goal) && goal.editable()));
	}

	private boolean loaded(EditorFiles.File goal) {
		return loaded != null && loaded.id().equals(goal.id());
	}

	private static ResourceLocation goalId(Clip clip) {
		return clip.animation().id().withPrefix("goals/");
	}

	private static String name(Clip clip) {
		return goalId(clip).getPath().substring("goals/".length());
	}

	@Nullable
	private static EditorFiles.File goal(Clip clip) {
		String id = goalId(clip).toString();
		return EditorClient.files.stream().filter(file -> file.id().equals(id)).findFirst().orElse(null);
	}

	private void turn(boolean on) {
		Clip clip = screen.clip();
		EditorFiles.File goal = goal(clip);
		ResourceLocation animation = clip.animation().id();
		String mob = EntityType.getKey(screen.mob()).toString();
		if (on) {
			if (goal != null) {
				screen.say(Component.translatable("ucm.animator.new.taken", name(clip)));
				return;
			}
			EditorFiles.Edit edit = new EditorFiles.Edit(goalId(clip).toString(), "", Starters.playing(mob, animation), "null");
			if (clip.isNew()) clip.playedBy(edit);
			else {
				sent = edit.id();
				PacketDistributor.sendToServer(new EditorSavePayload(pack(clip), edit.id(), edit.json(), edit.base()));
			}
			screen.refreshValues();
			return;
		}
		clip.playedBy(null);
		if (goal == null || !Starters.plays(loaded.json(), animation)) screen.refreshValues();
		else if (Starters.untouched(loaded.json(), mob, animation) && !edited(goal)) remove(goal);
		else {
			screen.refreshValues();
			screen.show(Asks.confirm(Component.translatable("ucm.animator.play.off.confirm", name(clip)), "ucm.editor.delete", () -> remove(goal)));
		}
	}

	// unsaved edits in the script editor
	private static boolean edited(EditorFiles.File goal) {
		return EditorClient.script != null && EditorClient.script.id().equals(goal.id());
	}

	private static String pack(Clip clip) {
		String file = clip.file().toString();
		return EditorClient.files.stream().filter(listed -> listed.id().equals(file)).map(EditorFiles.File::pack)
			.findFirst().orElse(EditorClient.pack);
	}

	private void remove(EditorFiles.File goal) {
		sent = goal.id();
		if (edited(goal)) EditorClient.script = null;
		PacketDistributor.sendToServer(new EditorDeletePayload(goal.pack(), goal.id(), ""));
		screen.refreshValues();
	}

	boolean arrived(EditorFiles.Source source) {
		if (!asked.startsWith(source.id() + " ")) return false;
		loaded = source;
		return true;
	}

	boolean result(EditorFiles.Result result) {
		if (!result.id().equals(sent)) return false;
		sent = null;
		screen.say(Component.translatable(result.message()));
		return true;
	}
}
