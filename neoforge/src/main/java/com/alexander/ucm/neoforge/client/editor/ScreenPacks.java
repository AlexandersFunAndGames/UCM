package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.PackMirrors;
import com.alexander.ucm.neoforge.EditorClient;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

class ScreenPacks {
	private final EditorScreen screen;
	@Nullable
	private NewPack newPack;
	@Nullable
	private PackSettings packSettings;
	private Runnable afterPack;
	private boolean firstPack;

	ScreenPacks(EditorScreen screen) {
		this.screen = screen;
	}

	void made(EditorPacks.Made made) {
		screen.packs.refresh();
		if (newPack == null || newPack.getParent() == null) return;
		if (!made.ok()) {
			newPack.refuse(made.message());
			return;
		}
		newPack.close();
		if (firstPack && (screen.dirty || !EditorClient.DRAFTS.isEmpty())) {
			EditorClient.pack = made.id();
			EditorClient.packGone = false;
			screen.refreshTree();
			screen.status.setText(Component.translatable(made.message()));
		} else switchPack(made.id(), Component.translatable(made.message()));
		if (EditorClient.pack.equals(made.id())) afterPack.run();
	}

	void packSettings(String pack) {
		EditorClient.packs.stream().filter(each -> each.id().equals(pack)).findFirst().ifPresentOrElse(listed -> {
			packSettings = new PackSettings(screen, screen.icons, listed);
			screen.show(packSettings);
		}, () -> screen.status.setText(Component.translatable("ucm.editor.zip.pack_gone")));
	}

	boolean mirror(PackMirrors.State state) {
		if (packSettings == null) return false;
		packSettings.mirror(state);
		return packSettings.getParent() != null;
	}

	void changed(EditorPacks.Made changed) {
		screen.packs.refresh();
		screen.startPage.refresh();
		boolean asking = packSettings != null && packSettings.getParent() != null;
		if (asking && !changed.ok()) {
			packSettings.refuse(Component.translatable(changed.message()));
			return;
		}
		if (asking) packSettings.close();
		screen.status.setText(Component.translatable(changed.message()));
	}

	void switchPack(String pack, Component message) {
		if (!EditorClient.DRAFTS.isEmpty()) {
			screen.status.setText(Component.translatable("ucm.editor.pack.drafts"));
			return;
		}
		screen.blockView.flush();
		boolean unsaved = screen.dirty || screen.unsent();
		screen.leave(() -> {
			EditorClient.pack = pack;
			EditorClient.packGone = false;
			if (screen.id != null && !screen.tree.has(screen.id)) {
				screen.loading = null;
				screen.closeFile();
			} else if (unsaved || screen.id != null && EditorFiles.addsUp(ResourceLocation.parse(screen.id))) screen.load(screen.id);
			screen.refreshTree();
			screen.status.setText(message);
		});
	}

	void newPack(Runnable then) {
		firstPack = !EditorClient.isListed(EditorClient.packs);
		// without any pack the animations belong nowhere yet, the first one takes them
		if (!firstPack && !EditorClient.DRAFTS.isEmpty()) {
			screen.status.setText(Component.translatable("ucm.editor.pack.drafts"));
			return;
		}
		afterPack = then;
		newPack = new NewPack();
		screen.show(newPack);
	}

	void inPack(Runnable then) {
		if (!EditorClient.isListed(EditorClient.packs)) newPack(then);
		else then.run();
	}
}
