package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.neoforge.client.anim.GeckoAnimations;
import com.alexander.ucm.neoforge.client.editor.ClientIds;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.script.IdKind;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

final class CopyPanel extends UIElement {
	private final AnimationScreen screen;
	private final Drafts drafts;
	private final Label from = text(), taken = text(), easings = text(), formulas = text(), effects = text(), timing = text(), broken = text();
	private final Button copy = new Button();
	private final Toggle replaces = new Toggle();
	private final Selector<String> state = new Dropdown<>();
	private final UIElement stateRow = new UIElement();
	private int checked;
	@Nullable
	private Dialog asking;

	CopyPanel(AnimationScreen screen, Drafts drafts) {
		this.screen = screen;
		this.drafts = drafts;
		layout(l -> l.widthPercent(100).gapAll(3).paddingBottom(4));
		copy.setText("ucm.animator.copy").setOnClick(e -> ask());
		copy.layout(l -> l.widthPercent(100));
		Themes.roll(copy);
		replaces.setText("ucm.animator.copy.replaces").setOnToggleChanged(on -> screen.changed(() -> screen.clip().replaces(on)));
		replaces.layout(l -> l.widthPercent(100));
		Themes.roll(replaces.toggleLabel);
		List<String> states = new ArrayList<>(List.of(""));
		states.addAll(ClientIds.ids(IdKind.STATE));
		state.setCandidates(states);
		state.setCandidateUIProvider(id -> new Label().setText(id == null || id.isEmpty() ? Component.translatable("ucm.animator.copy.state.always") : Component.literal(id)));
		state.setOnValueChanged(picked -> screen.changed(() -> screen.clip().state(picked.isEmpty() ? null : ResourceLocation.parse(picked))));
		Label when = new Label();
		when.setText("ucm.animator.copy.state");
		stateRow.layout(l -> l.widthPercent(100).gapAll(1)).addChildren(when, state);
		stateRow.style(s -> s.tooltips(Component.translatable("ucm.animator.copy.state.tooltip")));
		formulas.setText("ucm.animator.copy.formulas");
		effects.setText("ucm.animator.copy.effects");
		timing.setText("ucm.animator.copy.timing");
		broken.setText("ucm.animator.copy.broken");
		addChildren(from, broken, copy, replaces, stateRow, taken, timing, easings, formulas, effects);
	}

	private static Label text() {
		Label label = new Label();
		label.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		label.layout(l -> l.widthPercent(100));
		return label;
	}

	@Nullable
	private Native original() {
		return screen.entry() == null ? null : drafts.original(screen.entry().id());
	}

	boolean asksFirst() {
		if (original() == null) return false;
		if (asking == null || asking.getParent() == null) ask();
		screen.refreshValues();
		return true;
	}

	private void ask() {
		String start = EntityType.getKey(screen.mob()).getPath() + "_" + screen.clip().name().replace('/', '_');
		Component title = Component.translatable("ucm.animator.copy.title", screen.entry().slot());
		asking = Dialogs.name(screen, title, start, name -> Picker.refused(name, screen::makeCopy));
	}

	void refresh() {
		Native original = original();
		Clip clip = screen.clip();
		Animation.Original of = screen.animation().copyOf();
		boolean shown = original != null || of != null;
		setDisplay(shown);
		if (!shown) return;
		copy.setDisplay(original != null && clip != null);
		replaces.setDisplay(original == null);
		easings.setDisplay(original != null && !original.easings().isEmpty());
		if (of != null) from.style(s -> s.tooltips(Component.literal(of.file().toString())));
		// the server never knows when a replaced one plays, so it can't send their values
		boolean readsQueries = !screen.animation().replaces() && !screen.animation().customQueries().isEmpty();
		if (original != null) {
			if (clip == null) from.setText(Component.translatable("ucm.animator.native.refused", original.refused()));
			else {
				boolean recorded = drafts.originals().get(screen.entry().id()).recorded();
				from.setText(Component.translatable(recorded ? "ucm.animator.native.recorded" : "ucm.animator.native"));
			}
			easings.setText(Component.translatable("ucm.animator.copy.easings", String.join(", ", original.easings())));
		} else {
			from.setText(Component.translatable("ucm.animator.copy.of", Native.name(of)));
			replaces.setOn(screen.animation().replaces(), false);
			replaces.style(s -> s.tooltips(readsQueries ? Component.translatable("ucm.animator.copy.replaces.queries") : replacesTooltip(of)));
		}
		stateRow.setDisplay(original == null && screen.animation().replaces());
		state.setActive(screen.canEdit());
		state.setSelected(Objects.toString(screen.animation().state(), ""), false);
		ResourceLocation rival = original == null ? drafts.rival(screen.animation()) : null;
		boolean both = rival != null && screen.animation().replaces();
		replaces.setActive(!readsQueries);
		taken.setDisplay(rival != null);
		if (rival != null) taken.setText(Component.translatable(both ? "ucm.animator.copy.both" : "ucm.animator.copy.taken", rival.getPath()));
		boolean unread = of != null && !of.recorded() && ModList.get().isLoaded("geckolib") && Float.isNaN(GeckoAnimations.length(of));
		broken.setDisplay(unread);
		timing.setDisplay(original == null && !unread && isOtherLength(of));
		// edits change the clip in place, and no two clips share a stamp
		int stamp = clip == null ? 0 : clip.changed();
		if (clip != null && stamp == checked) return;
		checked = stamp;
		formulas.setDisplay(clip != null && clip.tracks().stream().anyMatch(track -> clip.hasFormula(track.bone(), track.kind())));
		effects.setDisplay(clip != null && Stream.of("sound_effects", "particle_effects", "timeline").anyMatch(clip.json()::has));
	}

	private boolean isOtherLength(Animation.Original of) {
		if (Native.loops(of) || !of.recorded() && !ModList.get().isLoaded("geckolib")) return false;
		return Math.abs((of.recorded() ? drafts.length(of) : GeckoAnimations.length(of)) - screen.animation().length()) > 0.001F;
	}

	private static Component replacesTooltip(Animation.Original of) {
		if (!of.recorded()) return Component.translatable("ucm.animator.copy.replaces.tooltip", of.file().toString());
		return Component.translatable("ucm.animator.copy.replaces.recorded", BuiltInRegistries.ENTITY_TYPE.get(of.file()).getDescription());
	}
}
