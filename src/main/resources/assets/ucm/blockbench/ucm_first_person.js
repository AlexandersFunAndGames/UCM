(function () {
	// 1.62 blocks in the player's 0.9375 scale
	const EYES = 27.632;
	const ITEMS = ['right_item', 'left_item'];
	let toggle;
	let before;

	function held(node) {
		for (let group = node.parent; group instanceof Group; group = group.parent) {
			if (ITEMS.includes(group.name)) return true;
		}
		return false;
	}

	// blockbench shows parts again on its own, so this runs every frame
	function hideBody() {
		for (const element of Outliner.elements) {
			const mesh = element.mesh;
			if (!mesh || !mesh.visible || held(element)) continue;
			mesh.visible = false;
			before.hidden.add(mesh);
		}
	}

	function enter() {
		const preview = Preview.selected;
		before = {
			project: Project,
			preview,
			hidden: new Set(),
			view: {
				projection: preview.isOrtho ? 'orthographic' : 'perspective',
				position: preview.camera.position.toArray(),
				target: preview.controls.target.toArray(),
				locked_angle: preview.angle,
				fov: preview.camPers.fov
			},
			zoom: preview.camera.zoom
		};
		preview.loadAnglePreset({projection: 'perspective', position: [0, EYES, 0], target: [0, EYES, -16], fov: 70});
		preview.controls.enabled = false;
		Blockbench.on('render_frame', hideBody);
	}

	function leave() {
		if (!before) return;
		const {project, preview, hidden, view, zoom} = before;
		before = null;
		Blockbench.removeListener('render_frame', hideBody);
		hidden.forEach(mesh => mesh.visible = true);
		preview.controls.enabled = true;
		preview.loadAnglePreset(view);
		preview.camera.zoom = zoom;
		preview.camera.updateProjectionMatrix();
		// on a tab switch blockbench already remembered the eye camera for this project
		const saved = project.previews[preview.id];
		if (saved) Object.assign(saved, {position: view.position, target: view.target, orthographic: preview.isOrtho, zoom, angle: view.locked_angle});
		if (Project === project) Canvas.updateVisibility();
	}

	function reset() {
		if (before) toggle.set(false);
		leave();
	}

	Plugin.register('ucm_first_person', {
		title: 'UCM First Person',
		author: 'TysonTheEmber',
		icon: 'visibility',
		description: 'Shows UCM attack animations through the eyes of the player.',
		version: '1.0.0',
		variant: 'both',
		onload() {
			toggle = new Toggle('ucm_first_person', {
				name: 'UCM First Person',
				description: 'Look through the eyes of the player, only held items are visible',
				icon: 'visibility',
				category: 'view',
				condition: () => Project && Group.all.some(group => ITEMS.includes(group.name)),
				onChange: on => on ? enter() : leave()
			});
			MenuBar.addAction(toggle, 'view');
			Blockbench.on('unselect_project', reset);
		},
		onunload() {
			reset();
			Blockbench.removeListener('unselect_project', reset);
			toggle.delete();
		}
	});
})();
