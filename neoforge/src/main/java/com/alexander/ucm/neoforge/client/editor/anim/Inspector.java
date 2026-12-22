package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class Inspector extends UIElement {
	private static final String[] AXES = {"X", "Y", "Z"};

	private final AnimationScreen screen;
	private final Aim aim;
	private final Label title = new Label(), noHandles = new Label(), formula = new Label();
	private final Map<Kind, Button> kinds = new EnumMap<>(Kind.class);
	private final NumberRow[] axes = new NumberRow[3];
	private final Selector<Easing> easing = new Selector<>();
	private final Button key = new Button();
	private final Button arc;
	private final UIElement blade;
	private final TextField length = new TextField();
	private final Selector<Animation.Loop> loop = new Selector<>();
	private final float[] shown = new float[3];
	private boolean hasKey;

	Inspector(AnimationScreen screen, Aim aim) {
		this.screen = screen;
		this.aim = aim;
		layout(l -> l.widthPercent(100).gapAll(3));
		UIElement tabs = row();
		for (Kind kind : Kind.values()) {
			Button tab = new Button();
			tab.setText("ucm.animator." + kind.key()).setOnClick(e -> screen.kind(kind));
			tab.layout(l -> l.flex(1));
			kinds.put(kind, tab);
			tabs.addChild(tab);
		}
		noHandles.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		noHandles.layout(l -> l.widthPercent(100));
		addChildren(title, tabs, noHandles);
		for (int i = 0; i < 3; i++) {
			int axis = i;
			axes[i] = new NumberRow(Component.empty(), 8, -3600, 3600, (value, typed) -> {
				if (typed) screen.clip().startDrag();
				set(axis, value);
			});
			addChild(axes[i]);
		}
		formula.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		formula.setText("ucm.animator.formula").layout(l -> l.widthPercent(100));
		easing.setCandidates(List.of(Easing.values()));
		easing.setCandidateUIProvider(e -> new Label().setText(Component.literal(Clip.name(e == null ? Easing.LINEAR : e))));
		easing.setOnValueChanged(e -> {
			if (hasKey) screen.changed(() -> screen.clip().easing(screen.bone(), screen.kind(), screen.time(), e));
		});
		easing.style(s -> s.tooltips(Component.translatable("ucm.animator.easing.tooltip")));
		easing.layout(l -> l.flex(1));
		key.setOnClick(e -> {
			if (hasKey) screen.deleteKey();
			else screen.setValue(screen.kind(), shown[0], shown[1], shown[2]);
		});
		key.layout(l -> l.widthPercent(100));

		length.setNumbersOnlyFloat(0.05F, 60).setWheelDur(3, 0.05F);
		length.setTextResponder(text -> {
			if (screen.clip() == null || text.equals(Clip.text(screen.length()))) return;
			screen.clip().startDrag();
			screen.changed(() -> screen.clip().length(Float.parseFloat(text)));
		});
		length.layout(l -> l.width(36));
		loop.setCandidates(List.of(Animation.Loop.values()));
		loop.setCandidateUIProvider(l -> new Label().setText("ucm.animator.loop." + (l == null ? Animation.Loop.ONCE : l).name().toLowerCase(Locale.ROOT)));
		loop.setOnValueChanged(l -> {
			if (screen.clip() != null) screen.changed(() -> screen.clip().loop(l));
		});
		loop.style(s -> s.tooltips(Component.translatable("ucm.animator.loop.tooltip")));
		loop.layout(l -> l.flex(1));
		arc = blade("arc", aim::arc);
		blade = row().addChildren(name("blade"), blade("edge", () -> aim.edge(Screen.hasShiftDown())), arc);
		addChildren(formula, row().addChildren(name("easing"), easing), key,
			row().addChildren(name("pose"), pose("copy", "Ctrl+C", screen::copyPose), pose("paste", "Ctrl+V", screen::pastePose), pose("key", "K", screen::keyPose)),
			blade,
			row().addChildren(name("length"), length, loop));
	}

	private static UIElement row() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
	}

	private static UIElement name(String key) {
		return new Label().setText("ucm.animator." + key).layout(l -> l.width(36));
	}

	private static UIElement pose(String name, String shortcut, Runnable action) {
		Button button = new Button();
		button.setText("ucm.animator.pose." + name).setOnClick(e -> action.run());
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.pose." + name + ".tooltip", shortcut)));
		return button.layout(l -> l.flex(1));
	}

	private static Button blade(String name, Runnable action) {
		Button button = new Button();
		button.setText("ucm.animator.blade." + name).setOnClick(e -> action.run());
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.blade." + name + ".tooltip")));
		button.layout(l -> l.flex(1));
		return button;
	}

	private void set(int axis, float value) {
		float[] values = shown.clone();
		values[axis] = value;
		screen.setValue(screen.kind(), values[0], values[1], values[2]);
	}

	void refresh() {
		Kind kind = screen.kind();
		Clip clip = screen.clip();
		boolean editable = screen.canEdit();
		title.setText(Preview.name(screen.bone()));
		Preview preview = screen.preview();
		noHandles.setText(preview.isPosed() ? "ucm.animator.no_handles.bone" : "ucm.animator.no_handles");
		noHandles.setDisplay(screen.mob() != null && preview.bones().contains(screen.bone()) && preview.posed(screen.bone()) == null);
		kinds.forEach((k, tab) -> Themes.mark(tab, k == kind));
		hasKey = clip != null && !Float.isNaN(clip.keyAt(screen.bone(), kind, screen.time()));
		float[] values = clip == null ? new float[3] : clip.value(screen.bone(), kind, screen.time());
		float range = kind == Kind.ROTATION ? 180 : kind == Kind.POSITION ? 16 : 4;
		for (int i = 0; i < 3; i++) {
			shown[i] = values[i];
			axes[i].name(Component.literal(AXES[i]).withColor(EditorTheme.current().axis(i)));
			axes[i].show(values[i], kind == Kind.SCALE ? 0 : -range, range, kind == Kind.ROTATION ? 0.5F : 0.05F, editable);
		}
		formula.setDisplay(clip != null && !editable);
		easing.setActive(hasKey && editable && clip.times(screen.bone(), kind).getFirst() < screen.time());
		easing.setSelected(hasKey ? clip.easing(screen.bone(), kind, screen.time()) : Easing.LINEAR, false);
		key.setText(hasKey ? "ucm.animator.key.delete" : "ucm.animator.key.add");
		key.setActive(editable);
		blade.setDisplay(aim.isOn());
		if (aim.isOn()) {
			String problem = aim.arcProblem();
			arc.setActive(problem == null).style(s -> s.tooltips(Component.translatable("ucm.animator.blade.arc." + (problem == null ? "tooltip" : problem))));
		}
		loop.setSelected(screen.animation().loop(), false);
		if (!length.isFocused()) length.setText(Clip.text(screen.animation().length()), false);
	}
}
