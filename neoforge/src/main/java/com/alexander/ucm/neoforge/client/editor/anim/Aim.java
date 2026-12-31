package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.BladeAim;
import com.alexander.ucm.editor.anim.BladeAim.Turn;
import com.alexander.ucm.editor.anim.BladeKeys;
import com.alexander.ucm.editor.anim.BladeKeys.Stretch;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.math.Ray;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import org.joml.Intersectionf;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;
import java.util.stream.Stream;

final class Aim extends MoveHandle {
	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private boolean on, formula;
	@Nullable
	private Turn held;
	private BladeKeys heldKeys;

	Aim(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
	}

	private boolean canShow() {
		ItemStack item = player.getItemInHand(hand());
		return screen.mob() == null && !screen.inFirstPerson() && !item.isEmpty() && !(item.getItem() instanceof BlockItem);
	}

	void flip() {
		on = !on;
		screen.refreshValues();
	}

	void refresh(Button button) {
		Clip clip = screen.clip();
		formula = clip != null && Stream.of(arm(), item())
			.anyMatch(bone -> clip.hasFormula(bone, Kind.ROTATION) || clip.hasFormula(bone, Kind.POSITION));
		Themes.mark(button, on && !formula);
		button.setActive(!formula && screen.canEdit()).setDisplay(canShow());
		button.getChildren().getFirst().style(s -> s.color(button.isActive() ? -1 : 0x60FFFFFF));
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.blade"),
			Component.translatable(formula ? "ucm.animator.blade.formula" : "ucm.animator.blade.tooltip")));
	}

	boolean isOn() {
		return on && !formula && canShow() && screen.canEdit() && player.isPosed();
	}

	void release() {
		held = null;
	}

	@Override
	public Vector3f position() {
		return tip(screen.time());
	}

	@Override
	public void position(Vector3f to) {
		if (held == null && to.distance(position()) < 0.01F) return;
		screen.editing();
		float time = screen.time();
		if (held == null) {
			heldKeys = keys();
			held = heldKeys.turn(time);
		}
		Turn solved = BladeAim.solve(player.posed(arm()).parent(), shoulder(time), grip(time), blade(), held, to);
		change(() -> heldKeys.turn(time, solved));
	}

	void edge(boolean every) {
		screen.editing();
		screen.poseAlone(screen.time());
		Matrix4f gripped = BladeSampler.gripped(player, player.getItemInHand(hand()), right());
		Vector3f edge = gripped.transformDirection(new Vector3f(1, -1, 0)).mul(player.posed(item()).scale());
		change(() -> keys().edge(every ? keys().times() : List.of(screen.time()), blade(), edge, this::travel));
	}

	private Vector3f travel(float time) {
		Vector3f before = tip(Math.max(time - 0.01F, 0)), after = tip(Math.min(time + 0.01F, screen.length()));
		return hand(time).invert().transformDirection(after.sub(before));
	}

	@Nullable
	String arcProblem() {
		Stretch stretch = keys().stretch(screen.time());
		if (stretch == null) return "none";
		return keys().canArc(stretch) ? null : "too_far";
	}

	void arc() {
		screen.editing();
		screen.poseAlone(screen.time());
		if (arcProblem() == null) change(() -> keys().arc(keys().stretch(screen.time())));
	}

	void drawKeys(VertexConsumer lines) {
		Vector3f offset = playerOffset();
		for (PreviewPlayer.Moment key : player.keys(hand())) {
			boolean current = Math.abs(key.time() - screen.time()) < Clip.SAME_TIME;
			Vector3f at = scene(key).add(offset);
			LevelRenderer.renderLineBox(new PoseStack(), lines, at.x - 0.04, at.y - 0.04, at.z - 0.04, at.x + 0.04, at.y + 0.04, at.z + 0.04,
				1, current ? 0.8F : 1, current ? 0.3F : 1, 1);
		}
	}

	private Vector3f playerOffset() {
		return ThirdPersonView.ahead(screen.pose(false).spot());
	}

	private Vector3f scene(PreviewPlayer.Moment key) {
		return key.blade().tip().add(0, player.getEyeHeight(), 0).toVector3f();
	}

	@Nullable
	Float key(Ray ray) {
		Vector3f along = new Vector3f(ray.endPos()).sub(ray.startPos());
		Vector3f offset = playerOffset();
		Vector2f hit = new Vector2f();
		float distance = Float.MAX_VALUE;
		Float closest = null;
		for (PreviewPlayer.Moment key : player.keys(hand())) {
			Vector3f at = scene(key).add(offset);
			Vector3f min = new Vector3f(at).sub(0.06F, 0.06F, 0.06F), max = new Vector3f(at).add(0.06F, 0.06F, 0.06F);
			if (Intersectionf.intersectRayAab(new Vector3f(ray.startPos()), along, min, max, hit) && hit.x < distance) {
				distance = hit.x;
				closest = key.time();
			}
		}
		return closest;
	}

	private BladeKeys keys() {
		return new BladeKeys(screen.clip(), arm(), item(), player.posed(arm()).restRotation(), player.posed(item()).restRotation());
	}

	InteractionHand hand() {
		return Hits.hand(player, InteractionHand.MAIN_HAND);
	}

	private boolean right() {
		return player.right(hand());
	}

	private String arm() {
		return right() ? "right_arm" : "left_arm";
	}

	private String item() {
		return right() ? "right_item" : "left_item";
	}

	private Vector3f blade() {
		return BladeSampler.gripped(player, player.getItemInHand(hand()), right()).transformPosition(new Vector3f(0.5F, 0.5F, 0)).mul(player.posed(item()).scale());
	}

	private Vector3f tip(float time) {
		return hand(time).rotate(keys().turn(time).item()).transformPosition(blade());
	}

	private Matrix4f hand(float time) {
		return new Matrix4f(player.posed(arm()).parent()).translate(shoulder(time)).rotate(keys().turn(time).arm()).mul(grip(time));
	}

	private Vector3f shoulder(float time) {
		return moved(arm(), time).add(player.posed(arm()).restPosition()).add(player.slim(arm()), 0, 0).div(16);
	}

	private Matrix4f grip(float time) {
		return new Matrix4f().scale(player.posed(arm()).scale())
			.translate(right() ? -1 / 16F : 1 / 16F, 0.625F, -0.125F)
			.translate(moved(item(), time).div(16));
	}

	private Vector3f moved(String bone, float time) {
		return new Vector3f(screen.clip().value(bone, Kind.POSITION, time)).mul(Kind.POSITION.factor(0), Kind.POSITION.factor(1), Kind.POSITION.factor(2));
	}

	private void change(Runnable edit) {
		screen.changed(() -> screen.clip().grouped(edit));
	}
}
