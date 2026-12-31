package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.editor.DamageFiles;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.editor.TagFiles;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.neoforge.EditorAskUsersPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorDeletePayload;
import com.alexander.ucm.neoforge.EditorRenamePayload;
import com.alexander.ucm.neoforge.EditorUsersPayload;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.stream.Collectors;

public record FileOps(EditorScreen screen) {
	void rename(String from) {
		screen.blockView.flush();
		if (screen.waiting() || !screen.tree.has(from)) return;
		if (from.equals(screen.id) && (screen.dirty || screen.unsent())) {
			screen.status.setText(Component.translatable("ucm.editor.rename.save_first"));
			return;
		}
		String path = ResourceLocation.parse(from).getPath();
		String folder = path.substring(0, path.indexOf('/', TagFiles.isTag(path) ? "tags/".length() : 0) + 1);
		String type = Assets.is(from) ? path.substring(path.lastIndexOf('.')) : "";
		String old = path.substring(folder.length(), path.length() - type.length());
		String start = ResourceLocation.parse(from).getNamespace() + ":" + folder;
		// the regex cap keeps the id inside the packet limit
		screen.prompt("ucm.editor.rename", old, "[a-z0-9_./-]{0," + (EditorFiles.MAX_ID - start.length() - type.length()) + "}", name -> {
			if (name.equals(old)) return;
			Component refused = folder.equals("queries/") ? NewFile.queryProblem(name) : null;
			if (refused != null) {
				screen.status.setText(refused);
				return;
			}
			screen.renaming = new EditorRenamePayload(from, start + name + type);
			screen.refreshButtons();
			PacketDistributor.sendToServer(screen.renaming);
		});
	}

	void delete(String fileId) {
		if (screen.waiting() || !screen.tree.has(fileId)) return;
		// animations get asked about first, to name the files that play them
		if (ResourceLocation.parse(fileId).getPath().startsWith("animations/")) {
			PacketDistributor.sendToServer(new EditorAskUsersPayload(fileId, ""));
			return;
		}
		EditorDeletePayload delete = new EditorDeletePayload(screen.tree.file(fileId).pack(), fileId, "");
		Component message = Component.translatable("ucm.editor.delete.confirm", fileId, PackPicker.name(delete.pack(), false));
		screen.confirm(message, "ucm.editor.delete", () -> PacketDistributor.sendToServer(delete));
	}

	void deleteAnimations(EditorUsersPayload answer) {
		if (screen.waiting() || !screen.tree.has(answer.id())) return;
		EditorDeletePayload delete = new EditorDeletePayload(screen.tree.file(answer.id()).pack(), answer.id(), "");
		JsonElement json = ClientAnimations.files().get(ResourceLocation.parse(answer.id()));
		String names = json instanceof JsonObject file && file.get("animations") instanceof JsonObject animations
			? animations.keySet().stream().map(Animations::path).collect(Collectors.joining(", ")) : "";
		Component message = usedBy(Component.translatable("ucm.editor.delete.animations.confirm", answer.id(),
			PackPicker.name(delete.pack(), false), names), answer);
		String unsaved = EditorClient.lost(EditorClient.DRAFTS, answer.id())
			.map(draft -> draft instanceof Rows rows ? rows.animation().getPath() : ((Clip) draft).animation().id().getPath())
			.distinct().collect(Collectors.joining(", "));
		if (!unsaved.isEmpty()) message = Component.translatable("ucm.editor.delete.unsaved", message, unsaved);
		screen.confirm(message, "ucm.editor.delete", () -> PacketDistributor.sendToServer(delete));
	}

	public static Component usedBy(Component message, EditorUsersPayload answer) {
		// the goals get their own line
		List<String> users = answer.users().stream().filter(user -> !answer.goals().contains(user)).toList();
		if (!users.isEmpty()) {
			String named = String.join(", ", users.subList(0, Math.min(users.size(), 8)));
			if (users.size() > 8) named += ", ...";
			message = Component.translatable("ucm.editor.delete.used", message, named);
		}
		if (answer.goals().isEmpty()) return message;
		return Component.translatable("ucm.editor.delete.goals", message, String.join(", ", answer.goals()));
	}

	void duplicate(String fileId) {
		boolean asset = Assets.is(fileId);
		int end = asset ? fileId.lastIndexOf('.') : fileId.length();
		String name = fileId.substring(0, end) + "_copy";
		String extension = fileId.substring(end);
		String copy = name + extension;
		for (int i = 2; screen.tree.has(copy); i++) copy = name + "_" + i + extension;
		if (copy.length() > EditorFiles.MAX_ID) {
			screen.status.setText(Component.translatable("ucm.editor.file.duplicate.long"));
			return;
		}
		String free = copy;
		if (asset) {
			screen.assets.copy(fileId, free);
			return;
		}
		screen.withOpen(fileId, () -> {
			screen.blockView.flush();
			String typed = screen.json.text();
			String text = screen.file != null && screen.file.kind() == ScriptFile.Kind.TABLE ? TableForm.whole(fileId, typed) : typed;
			String copied = DamageFiles.isDamageType(free.substring(free.indexOf(':') + 1))
				? Starters.copiedDamageType(text, ResourceLocation.parse(free)) : text;
			screen.leave(() -> {
				screen.open(free, copied);
				screen.save();
			});
		});
	}
}
