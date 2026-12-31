package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class PlayAlong {
	private final AnimationScreen screen;
	private final Set<ResourceLocation> on = new LinkedHashSet<>();
	private List<ResourceLocation> built = List.of();
	private List<Entry> entries = List.of();

	PlayAlong(AnimationScreen screen) {
		this.screen = screen;
	}

	boolean has(ResourceLocation id) {
		return on.contains(id);
	}

	void flip(ResourceLocation id) {
		if (on.remove(id)) return;
		if (screen.drafts.clip(id) == null) screen.say(Component.translatable("ucm.animator.along.refused", screen.drafts.original(id).refused()));
		else on.add(id);
	}

	void take(PlayAlong from) {
		on.addAll(from.on);
	}

	void refresh(List<Entry> found) {
		entries = found;
		Entry open = screen.entry();
		on.removeIf(id -> open != null && open.id().equals(id) || found.stream().noneMatch(entry -> entry.id().equals(id)));
	}

	int widest() {
		// room for the x
		return on.stream().mapToInt(id -> Minecraft.getInstance().font.width(Timeline.text(Component.literal(id.getPath()))) + 15)
			.max().orElse(0);
	}

	boolean outdated() {
		return !built.equals(List.copyOf(on));
	}

	void build(ScrollerView rows, Timeline timeline) {
		built = List.copyOf(on);
		for (ResourceLocation id : built) {
			Label label = new Label();
			label.setText(Component.literal(id.getPath())).layout(l -> l.width(timeline.names).paddingLeft(2).paddingRight(11));
			label.textStyle(s -> s.textWrap(TextWrap.HIDE));
			label.style(s -> s.tooltips(Component.literal(id.toString()), Component.translatable("ucm.animator.along.playing")));
			label.addEventListener(UIEvents.DOUBLE_CLICK, e -> entries.stream().filter(entry -> entry.id().equals(id)).findFirst()
				.ifPresent(screen::open));
			Button remove = new Button();
			remove.noText().addPreIcon(Themes.REMOVE).setOnClick(e -> {
				flip(id);
				screen.refreshValues();
			}).setId("along_remove");
			remove.style(s -> s.tooltips(Component.translatable("ucm.animator.along.remove")));
			remove.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(1).top(0).width(10).height(10).paddingAll(0));
			label.addChild(remove);
			rows.addScrollViewChild(Timeline.line(label, new Lane(timeline, id)).setId("along_row"));
		}
	}

	List<Animation> playing(float seconds) {
		List<Animation> playing = new ArrayList<>();
		for (ResourceLocation id : on) {
			Animation animation = screen.drafts.posed(screen.drafts.clip(id).animation());
			boolean once = animation.loop() == Animation.Loop.ONCE;
			if (once && seconds > animation.length()) continue;
			playing.add(once ? animation.hold() : animation);
		}
		return playing;
	}

	private final class Lane extends UIElement {
		private final Timeline timeline;
		private final ResourceLocation id;

		Lane(Timeline timeline, ResourceLocation id) {
			this.timeline = timeline;
			this.id = id;
			setOverflowVisible(false);
			addEventListener(UIEvents.MOUSE_DOWN, e -> {
				if (e.button != 0) return;
				timeline.scrub(this, e);
				startDrag(this, null);
			});
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> timeline.scrub(this, e));
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			EditorTheme theme = EditorTheme.current();
			DrawerHelper.drawSolidRect(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight() - 1, theme.lane);
			Animation animation = screen.drafts.clip(id).animation();
			float length = animation.length(), end = screen.length();
			bar(context, 0, Math.min(length, end), theme.along);
			int faint = theme.along & 0xFFFFFF | 0x60000000;
			if (animation.loop() == Animation.Loop.LOOP && length > 0) {
				for (float from = length; from < end; from += length) bar(context, from, Math.min(from + length, end), faint);
			} else if (animation.loop() == Animation.Loop.HOLD && length < end) {
				bar(context, length, end, faint);
			}
			timeline.playhead(context, this);
		}

		private void bar(GUIContext context, float from, float to, int color) {
			int left = Math.round(timeline.x(from));
			DrawerHelper.drawSolidRect(context.graphics, left, getPositionY(), Math.max(1, Math.round(timeline.x(to)) - left - 1),
				getSizeHeight() - 1, color);
		}
	}
}
