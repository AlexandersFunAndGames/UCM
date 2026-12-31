package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangException;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.LoopLength;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.MobInputs;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.FormulaWindow;
import com.alexander.ucm.neoforge.client.editor.GuideDialogs;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.script.Where;
import com.lowdragmc.lowdraglib2.gui.texture.VanillaSpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.alexander.ucm.neoforge.client.editor.Themes.roll;

final class Inspector extends UIElement {
	private static final String[] AXES = {"X", "Y", "Z"};
	private static final int NAMED = 4;
	private static final String LIKE = "like";

	private final AnimationScreen screen;
	private final Aim aim;
	private final Label title = new Label(), noHandles = new Label(), formula = new Label(), refused = new Label(), several = new Label(), steps = new Label();
	private final Map<Kind, Button> kinds = new EnumMap<>(Kind.class);
	private final NumberRow[] axes = new NumberRow[3];
	private final EasingPicker easing = new EasingPicker();
	private final Button key = new Button(), reset = new Button(), testValues = new Button();
	private final Button arc, pastePose, keyPose, fit;
	private final UIElement blade;
	private final HingePanel hinge;
	private final TextField length = new TextField();
	private final Selector<Animation.Loop> loop = new Dropdown<>();
	private final Toggle override = new Toggle();
	final PlaySwitch play;
	private final Selector<String> poseMode = new Dropdown<>();
	private final UIElement poseModeRow;
	private final float[] shown = new float[3];
	private boolean hasKey;
	private Set<String> readable = Set.of();
	private List<String> custom = List.of();
	@Nullable
	private Object refusedOn;
	private int numberStep;

	Inspector(AnimationScreen screen, Aim aim) {
		this.screen = screen;
		this.aim = aim;
		play = new PlaySwitch(screen);
		layout(l -> l.widthPercent(100).gapAll(3));
		UIElement tabs = kindTabs();
		noHandles.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		noHandles.layout(l -> l.widthPercent(100));
		roll(title).layout(l -> l.widthPercent(100));
		addChildren(title, tabs, noHandles);
		addNumberRows();
		setupMessages();
		arc = action("blade.arc", aim::arc);
		blade = row().addChildren(name("blade"), action("blade.edge", () -> aim.edge(KeyState.isShiftDown())), arc);
		pastePose = action("pose.paste", () -> screen.boneKeys.paste(screen.bone()), EditorKeys.name(EditorKeys.PASTE));
		keyPose = action("pose.key", screen::keyPose, EditorKeys.name(EditorKeys.KEY_POSE));
		hinge = new HingePanel(screen);
		poseModeRow = poseModeRow();
		fit = action("length.fit", this::fitLength);
		fit.layout(l -> l.flexGrow(0)).setId("fit_length");
		Label animation = new Label();
		animation.setText(Component.translatable("ucm.animator.whole_animation").withStyle(ChatFormatting.BOLD)).layout(l -> l.widthPercent(100).marginTop(10));
		addChildren(refused, formula, testValues, several, easingRow(), keyRow(),
			poseModeRow, blade, hinge,
			animation, animationRow(), steps, loopRow(), override, play, poseRow());
	}

	private UIElement kindTabs() {
		UIElement tabs = row();
		for (Kind kind : Kind.values()) {
			Button tab = new Button();
			tab.setText("ucm.animator." + kind.key()).setOnClick(e -> screen.kind(kind));
			tab.layout(l -> l.flex(1));
			roll(tab);
			kinds.put(kind, tab);
			tabs.addChild(tab);
		}
		return tabs;
	}

	private void addNumberRows() {
		for (int i = 0; i < 3; i++) {
			int axis = i;
			axes[i] = new NumberRow(Component.empty(), 8, -3600, 3600, (value, typed) -> {
				if (typed) screen.clip().startDrag();
				set(axis, value);
				if (typed) numberStep = screen.clip().undoAt();
			}).formulas(() -> numberStep = 0, text -> type(axis, text)).blocks(() -> blocks(axis));
			addChild(axes[i]);
		}
		axes[0].setId("axis_x");
	}

	private void setupMessages() {
		formula.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		formula.setText("ucm.animator.formula").layout(l -> l.widthPercent(100));
		formulaHelp();
		testValues.setText("ucm.animator.test_values").setOnClick(e -> screen.show(new TestValuesDialog(screen))).setId("test_values");
		testValues.style(s -> s.tooltips(Component.translatable("ucm.animator.test_values.tooltip")));
		roll(testValues);
		refused.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)
			.textColor(0xFF000000 | EditorTheme.current().errorText()).textShadow(false));
		refused.layout(l -> l.widthPercent(100));
		several.style(s -> s.tooltips(Timeline.pickingHelp()));
		several.layout(l -> l.widthPercent(100));
	}

	private UIElement easingRow() {
		easing.setCandidates(List.of(Easing.values()));
		easing.setCandidateUIProvider(Inspector::easing);
		easing.setOnValueChanged(e -> {
			if (easing.isActive()) screen.boneKeys.ease(e);
		});
		easing.style(s -> s.tooltips(Component.translatable("ucm.animator.easing.tooltip")));
		easing.layout(l -> l.flex(1)).setId("easing");
		Button help = new Button();
		help.setText("?").setOnClick(e -> GuideDialogs.easings(screen));
		help.style(s -> s.tooltips(Component.translatable("ucm.tutorial.link.easings")));
		help.layout(l -> l.width(14));
		return row().addChildren(name("easing"), easing, help);
	}

	private UIElement keyRow() {
		key.setOnClick(e -> {
			if (hasKey || screen.boneKeys.several()) screen.boneKeys.delete();
			else screen.setValue(screen.kind(), shown[0], shown[1], shown[2]);
		});
		key.setId("add_key");
		reset.setOnClick(e -> screen.boneKeys.reset());
		reset.style(s -> s.tooltips(Component.translatable("ucm.animator.key.reset.tooltip")));
		roll(key);
		roll(reset);
		// side by side cuts both off
		return new UIElement().layout(l -> l.widthPercent(100).gapAll(3)).addChildren(key, reset);
	}

	private UIElement poseModeRow() {
		poseMode.setCandidates(List.of(LIKE, "replace", "add"));
		poseMode.setCandidateUIProvider(mode -> roll(new Label()).setText("ucm.animator.pose_mode." + (mode == null ? LIKE : mode)));
		poseMode.setOnValueChanged(mode -> screen.rows.changed(() -> screen.rows.get().pose(screen.bone(), mode.equals(LIKE) ? null : mode)));
		poseMode.style(s -> s.tooltips(Component.translatable("ucm.animator.pose_mode.tooltip")));
		poseMode.layout(l -> l.widthPercent(100)).setId("pose_mode");
		return new UIElement().layout(l -> l.widthPercent(100).gapAll(2))
			.addChildren(roll(new Label()).setText("ucm.animator.pose_mode"), poseMode);
	}

	private UIElement animationRow() {
		length.setNumbersOnlyFloat(0.05F, 60).setWheelDur(3, 0.05F);
		length.setTextResponder(text -> {
			if (screen.clip() == null || text.equals(Clip.text(screen.length()))) return;
			screen.clip().startDrag();
			screen.changed(() -> screen.clip().length(Float.parseFloat(text)));
		});
		length.style(s -> s.tooltips(Component.translatable("ucm.animator.length.tooltip")));
		length.layout(l -> l.width(36));
		override.setText("ucm.animator.override").setOnToggleChanged(on -> screen.changed(() -> screen.clip().override(on)));
		override.style(s -> s.tooltips(Component.translatable("ucm.animator.override.tooltip")));
		override.layout(l -> l.widthPercent(100));
		AnimationScreen.wrap(override);
		steps.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		steps.layout(l -> l.widthPercent(100));
		return row().addChildren(name("length"), length, fit);
	}

	private void fitLength() {
		Clip clip = screen.clip();
		Rows rows = screen.rows.get();
		LoopLength.Fit found = clip.loopLength(rows == null ? List.of() : rows.rows());
		if (found.problem() != null) {
			screen.say(refusal(found));
			return;
		}
		if (screen.asksForCopy()) return;
		clip.endDrag();
		screen.changed(() -> clip.length(found.seconds()));
		screen.say(Component.translatable("ucm.animator.length.fit.done", Clip.text(screen.animation().length())));
	}

	private static Component refusal(LoopLength.Fit found) {
		String key = "ucm.animator.length.fit." + found.problem().name().toLowerCase(Locale.ROOT);
		LoopLength.Formula formula = found.formula();
		if (formula == null) return Component.translatable(key);
		return Component.translatable(key, Preview.name(formula.bone()),
			Component.translatable("ucm.animator." + formula.kind().key()), found.read());
	}

	private UIElement loopRow() {
		loop.setCandidates(List.of(Animation.Loop.values()));
		loop.setCandidateUIProvider(l -> {
			String mode = (l == null ? Animation.Loop.ONCE : l).name().toLowerCase(Locale.ROOT);
			return roll(new Label()).setText("ucm.animator.loop." + mode);
		});
		loop.setOnValueChanged(l -> {
			if (screen.clip() != null) screen.changed(() -> screen.clip().loop(l));
		});
		loop.style(s -> s.tooltips(Component.translatable("ucm.animator.loop.tooltip")));
		loop.layout(l -> l.widthPercent(100));
		return new UIElement().layout(l -> l.widthPercent(100).gapAll(2))
			.addChildren(roll(new Label()).setText("ucm.animator.loop"), loop);
	}

	private UIElement poseRow() {
		return row().layout(l -> l.gapAll(2)).addChildren(name("pose").layout(l -> l.width(37)),
			action("pose.copy", screen.boneKeys::copyPose),
			pastePose, keyPose);
	}

	private void formulaHelp() {
		List<Component> lines = Stream.of("", ".time", ".movement", ".state", ".health", ".still", ".math")
			.map(line -> Component.translatable("ucm.animator.formula.reads" + line))
			.collect(Collectors.toList());
		if (!readable.isEmpty()) {
			String names = readable.stream().map(name -> "v." + name).collect(Collectors.joining(", "));
			lines.add(1, Component.translatable("ucm.animator.formula.reads.values", names));
		}
		if (!custom.isEmpty()) {
			Object names = String.join(", ", custom.subList(0, Math.min(NAMED, custom.size())));
			if (custom.size() > NAMED) names = Component.translatable("ucm.animator.formula.reads.more", names, custom.size() - NAMED);
			lines.add(1, Component.translatable("ucm.animator.formula.reads.custom", names));
		}
		formula.style(s -> s.tooltips(lines.toArray(Component[]::new)));
	}

	private static List<String> customQueries(@Nullable Clip clip) {
		// a replacing animation can't read any
		if (clip == null || clip.animation().replaces()) return List.of();
		String namespace = clip.file().getNamespace();
		return ClientAnimations.queries().stream()
			.sorted()
			.map(id -> Molang.queryName(id, namespace))
			.filter(Objects::nonNull)
			.map(name -> "q." + name)
			.toList();
	}

	private static UIElement row() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
	}

	static UIElement easing(@Nullable Easing easing) {
		if (easing == null) return roll(new Label()).setText("ucm.animator.easing.mixed");
		UIElement icon = new UIElement().layout(l -> l.width(7).height(7)).style(s -> s.backgroundTexture(VanillaSpriteTexture.of(KeyIcon.of(easing).sprite)));
		return row().addChildren(icon, roll(new Label()).setText(KeyIcon.label(easing)).layout(l -> l.flex(1)));
	}

	private static UIElement name(String key) {
		return roll(new Label()).setText("ucm.animator." + key).layout(l -> l.width(36));
	}

	private static Button action(String name, Runnable action, Object... keys) {
		Button button = new Button();
		button.setText("ucm.animator." + name).setOnClick(e -> action.run());
		button.style(s -> s.tooltips(Component.translatable("ucm.animator." + name + ".tooltip", keys)));
		roll(button);
		button.text.layout(l -> l.marginHorizontal(0));
		// flex() ignores flexBasis
		float wide = Minecraft.getInstance().font.width(button.text.getText()) + 6;
		button.layout(l -> l.flexGrow(1).flexShrink(1).flexBasis(wide));
		return button;
	}

	private void set(int axis, float value) {
		if (!screen.hinges.moves(screen.bone(), new Clip.Track(screen.bone(), screen.kind()))) {
			screen.type(axis, Clip.text(value));
			return;
		}
		float[] values = shown.clone();
		values[axis] = value;
		screen.setValue(screen.kind(), values[0], values[1], values[2]);
	}

	private void type(int axis, String text) {
		Clip clip = screen.clip();
		if (clip == null) return;
		clip.endDrag();
		// typing 30*q already applied the 30, undo that first
		if (clip.undoAt() == numberStep) clip.undo();
		numberStep = 0;
		String why = screen.type(axis, text);
		// endDrag closed the step of a drag started by clicking out
		if (screen.press.isDown()) clip.startDrag();
		refused(why);
	}

	private void refused(@Nullable String why) {
		refusedOn = why == null ? null : playheadKey();
		if (why != null) refused.setText(Component.translatable("ucm.animator.formula.refused", why));
		refresh();
	}

	private void blocks(int axis) {
		if (screen.asksForCopy()) return;
		// a running playhead would leave the key it opened for
		screen.editing();
		refresh();
		Clip clip = screen.clip();
		Object opened = playheadKey();
		Molang formula;
		// a loaded file can hold a broken one
		try {
			formula = Molang.compile(axes[axis].text(), new Where(clip.file(), "value"));
		} catch (MolangException e) {
			refused(e.reason());
			return;
		}
		Component title = Component.translatable("ucm.animator.formula.blocks.title",
			Component.translatable("ucm.animator." + screen.kind().key()), AXES[axis]);
		screen.show(new FormulaWindow(title, clip.file(), formula, clip.animation().replaces(), readable, text -> {
			if (screen.clip() != clip || !playheadKey().equals(opened)) return false;
			axes[axis].enter(text);
			return true;
		}));
	}

	void commit() {
		for (NumberRow row : axes) row.commit();
	}

	void forgetRefused() {
		refusedOn = null;
		refused.setDisplay(false);
	}

	private Object playheadKey() {
		return List.of(screen.bone(), screen.kind(), screen.time());
	}

	void refresh() {
		Kind kind = screen.kind();
		Clip clip = screen.clip();
		boolean editable = screen.canEdit() && !screen.bone().isEmpty();
		title.setText((screen.bone().isEmpty() ? Component.translatable("ucm.animator.bone.none") : Preview.name(screen.bone())).copy().withStyle(ChatFormatting.BOLD));
		Preview preview = screen.preview();
		noHandles.setText(preview.isPosed() ? "ucm.animator.no_handles.bone" : "ucm.animator.no_handles");
		noHandles.setDisplay(screen.mob() != null && preview.bones().contains(screen.bone()) && preview.posed(screen.bone()) == null);
		kinds.forEach((k, tab) -> Themes.mark(tab, k == kind));
		hasKey = clip != null && !Float.isNaN(clip.keyAt(screen.bone(), kind, screen.time()));
		float[] values = clip == null ? new float[3] : clip.value(screen.bone(), kind, screen.time());
		String[] formulas = clip == null ? new String[3] : clip.formulas(screen.bone(), kind, screen.time());
		float range = kind == Kind.ROTATION ? 180 : kind == Kind.POSITION ? 16 : 4;
		for (int i = 0; i < 3; i++) {
			shown[i] = values[i];
			axes[i].name(Component.literal(AXES[i]).withColor(EditorTheme.current().axis(i)));
			axes[i].formula(formulas[i]);
			axes[i].show(values[i], kind == Kind.SCALE ? 0 : -range, range, kind == Kind.ROTATION ? 0.5F : 0.05F, editable);
		}
		formula.setDisplay(clip != null && !screen.bone().isEmpty());
		testValues.setDisplay(clip != null);
		Set<String> named = screen.rows.get() == null ? Set.of() : screen.rows.get().defaults().keySet();
		List<String> queries = customQueries(clip);
		if (!named.equals(readable) || !queries.equals(custom)) {
			readable = named;
			custom = queries;
			formulaHelp();
		}
		refused.setDisplay(playheadKey().equals(refusedOn));
		BoneKeys keys = screen.boneKeys;
		boolean multi = keys.several();
		boolean leftOut = hasKey && keys.picked().isEmpty();
		several.setDisplay(multi);
		several.setText(Component.translatable("ucm.animator.keys.picked", keys.picked().size()));
		List<Clip.Key> eased = keys.eased();
		easing.setActive(screen.canEdit() && (multi || hasKey) && !eased.isEmpty());
		easing.setSelected(keys.easing(eased), false);
		key.setText(multi ? "ucm.animator.keys.delete" : hasKey ? "ucm.animator.key.delete" : "ucm.animator.key.add");
		key.setActive(screen.canEdit() && multi || editable && !leftOut);
		reset.setText(multi ? "ucm.animator.keys.reset" : "ucm.animator.key.reset");
		reset.setActive(screen.canEdit() && multi || hasKey && editable && !leftOut);
		poseModeRow.setDisplay(clip != null && screen.animation().copyOf() == null && !screen.bone().isEmpty());
		poseMode.setActive(screen.canEdit() && screen.rows.get() != null);
		Boolean replaced = screen.animation().poses().get(screen.bone());
		poseMode.setSelected(replaced == null ? LIKE : replaced ? "replace" : "add", false);
		hinge.refresh();
		blade.setDisplay(aim.isOn());
		if (aim.isOn()) {
			String problem = aim.arcProblem();
			arc.setActive(problem == null).style(s -> s.tooltips(Component.translatable("ucm.animator.blade.arc." + (problem == null ? "tooltip" : problem))));
		}
		pastePose.setActive(screen.canEdit() && !screen.boneKeys.copiedRow());
		keyPose.setActive(screen.canEdit());
		length.setActive(screen.canEdit());
		fit.setDisplay(clip != null && clip.hasFormulas());
		fit.setActive(screen.canEdit());
		loop.setActive(screen.canEdit());
		override.setActive(screen.canEdit());
		loop.setSelected(screen.animation().loop(), false);
		override.setDisplay(clip != null && screen.animation().copyOf() == null);
		override.setOn(screen.animation().override(), false);
		Animation animation = screen.animation();
		boolean walks = animation.replaces() && animation.copyOf().recorded() && animation.copyOf().animation().equals(MobInputs.WALK);
		steps.setDisplay(walks);
		// limb swing goes up 20 for a second of length and about 4 for a block walked
		if (walks) steps.setText(Component.translatable("ucm.animator.length.walk", Clip.number(animation.length() * 5, 1).getAsString()));
		if (!length.isFocused()) length.setText(Clip.text(screen.animation().length()), false);
	}
}
