package com.example.bossmod;

import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Map;

/**
 * Modelo de la Sombra Voraz, generado desde sombra_voraz.bbmodel (64x128).
 * Las animaciones estocada / golpe / salto del .bbmodel estan portadas aqui como
 * keyframes, asi que NO hace falta GeckoLib. La caminata se calcula con los datos
 * de las piernas (igual que la animacion "caminata" del bbmodel).
 */
public class BossModel extends EntityModel<BossRenderState> {
	public static final EntityModelLayer LAYER = new EntityModelLayer(Identifier.of(BossMod.MOD_ID, "boss"), "main");

	public static final int CLIP_NONE = 0;
	public static final int CLIP_ESTOCADA = 1;
	public static final int CLIP_GOLPE = 2;
	public static final int CLIP_SALTO = 3;

	private final ModelPart rootBone;
	private final ModelPart legR;
	private final ModelPart legL;
	private final ModelPart body;
	private final ModelPart head;
	private final ModelPart armR;
	private final ModelPart armL;

	public BossModel(ModelPart root) {
		super(root);
		this.rootBone = root.getChild("root");
		this.legR = rootBone.getChild("leg_r");
		this.legL = rootBone.getChild("leg_l");
		this.body = rootBone.getChild("body");
		this.head = body.getChild("head");
		this.armR = body.getChild("arm_r");
		this.armL = body.getChild("arm_l");
	}

	public static TexturedModelData getTexturedModelData() {
		ModelData data = new ModelData();
		ModelPartData root = data.getRoot().addChild("root", ModelPartBuilder.create(), ModelTransform.pivot(0.0f, 24.0f, 0.0f));
		ModelPartData leg_r = root.addChild("leg_r", ModelPartBuilder.create().uv(0, 64).cuboid("leg_r", -2f, 0f, -2f, 4f, 16f, 4f), ModelTransform.pivot(-3f, -16f, 0f));
		ModelPartData leg_l = root.addChild("leg_l", ModelPartBuilder.create().uv(0, 64).cuboid("leg_l", -2f, 0f, -2f, 4f, 16f, 4f), ModelTransform.pivot(3f, -16f, 0f));
		ModelPartData body = root.addChild("body", ModelPartBuilder.create().uv(0, 36).cuboid("robe", -6f, -18f, -3f, 12f, 22f, 6f), ModelTransform.pivot(0f, -16f, 0f));
		ModelPartData head = body.addChild("head", ModelPartBuilder.create().uv(0, 0).cuboid("head", -4f, -8f, -4f, 8f, 9f, 8f).uv(0, 17).cuboid("horns", -14f, -20f, -2f, 28f, 16f, 3f), ModelTransform.pivot(0f, -18f, -2f));
		ModelPartData arm_r = body.addChild("arm_r", ModelPartBuilder.create().uv(36, 36).cuboid("arm_r", -2f, -7f, -2f, 4f, 25f, 4f).uv(16, 64).cuboid("blade", -3f, 16f, -1f, 6f, 16f, 2f), ModelTransform.pivot(-8f, -16f, 0f));
		ModelPartData arm_l = body.addChild("arm_l", ModelPartBuilder.create().uv(36, 36).cuboid("arm_l", -2f, -7f, -2f, 4f, 25f, 4f), ModelTransform.pivot(8f, -16f, 0f));
		return TexturedModelData.of(data, 64, 128);
	}

	// ------------------------------------------------------------------
	//  ANIMACION
	// ------------------------------------------------------------------
	private static float rad(float deg) {
		return deg * (float) Math.PI / 180.0f;
	}

	/** Suma rotacion (grados) y desplazamiento (pixeles, Y hacia arriba como en Blockbench). */
	private static void add(ModelPart p, float rx, float ry, float rz, float px, float py, float pz) {
		p.pitch += rad(rx);
		p.yaw += rad(ry);
		p.roll += rad(rz);
		p.pivotX += px;
		p.pivotY -= py;
		p.pivotZ += pz;
	}

	@Override
	public void setAngles(BossRenderState s) {
		rootBone.resetTransform();
		legR.resetTransform();
		legL.resetTransform();
		body.resetTransform();
		head.resetTransform();
		armR.resetTransform();
		armL.resetTransform();

		// respiracion suave (siempre)
		float breath = MathHelper.sin(s.age * 0.08f);
		body.pitch += breath * 0.02f;
		armL.roll -= 0.04f + breath * 0.02f;
		armR.roll += 0.04f + breath * 0.02f;

		if (s.clip != CLIP_NONE) {
			playClip(s);
		} else if (s.raised) {
			// brazos arriba (fases de transicion y ataques de area)
			add(armR, -125, 0, 0, 0, 0, 0);
			add(armL, -125, 0, 0, 0, 0, 0);
			add(body, -8, 0, 0, 0, 0, 0);
			add(head, -10, 0, 0, 0, 0, 0);
			add(legR, 0, 0, 4, 0, 0, 0);
			add(legL, 0, 0, -4, 0, 0, 0);
		} else {
			walk(s);
		}

		if (s.enraged) {
			// temblor de furia
			body.roll += MathHelper.sin(s.age * 2.3f) * 0.04f;
			head.roll += MathHelper.sin(s.age * 2.9f) * 0.05f;
			armL.pitch += MathHelper.sin(s.age * 1.7f) * 0.08f;
			armR.pitch -= MathHelper.sin(s.age * 1.9f) * 0.08f;
		}
	}

	private void walk(BossRenderState s) {
		float amp = Math.min(1.0f, s.limbAmplitudeMultiplier * 1.6f);
		if (amp < 0.001f) return;
		float p = s.limbFrequency * 0.5f;
		float c = MathHelper.cos(p);
		add(legR, 30 * c * amp, 0, 0, 0, 0, 0);
		add(legL, -30 * c * amp, 0, 0, 0, 0, 0);
		add(armL, 25 * c * amp, 0, 0, 0, 0, 0);
		add(armR, -10 * amp, 0, 0, 0, 0, 0);
		add(rootBone, 0, 0, 0, 0, -1.05f * (1 + MathHelper.cos(2 * p)) * amp, 0);
		add(body, 6 * amp, 5 * c * amp, 0, 0, 0, 0);
		add(head, 8 * amp, -5 * c * amp, 0, 0, 0, 0);
	}

	private void playClip(BossRenderState s) {
		Clip clip = CLIPS.get(s.clip);
		if (clip == null) return;
		float t = MathHelper.clamp(s.clipProgress, 0f, 1f) * clip.len;
		// El salto ya mueve a toda la entidad por el aire: se ignora el desplazamiento del root
		boolean movePos = s.clip != CLIP_SALTO;
		apply(rootBone, clip, "root", t, movePos);
		apply(body, clip, "body", t, false);
		apply(head, clip, "head", t, false);
		apply(armR, clip, "arm_r", t, false);
		apply(armL, clip, "arm_l", t, false);
		apply(legR, clip, "leg_r", t, false);
		apply(legL, clip, "leg_l", t, false);
	}

	private static void apply(ModelPart part, Clip clip, String bone, float t, boolean movePos) {
		float[][] rot = clip.rot.get(bone);
		float[][] pos = clip.pos.get(bone);
		float[] r = rot == null ? new float[3] : sample(rot, t, clip.smooth);
		float[] p = (pos == null || !movePos) ? new float[3] : sample(pos, t, clip.smooth);
		add(part, r[0], r[1], r[2], p[0], p[1], p[2]);
	}

	/** Interpola keyframes [tiempo, x, y, z]: lineal o Catmull-Rom. */
	private static float[] sample(float[][] k, float t, boolean smooth) {
		int n = k.length;
		if (t <= k[0][0]) return new float[]{k[0][1], k[0][2], k[0][3]};
		if (t >= k[n - 1][0]) return new float[]{k[n - 1][1], k[n - 1][2], k[n - 1][3]};
		int i = 0;
		while (i < n - 2 && t >= k[i + 1][0]) i++;
		float f = (t - k[i][0]) / (k[i + 1][0] - k[i][0]);
		float[] out = new float[3];
		for (int a = 0; a < 3; a++) {
			float p1 = k[i][a + 1];
			float p2 = k[i + 1][a + 1];
			if (!smooth) {
				out[a] = p1 + (p2 - p1) * f;
			} else {
				float p0 = k[Math.max(i - 1, 0)][a + 1];
				float p3 = k[Math.min(i + 2, n - 1)][a + 1];
				out[a] = 0.5f * ((2 * p1) + (-p0 + p2) * f
						+ (2 * p0 - 5 * p1 + 4 * p2 - p3) * f * f
						+ (-p0 + 3 * p1 - 3 * p2 + p3) * f * f * f);
			}
		}
		return out;
	}

	private static final class Clip {
		final float len;
		final boolean smooth;
		final Map<String, float[][]> rot = new HashMap<>();
		final Map<String, float[][]> pos = new HashMap<>();

		Clip(Object[][] kf, float len, boolean smooth) {
			this.len = len;
			this.smooth = smooth;
			Map<String, java.util.List<float[]>> r = new HashMap<>();
			Map<String, java.util.List<float[]>> p = new HashMap<>();
			for (Object[] row : kf) {
				String bone = (String) row[0];
				int ch = (Integer) row[1];
				float[] v = {(Float) row[2], (Float) row[3], (Float) row[4], (Float) row[5]};
				(ch == 0 ? r : p).computeIfAbsent(bone, b -> new java.util.ArrayList<>()).add(v);
			}
			r.forEach((b, l) -> rot.put(b, l.toArray(new float[0][])));
			p.forEach((b, l) -> pos.put(b, l.toArray(new float[0][])));
		}
	}

	private static final Map<Integer, Clip> CLIPS = new HashMap<>();

	// ---- estocada (1.0 s) ----
	static final float LEN_ESTOCADA = 1.0f;
	static final Object[][] KF_ESTOCADA = {
		{"root", 1, 0f, 0.0f, 0.0f, 0.0f},
		{"root", 1, 0.3f, 0.0f, 0.0f, 2.0f},
		{"root", 1, 0.42f, 0.0f, -2.5f, -6.0f},
		{"root", 1, 0.7f, 0.0f, -2.5f, -6.0f},
		{"root", 1, 1f, 0.0f, 0.0f, 0.0f},
		{"body", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"body", 0, 0.3f, -8.0f, -22.0f, 0.0f},
		{"body", 0, 0.42f, 12.0f, 22.0f, 0.0f},
		{"body", 0, 0.7f, 12.0f, 22.0f, 0.0f},
		{"body", 0, 1f, 0.0f, 0.0f, 0.0f},
		{"head", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"head", 0, 0.3f, -6.0f, 10.0f, 0.0f},
		{"head", 0, 0.42f, 10.0f, -18.0f, 0.0f},
		{"head", 0, 0.7f, 10.0f, -18.0f, 0.0f},
		{"head", 0, 1f, 0.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.3f, 60.0f, 0.0f, -8.0f},
		{"arm_r", 0, 0.42f, -92.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.7f, -92.0f, 0.0f, 0.0f},
		{"arm_r", 0, 1f, 0.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.3f, -25.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.42f, 35.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.7f, 35.0f, 0.0f, 0.0f},
		{"arm_l", 0, 1f, 0.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.3f, 10.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.42f, -35.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.7f, -35.0f, 0.0f, 0.0f},
		{"leg_r", 0, 1f, 0.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.3f, -10.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.42f, 32.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.7f, 32.0f, 0.0f, 0.0f},
		{"leg_l", 0, 1f, 0.0f, 0.0f, 0.0f}
	};
	// ---- golpe (0.9 s) ----
	static final float LEN_GOLPE = 0.9f;
	static final Object[][] KF_GOLPE = {
		{"root", 1, 0f, 0.0f, 0.0f, 0.0f},
		{"root", 1, 0.3f, 0.0f, 0.0f, 1.5f},
		{"root", 1, 0.45f, 0.0f, -1.0f, -4.0f},
		{"root", 1, 0.65f, 0.0f, -1.0f, -4.0f},
		{"root", 1, 0.9f, 0.0f, 0.0f, 0.0f},
		{"body", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"body", 0, 0.3f, -14.0f, 12.0f, 0.0f},
		{"body", 0, 0.45f, 22.0f, -14.0f, 0.0f},
		{"body", 0, 0.65f, 22.0f, -14.0f, 0.0f},
		{"body", 0, 0.9f, 0.0f, 0.0f, 0.0f},
		{"head", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"head", 0, 0.3f, -10.0f, -6.0f, 0.0f},
		{"head", 0, 0.45f, 16.0f, 8.0f, 0.0f},
		{"head", 0, 0.65f, 16.0f, 8.0f, 0.0f},
		{"head", 0, 0.9f, 0.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.3f, 165.0f, 0.0f, 10.0f},
		{"arm_l", 0, 0.45f, -55.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.65f, -55.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.9f, 0.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.3f, 20.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.45f, -18.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.65f, -18.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.9f, 0.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.3f, 6.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.45f, -14.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.65f, -14.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.9f, 0.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.3f, -6.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.45f, 14.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.65f, 14.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.9f, 0.0f, 0.0f, 0.0f}
	};
	// ---- salto (1.1 s) ----
	static final float LEN_SALTO = 1.1f;
	static final Object[][] KF_SALTO = {
		{"root", 1, 0f, 0.0f, 0.0f, 0.0f},
		{"root", 1, 0.2f, 0.0f, -2.0f, 0.0f},
		{"root", 1, 0.5f, 0.0f, 16.0f, 0.0f},
		{"root", 1, 0.8f, 0.0f, 1.0f, 0.0f},
		{"root", 1, 0.95f, 0.0f, -2.0f, 0.0f},
		{"root", 1, 1.1f, 0.0f, 0.0f, 0.0f},
		{"body", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"body", 0, 0.2f, 18.0f, 0.0f, 0.0f},
		{"body", 0, 0.5f, -8.0f, 0.0f, 0.0f},
		{"body", 0, 0.8f, 6.0f, 0.0f, 0.0f},
		{"body", 0, 0.95f, 16.0f, 0.0f, 0.0f},
		{"body", 0, 1.1f, 0.0f, 0.0f, 0.0f},
		{"head", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"head", 0, 0.2f, 12.0f, 0.0f, 0.0f},
		{"head", 0, 0.5f, -10.0f, 0.0f, 0.0f},
		{"head", 0, 0.8f, 4.0f, 0.0f, 0.0f},
		{"head", 0, 0.95f, 12.0f, 0.0f, 0.0f},
		{"head", 0, 1.1f, 0.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.2f, 45.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.5f, -125.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.8f, -55.0f, 0.0f, 0.0f},
		{"arm_r", 0, 0.95f, 35.0f, 0.0f, 0.0f},
		{"arm_r", 0, 1.1f, 0.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.2f, 45.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.5f, -125.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.8f, -55.0f, 0.0f, 0.0f},
		{"arm_l", 0, 0.95f, 35.0f, 0.0f, 0.0f},
		{"arm_l", 0, 1.1f, 0.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.2f, -22.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.5f, -40.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.8f, -16.0f, 0.0f, 0.0f},
		{"leg_r", 0, 0.95f, -22.0f, 0.0f, 0.0f},
		{"leg_r", 0, 1.1f, 0.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0f, 0.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.2f, -22.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.5f, -40.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.8f, -16.0f, 0.0f, 0.0f},
		{"leg_l", 0, 0.95f, -22.0f, 0.0f, 0.0f},
		{"leg_l", 0, 1.1f, 0.0f, 0.0f, 0.0f}
	};

	// Debe ir DESPUES de las tablas KF_* (se inicializan en orden)
	static {
		CLIPS.put(CLIP_ESTOCADA, new Clip(KF_ESTOCADA, LEN_ESTOCADA, false));
		CLIPS.put(CLIP_GOLPE, new Clip(KF_GOLPE, LEN_GOLPE, false));
		CLIPS.put(CLIP_SALTO, new Clip(KF_SALTO, LEN_SALTO, true));
	}
}
