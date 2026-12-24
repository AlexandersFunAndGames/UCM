package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.script.IdKind;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.VirtualItemHeightMode;
import com.lowdragmc.lowdraglib2.gui.ui.elements.VirtualScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Map;

class SoundList extends Dialog {
	private static final int ROW = 12;

	private final Map<String, Component> known = IdSearch.known(IdKind.SOUND);
	final TextField search = new TextField();
	private final VirtualScrollerView<String> rows = new VirtualScrollerView<>();
	private final Label nothing = new Label();
	private final Button copy = new Button();
	@Nullable
	private String picked;
	@Nullable
	private SoundInstance playing;

	SoundList(FittedScreen screen) {
		setId("sounds");
		setTitle("ucm.editor.sounds");
		overlay.layout(l -> l.width(300).maxHeightPercent(96));
		contentContainer.layout(l -> l.flexShrink(1).minHeight(0));
		search.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.sounds.search", known.size())));
		search.setTextResponder(text -> filter());
		search.layout(l -> l.widthPercent(100).height(16));
		rows.virtualScrollerViewStyle(s -> s.itemHeightMode(VirtualItemHeightMode.FIXED).estimatedItemHeight(ROW));
		rows.setItemUIProvider(this::row);
		rows.layout(l -> l.widthPercent(100).height(12 * ROW + 6).flexShrink(1).minHeight(30));
		nothing.setText("ucm.animator.search.nothing").layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(3));
		rows.viewPort.addChild(nothing);
		addContent(search);
		addContent(rows);
		copy.setText("ucm.editor.sounds.copy").setOnClick(e -> {
			close();
			Minecraft.getInstance().keyboardHandler.setClipboard(picked);
			screen.say(Component.translatable("ucm.editor.sounds.copied", picked));
		});
		copy.setActive(false);
		addButton(copy);
		addButton(new Button().setText("ucm.editor.close").setOnClick(e -> close()));
		filter();
	}

	@Override
	protected void onRemoved() {
		super.onRemoved();
		stop();
	}

	@Override
	public String name() {
		return "dialog";
	}

	private void filter() {
		String typed = search.getText().trim().toLowerCase(Locale.ROOT);
		List<String> found = known.keySet().stream()
			.filter(id -> IdSearch.matches(id, known.get(id), typed) || subtitle(id).getString().toLowerCase(Locale.ROOT).contains(typed))
			.toList();
		nothing.setDisplay(found.isEmpty());
		rows.setItems(found);
		rows.scrollToTop();
	}

	private Label row(String id) {
		MutableComponent name = known.get(id).copy();
		int faded = EditorTheme.current() == EditorTheme.MINECRAFT ? 0xD0D0D0 : EditorTheme.current().faded;
		name.append("  ").append(subtitle(id).copy().withColor(faded));
		Label row = new Label();
		row.setText(name);
		row.textStyle(s -> s.textAlignVertical(Vertical.CENTER).textWrap(TextWrap.HOVER_ROLL));
		row.setOverflowVisible(false);
		row.style(s -> s.backgroundTexture(DynamicTexture.of(() -> id.equals(picked) ? Themes.picked()
			: row.isSelfOrChildHover() ? new ColorRectTexture(EditorTheme.current().lane) : IGuiTexture.EMPTY)));
		row.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button == 0) pick(id);
		});
		row.layout(l -> l.widthPercent(100).height(ROW).paddingLeft(2));
		return row;
	}

	private void pick(String id) {
		picked = id;
		copy.setActive(true);
		stop();
		playing = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(ResourceLocation.parse(id)), 1, 1);
		Minecraft.getInstance().getSoundManager().play(playing);
	}

	private void stop() {
		if (playing != null) Minecraft.getInstance().getSoundManager().stop(playing);
	}

	private static Component subtitle(String id) {
		WeighedSoundEvents sound = Minecraft.getInstance().getSoundManager().getSoundEvent(ResourceLocation.parse(id));
		return sound == null || sound.getSubtitle() == null ? Component.empty() : sound.getSubtitle();
	}
}
