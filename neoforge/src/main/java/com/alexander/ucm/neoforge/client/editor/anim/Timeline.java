package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Clip;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

final class Timeline extends UIElement {
	private static final ResourceLocation KEY = Constants.id("editor/keyframe"), SELECTED = Constants.id("editor/keyframe_selected"), LOCKED = Constants.id("editor/keyframe_locked");
	private static final int NAMES = 64, ROW = 11;
	private static final float SNAP = 0.025F;
	private static final int INSET = 5;

	private final AnimationScreen screen;
	private final ScrollerView rows = new ScrollerView();
	private final Phases phases = new Phases();
	@Nullable
	private Lane first;
	private float left, width = 1;

	Timeline(AnimationScreen screen) {
		this.screen = screen;
		rows.layout(l -> l.flex(1).widthPercent(100));
		rows.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		rows.viewPort.layout(l -> l.paddingAll(0));
		addChildren(new Ruler(), phases, rows);
	}

	void rebuild() {
		rows.clearAllScrollViewChildren();
		first = null;
		phases.setDisplay(!screen.bands().isEmpty());
		if (screen.clip() == null) return;
		row(null, null);
		for (String bone : PreviewPlayer.BONES) {
			row(bone, null);
			if (!bone.equals(screen.bone())) continue;
			for (Kind kind : Kind.values()) row(bone, kind);
		}
	}

	private void row(@Nullable String bone, @Nullable Kind kind) {
		Component name = Component.translatable(bone == null ? "ucm.animator.all" : kind == null ? "ucm.animator.bone." + bone : "ucm.animator." + kind.key());
		Label label = new Label();
		label.setText(kind == null && screen.bone().equals(bone) ? name.copy().withStyle(s -> s.withColor(0xFACE48)) : name);
		label.layout(l -> l.width(NAMES).paddingLeft(kind == null ? 2 : 10));
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (bone != null) screen.select(bone);
			if (kind != null) screen.kind(kind);
		});
		Lane lane = new Lane(bone, kind);
		if (first == null) first = lane;
		lane.layout(l -> l.flex(1).height(ROW));
		rows.addScrollViewChild(new UIElement().layout(l -> l.widthPercent(100).height(ROW).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER)).addChildren(label, lane));
	}

	private float x(float time) {
		measure();
		return left + time / screen.length() * width;
	}

	private void measure() {
		if (first == null || first.getContentWidth() <= 0) return;
		left = first.getContentX() + INSET;
		width = first.getContentWidth() - INSET * 2;
	}

	private float time(float x, boolean fine) {
		measure();
		float time = Mth.clamp((x - left) / width, 0, 1) * screen.length();
		return snap(time, fine ? 0.001F : SNAP);
	}

	static float snap(float time, float step) {
		return Math.round(time / step) * step;
	}

	private void playhead(GUIContext context, UIElement in) {
		DrawerHelper.drawSolidRect(context.graphics, Math.round(x(screen.time())), in.getPositionY(), 1, in.getSizeHeight(), 0xFFE05050);
	}

	private void scrub(UIElement element, UIEvent event) {
		screen.scrub(time(element.getLocalMouse(event.x, event.y).x, event.isShiftDown()));
	}

	private final class Ruler extends UIElement {
		Ruler() {
			layout(l -> l.widthPercent(100).height(10));
			addEventListener(UIEvents.MOUSE_DOWN, e -> {
				if (e.button != 0 || first == null) return;
				scrub(this, e);
				startDrag(this, null);
			});
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> scrub(this, e));
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			if (first == null) return;
			GuiGraphics graphics = context.graphics;
			Font font = context.mc.font;
			float step = 0.05F;
			while (x(step) - x(0) < 24) step *= step < 0.1F || step > 0.4F ? 2 : 2.5F;
			for (int i = 0; i * step <= screen.length() + 0.001F; i++) {
				int x = Math.round(x(i * step));
				String text = Clip.text(i * step);
				graphics.drawString(font, text, Math.min(x - font.width(text) / 2, (int) (getPositionX() + getSizeWidth()) - font.width(text)), (int) getPositionY() + 1, 0xFF404040, false);
			}
			playhead(context, this);
		}
	}

	private final class Phases extends UIElement {
		Phases() {
			layout(l -> l.widthPercent(100).height(10));
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			if (first == null) return;
			Font font = context.mc.font;
			for (AnimationScreen.Band band : screen.bands()) {
				if (band.from() >= screen.length()) break;
				int from = Math.round(x(band.from())), to = Math.round(x(Math.min(band.to(), screen.length())));
				DrawerHelper.drawSolidRect(context.graphics, from, getPositionY(), to - from - 1, getSizeHeight() - 1, band.hit() ? 0xFFC8553D : 0xFF6F7F93);
				if (font.width(band.name()) < to - from - 4) context.graphics.drawString(font, band.name(), from + 2, (int) getPositionY() + 1, 0xFFFFFFFF, false);
			}
			playhead(context, this);
		}
	}

	private final class Lane extends UIElement {
		@Nullable
		private final String bone;
		@Nullable
		private final Kind kind;

		private record Dragged(List<Clip.Track> tracks, float[] time) {
		}

		Lane(@Nullable String bone, @Nullable Kind kind) {
			this.bone = bone;
			this.kind = kind;
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
		}

		private void pressed(UIEvent event) {
			float key = keyNear(getLocalMouse(event.x, event.y).x);
			if (event.button == 1 && !Float.isNaN(key)) screen.deleteKeys(at(key), key);
			if (event.button != 0) return;
			if (Float.isNaN(key)) {
				scrub(this, event);
				startDrag(this, null);
			} else {
				screen.scrub(key);
				startDrag(new Dragged(at(key), new float[] {key}), null);
			}
			if (kind != null) screen.kind(kind);
			if (bone != null) screen.select(bone);
		}

		private void dragged(UIEvent event) {
			if (!(event.dragHandler.getDraggingObject() instanceof Dragged drag)) {
				scrub(this, event);
				return;
			}
			if (Math.abs(event.x - event.dragStartX) < 3 && drag.time[0] == screen.time()) return;
			float to = time(getLocalMouse(event.x, event.y).x, event.isShiftDown());
			if (screen.moveKeys(drag.tracks, drag.time[0], to)) drag.time[0] = to;
		}

		private float keyNear(float mouse) {
			float best = Float.NaN, distance = 5;
			for (float key : times()) {
				if (Math.abs(x(key) - mouse) >= distance) continue;
				distance = Math.abs(x(key) - mouse);
				best = key;
			}
			return best;
		}

		private Stream<Clip.Track> tracks() {
			return screen.clip().tracks().stream().filter(track -> (bone == null || track.bone().equals(bone)) && (kind == null || track.kind() == kind));
		}

		private List<Clip.Track> at(float key) {
			return tracks().filter(track -> screen.clip().editable(track.bone(), track.kind()) && !Float.isNaN(screen.clip().keyAt(track.bone(), track.kind(), key))).toList();
		}

		private TreeSet<Float> times() {
			TreeSet<Float> times = new TreeSet<>();
			tracks().forEach(track -> times.addAll(screen.clip().times(track.bone(), track.kind())));
			return times;
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			boolean picked = screen.bone().equals(bone) && (kind == null || kind == screen.kind());
			DrawerHelper.drawSolidRect(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight() - 1, picked ? 0x40FFFFFF : 0x30000000);
			if (screen.clip() == null) return;
			playhead(context, this);
			for (float key : times()) {
				boolean at = picked && Math.abs(key - screen.time()) < 0.0005F;
				boolean locked = kind != null && !screen.clip().editable(bone, kind);
				context.graphics.blitSprite(locked ? LOCKED : at ? SELECTED : KEY, Math.round(x(key)) - 3, (int) getPositionY() + 1, 7, 7);
			}
		}
	}
}
