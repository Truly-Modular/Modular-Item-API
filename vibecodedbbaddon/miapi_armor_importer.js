
(function () {
	'use strict';

	const PLUGIN_ID = 'miapi_armor_importer';
	const VERSION = '1.4.0';

	const BONE_PIVOTS = {
		head: [0, 24, 0],
		hat: [0, 24, 0],
		body: [0, 24, 0],
		left_arm: [5, 22, 0],
		right_arm: [-5, 22, 0],
		left_leg: [1.9, 12, 0],
		right_leg: [-1.9, 12, 0],
		left_wing: [5, 22, 2],
		right_wing: [-5, 22, 2]
	};

	let importAction;

	function message(text) {
		Blockbench.showQuickMessage(text);
	}

	function fail(title, error) {
		Blockbench.showMessageBox({
			title,
			message: error.message || String(error),
			buttons: ['OK']
		});
	}

	function finite(value, fallback) {
		const n = Number(value);
		return Number.isFinite(n) ? n : fallback;
	}

	function vectorFromForm(form, prefix, fallback) {
		return ['x', 'y', 'z'].map(axis =>
			finite(form[prefix + '_' + axis], fallback)
		);
	}

	// Validate Minecraft Java model JSON.
	function validateModel(model) {
		if (!model || typeof model !== 'object' || Array.isArray(model)) {
			throw new Error('Invalid model JSON.');
		}

		if (!Array.isArray(model.elements) || !model.elements.length) {
			throw new Error('The model contains no elements.');
		}

		model.elements.forEach((element, index) => {
			if (
				!element ||
				!Array.isArray(element.from) ||
				!Array.isArray(element.to) ||
				element.from.length !== 3 ||
				element.to.length !== 3
			) {
				throw new Error(
					'Invalid coordinates in element ' + (index + 1)
				);
			}

			if (
				!element.from.every(Number.isFinite) ||
				!element.to.every(Number.isFinite)
			) {
				throw new Error(
					'Invalid coordinates in element ' + (index + 1)
				);
			}
		});
	}

	// Reset the actual Minecraft Player preview model.
	// This prevents saved preview offsets and rotations
	// from moving the player away from the imported armor.
	function resetPlayerTransform(player) {
		try {
			if (!player) return false;

			// Reset stored preview transform data.
			if (player.build_data) {
				player.build_data.position = [0, 0, 0];
				player.build_data.rotation = [0, 0, 0];
				player.build_data.scale = [1, 1, 1];
			}

			// Reset actual Three.js object transform.
			const object = player.model_3d;

			if (!object) {
				return false;
			}

			if (object.position) {
				object.position.set(0, 0, 0);
			}

			if (object.rotation) {
				object.rotation.set(0, 0, 0);
			}

			if (object.scale) {
				object.scale.set(1, 1, 1);
			}

			if (typeof object.updateMatrix === 'function') {
				object.updateMatrix();
			}

			if (typeof object.updateMatrixWorld === 'function') {
				object.updateMatrixWorld(true);
			}

			return true;

		} catch (error) {
			console.warn('[MIAPI] Player transform reset:', error);
			return false;
		}
	}

	// Enable the native player preview.
	// Do not create duplicate player geometry.
	function enableNativePlayerPreview() {
		try {
			if (
				typeof PreviewModel === 'undefined' ||
				!PreviewModel.models
			) {
				return false;
			}

			const models = Object.values(PreviewModel.models);

			const player = models.find(model => {
				const id = String(model.id || '').toLowerCase();
				const name = String(model.name || '').toLowerCase();

				return id.includes('player') ||
					name.includes('player');
			});

			if (!player) {
				return false;
			}

			// Enable the player.
			if (typeof player.enable === 'function') {
				player.enable();
			} else {
				player.enabled = true;
			}

			// Update the model before resetting its transform.
			if (typeof player.update === 'function') {
				player.update();
			}

			// Reset the model's own position and rotation.
			const reset = resetPlayerTransform(player);

			if (
				typeof PreviewScene !== 'undefined' &&
				typeof PreviewScene.updateVisibility === 'function'
			) {
				PreviewScene.updateVisibility();
			}

			// Refresh all existing 3D viewports.
			if (
				typeof Preview !== 'undefined' &&
				Array.isArray(Preview.all)
			) {
				Preview.all.forEach(preview => {
					if (typeof preview.render === 'function') {
						preview.render();
					}
				});
			}

			return reset;

		} catch (error) {
			console.warn('[MIAPI] Player preview:', error);
			return false;
		}
	}

	// Resolve model texture references against loaded textures.
	function textureForFace(model, face) {
		if (
			!face ||
			!face.texture ||
			typeof Texture === 'undefined' ||
			!Array.isArray(Texture.all)
		) {
			return null;
		}

		let key = String(face.texture);

		if (key.startsWith('#')) {
			key = key.slice(1);
		}

		const resource = model.textures?.[key];

		if (!resource || typeof resource !== 'string') {
			return null;
		}

		const normalized = resource.toLowerCase()
			.replace(/\\/g, '/')
			.replace(/\.png$/, '');

		const texture = Texture.all.find(item => {
			const candidates = [
				item.name,
				item.path,
				item.namespace,
				item.id
			]
				.filter(value => typeof value === 'string')
				.map(value =>
					value.toLowerCase()
						.replace(/\\/g, '/')
						.replace(/\.png$/, '')
				);

			return candidates.some(value =>
				value === normalized ||
				value.endsWith('/' + normalized) ||
				normalized.endsWith('/' + value)
			);
		});

		return texture ? texture.uuid : null;
	}

	// Convert Minecraft model faces to Blockbench faces.
	function makeFaces(model, element) {
		const faces = {};

		[
			'north',
			'south',
			'east',
			'west',
			'up',
			'down'
		].forEach(direction => {
			const source = element.faces?.[direction];

			if (!source) {
				faces[direction] = {
					uv: [0, 0, 0, 0],
					texture: null
				};
				return;
			}

			faces[direction] = {
				uv: Array.isArray(source.uv)
					? source.uv.slice(0, 4)
					: [0, 0, 16, 16],

				texture: textureForFace(model, source),

				rotation: finite(source.rotation, 0)
			};
		});

		return faces;
	}

	// Find an existing player bone group.
	function findBoneGroup(boneName) {
		if (
			typeof Group === 'undefined' ||
			!Array.isArray(Group.all)
		) {
			return null;
		}

		return Group.all.find(group =>
			String(group.name || '').toLowerCase() ===
			boneName.toLowerCase()
		) || null;
	}

	// Create only the attachment group.
	function createAttachmentGroup(boneName, pivot, rotation) {
		const existingBone = findBoneGroup(boneName);
		const parent = existingBone || 'root';

		const group = new Group({
			name: 'MIAPI ' + boneName,
			origin: pivot.slice(),
			rotation: rotation.slice(),
			isOpen: true
		}).init();

		group.addTo(parent);

		return group;
	}

	// Import model geometry.
	function importGeometry(model, filename, form) {
		const boneName = form.bone;
		const pivot = BONE_PIVOTS[boneName];

		if (!pivot) {
			throw new Error('Invalid parent bone.');
		}

		const translation = vectorFromForm(
			form, 'translation', 0
		);

		const rotation = vectorFromForm(
			form, 'rotation', 0
		);

		const scale = vectorFromForm(
			form, 'scale', 1
		);

		if (scale.some(value => value === 0)) {
			throw new Error('Scale cannot be zero.');
		}

		if (
			typeof Cube === 'undefined' ||
			typeof Group === 'undefined'
		) {
			throw new Error(
				'This project does not support cube and group editing.'
			);
		}

		Undo.initEdit({
			elements: [],
			outliner: true
		});

		let attachment;

		try {
			attachment = createAttachmentGroup(
				boneName,
				pivot,
				rotation
			);

			model.elements.forEach((element, index) => {

				// Apply scale and translation around the bone pivot.
				const from = element.from.map((value, axis) =>
					pivot[axis] +
					translation[axis] +
					value * scale[axis]
				);

				const to = element.to.map((value, axis) =>
					pivot[axis] +
					translation[axis] +
					value * scale[axis]
				);

				let elementRotation = [0, 0, 0];
				let elementOrigin = pivot.slice();

				if (
					element.rotation &&
					['x', 'y', 'z'].includes(element.rotation.axis)
				) {
					const axisIndex = ['x', 'y', 'z']
						.indexOf(element.rotation.axis);

					elementRotation[axisIndex] = finite(
						element.rotation.angle,
						0
					);

					if (
						Array.isArray(element.rotation.origin) &&
						element.rotation.origin.length === 3
					) {
						elementOrigin = element.rotation.origin.map(
							(value, axis) =>
								pivot[axis] +
								translation[axis] +
								value * scale[axis]
						);
					}
				}

				new Cube({
					name: element.name ||
						('Element ' + (index + 1)),

					from,
					to,

					origin: elementOrigin,
					rotation: elementRotation,

					faces: makeFaces(model, element),

					shade: element.shade !== false,
					autouv: 0

				}).init().addTo(attachment);
			});

			Undo.finishEdit('Import MIAPI model');

		} catch (error) {
			try {
				Undo.cancelEdit();
			} catch (_) {}

			throw error;
		}

		Canvas.updateAll();

		if (typeof attachment.select === 'function') {
			attachment.select();
		}

		// Enable and reset the native player preview.
		const playerReady = enableNativePlayerPreview();

		if (playerReady) {
			message(
				'Imported onto ' + boneName +
				'. Player position and rotation reset.'
			);
		} else {
			message(
				'Imported onto ' + boneName +
				'. Player preview could not be reset. Check View > Preview Models.'
			);
		}
	}

	// Import settings dialog.
	function openTransformDialog(model, filename) {
		const dialog = new Dialog({
			id: PLUGIN_ID + '_options',
			title: 'Import MIAPI Model',
			width: 520,

			form: {
				bone: {
					label: 'Parent bone / MIAPI origin',
					type: 'select',

					options: {
						head: 'Head',
						hat: 'Hat',
						body: 'Body',
						left_arm: 'Left arm',
						right_arm: 'Right arm',
						left_leg: 'Left leg',
						right_leg: 'Right leg',
						left_wing: 'Left wing',
						right_wing: 'Right wing'
					},

					value: 'left_arm'
				},

				translation_x: {
					label: 'Translation X',
					type: 'number',
					value: 0
				},
				translation_y: {
					label: 'Translation Y',
					type: 'number',
					value: 0
				},
				translation_z: {
					label: 'Translation Z',
					type: 'number',
					value: 0
				},

				rotation_x: {
					label: 'Rotation X',
					type: 'number',
					value: 0
				},
				rotation_y: {
					label: 'Rotation Y',
					type: 'number',
					value: 0
				},
				rotation_z: {
					label: 'Rotation Z',
					type: 'number',
					value: 0
				},

				scale_x: {
					label: 'Scale X',
					type: 'number',
					value: 1
				},
				scale_y: {
					label: 'Scale Y',
					type: 'number',
					value: 1
				},
				scale_z: {
					label: 'Scale Z',
					type: 'number',
					value: 1
				}
			},

			onConfirm(form) {
				try {
					importGeometry(model, filename, form);
				} catch (error) {
					fail('MIAPI Import Failed', error);
				}
			}
		});

		dialog.show();
	}

	// Select model.json.
	function importModel() {
		Blockbench.import({
			resource_id: 'miapi_model_json',
			type: 'Minecraft Java Model',
			extensions: ['json'],
			readtype: 'text',
			multiple: false

		}, files => {
			if (!files || !files.length) return;

			try {
				const model = JSON.parse(files[0].content);

				validateModel(model);

				openTransformDialog(
					model,
					files[0].name || 'MIAPI Model'
				);

			} catch (error) {
				fail('Could Not Import Model', error);
			}
		});
	}

	// Plugin registration.
	Plugin.register(PLUGIN_ID, {
		title: 'MIAPI Armor Model Importer',
		author: 'Community',

		description:
			'Import Minecraft Java model JSON onto MIAPI player-bone attachment pivots with corrected player preview transforms.',

		icon: 'file_import',
		version: VERSION,
		variant: 'both',
		min_version: '4.8.0',

		onload() {
			importAction = new Action(
				PLUGIN_ID + '_import',
				{
					name: 'Import MIAPI Model',

					description:
						'Import model.json and select its player bone.',

					icon: 'file_import',
					click: importModel
				}
			);

			MenuBar.addAction(
				importAction,
				'file.import'
			);
		},

		onunload() {
			if (importAction) {
				importAction.delete();
				importAction = null;
			}
		}
	});

})();
