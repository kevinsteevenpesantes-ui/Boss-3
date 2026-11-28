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

/**
 * Modelo del mini boss oscuro, generado desde mini_boss_oscuro.bbmodel (256x128, 39 cubos).
 * El bbmodel no traia animaciones, asi que aqui van animaciones programadas: caminata pesada,
 * golpe con los dos brazos, rugido, olfateo, onda sonica, emerger y excavar.
 */
public class MiniBossModel extends EntityModel<MiniBossRenderState> {
	public static final EntityModelLayer LAYER = new EntityModelLayer(Identifier.of(BossMod.MOD_ID, "mini_boss"), "main");

	private final ModelPart rootBone;
	private final ModelPart pelvis;
	private final ModelPart torso;
	private final ModelPart head;
	private final ModelPart jaw;
	private final ModelPart rArm;
	private final ModelPart rFore;
	private final ModelPart lArm;
	private final ModelPart lFore;
	private final ModelPart rLeg;
	private final ModelPart rShin;
	private final ModelPart lLeg;
	private final ModelPart lShin;

	public MiniBossModel(ModelPart root) {
		super(root);
		rootBone = root.getChild("root");
		pelvis = rootBone.getChild("pelvis");
		torso = pelvis.getChild("torso");
		head = torso.getChild("head");
		jaw = head.getChild("jaw");
		rArm = torso.getChild("right_arm");
		rFore = rArm.getChild("right_forearm");
		lArm = torso.getChild("left_arm");
		lFore = lArm.getChild("left_forearm");
		// CORREGIDO: las piernas cuelgan de la pelvis, no del root
		rLeg = pelvis.getChild("right_leg");
		rShin = rLeg.getChild("right_shin");
		lLeg = pelvis.getChild("left_leg");
		lShin = lLeg.getChild("left_shin");
	}

	public static TexturedModelData getTexturedModelData() {
		ModelData data = new ModelData();
		ModelPartData root = data.getRoot().addChild("root", ModelPartBuilder.create(), ModelTransform.pivot(0.0f, 24.0f, 0.0f));
		ModelPartData p_pelvis = root.addChild("pelvis", ModelPartBuilder.create().uv(0, 59).mirrored(false).cuboid("pelvis", -9f, -3f, -6f, 18f, 5f, 12f), ModelTransform.pivot(0f, -28f, 0f));
		ModelPartData p_torso = p_pelvis.addChild("torso", ModelPartBuilder.create().uv(40, 34).mirrored(false).cuboid("abdomen", -9f, -12f, -5f, 18f, 12f, 10f).uv(0, 0).mirrored(false).cuboid("chest", -15f, -28f, -8f, 30f, 18f, 16f).uv(192, 59).mirrored(false).cuboid("core", -4f, -22f, -10f, 8f, 8f, 2f), ModelTransform.pivot(0f, -2f, 0f));
		p_torso.addChild("back_spike_1", ModelPartBuilder.create().uv(168, 59).mirrored(false).cuboid("back_spike_1", -1.5f, -9f, -1.5f, 3f, 9f, 3f), ModelTransform.of(0f, -14f, 7f, -0.6109f, 0f, 0f));
		p_torso.addChild("back_spike_2", ModelPartBuilder.create().uv(180, 59).mirrored(false).cuboid("back_spike_2", -1.5f, -8f, -1.5f, 3f, 8f, 3f), ModelTransform.of(0f, -20f, 7f, -0.6109f, 0f, 0f));
		p_torso.addChild("back_spike_3", ModelPartBuilder.create().uv(244, 59).mirrored(false).cuboid("back_spike_3", -1f, -7f, -1f, 2f, 7f, 2f), ModelTransform.of(0f, -25f, 7f, -0.6109f, 0f, 0f));
		ModelPartData p_head = p_torso.addChild("head", ModelPartBuilder.create().uv(176, 0).mirrored(false).cuboid("head", -7f, -12f, -10f, 14f, 12f, 14f), ModelTransform.pivot(0f, -28f, 0f));
		p_head.addChild("right_horn_1", ModelPartBuilder.create().uv(212, 59).mirrored(false).cuboid("right_horn_1", -1.5f, -7f, -1.5f, 3f, 7f, 3f), ModelTransform.of(-6.5f, -9f, -2f, 0f, 0f, -0.4363f));
		p_head.addChild("right_horn_2", ModelPartBuilder.create().uv(224, 59).mirrored(false).cuboid("right_horn_2", -1f, -8f, -1f, 2f, 8f, 2f), ModelTransform.of(-9.458f, -15.344f, -2f, 0f, 0f, 0.1745f));
		p_head.addChild("left_horn_1", ModelPartBuilder.create().uv(212, 59).mirrored(true).cuboid("left_horn_1", -1.5f, -7f, -1.5f, 3f, 7f, 3f), ModelTransform.of(6.5f, -9f, -2f, 0f, 0f, 0.4363f));
		p_head.addChild("left_horn_2", ModelPartBuilder.create().uv(224, 59).mirrored(true).cuboid("left_horn_2", -1f, -8f, -1f, 2f, 8f, 2f), ModelTransform.of(9.458f, -15.344f, -2f, 0f, 0f, -0.1745f));
		ModelPartData p_jaw = p_head.addChild("jaw", ModelPartBuilder.create().uv(60, 59).mirrored(false).cuboid("jaw", -6f, 0f, -10f, 12f, 4f, 13f), ModelTransform.pivot(0f, -1f, -1f));
		ModelPartData p_right_arm = p_torso.addChild("right_arm", ModelPartBuilder.create().uv(96, 34).mirrored(false).cuboid("right_pauldron", -5f, -6f, -7f, 10f, 8f, 14f).uv(140, 0).mirrored(false).cuboid("right_upper_arm", -4f, 0f, -5f, 8f, 18f, 10f), ModelTransform.pivot(-19f, -26f, 0f));
		p_right_arm.addChild("right_shoulder_spike_1", ModelPartBuilder.create().uv(156, 59).mirrored(false).cuboid("right_shoulder_spike_1", -1.5f, -10f, -1.5f, 3f, 10f, 3f), ModelTransform.of(-2f, -6f, 0f, 0f, 0f, -0.5236f));
		p_right_arm.addChild("right_shoulder_spike_2", ModelPartBuilder.create().uv(0, 76).mirrored(false).cuboid("right_shoulder_spike_2", -1f, -6f, -1f, 2f, 6f, 2f), ModelTransform.of(2f, -6f, 4f, -0.3491f, 0f, 0f));
		ModelPartData p_right_forearm = p_right_arm.addChild("right_forearm", ModelPartBuilder.create().uv(92, 0).mirrored(false).cuboid("right_forearm", -6f, 0f, -6f, 12f, 20f, 12f).uv(144, 34).mirrored(false).cuboid("right_fist", -7f, 20f, -7f, 14f, 8f, 14f), ModelTransform.pivot(0f, 18f, 0f));
		p_right_forearm.addChild("right_claw_1", ModelPartBuilder.create().uv(232, 59).mirrored(false).cuboid("right_claw_1", -1.5f, 0f, -1.5f, 3f, 7f, 3f), ModelTransform.of(-4f, 28f, -5f, -0.3491f, 0f, 0f));
		p_right_forearm.addChild("right_claw_2", ModelPartBuilder.create().uv(232, 59).mirrored(false).cuboid("right_claw_2", -1.5f, 0f, -1.5f, 3f, 7f, 3f), ModelTransform.of(0f, 28f, -5f, -0.3491f, 0f, 0f));
		p_right_forearm.addChild("right_claw_3", ModelPartBuilder.create().uv(232, 59).mirrored(false).cuboid("right_claw_3", -1.5f, 0f, -1.5f, 3f, 7f, 3f), ModelTransform.of(4f, 28f, -5f, -0.3491f, 0f, 0f));
		ModelPartData p_left_arm = p_torso.addChild("left_arm", ModelPartBuilder.create().uv(96, 34).mirrored(true).cuboid("left_pauldron", -5f, -6f, -7f, 10f, 8f, 14f).uv(140, 0).mirrored(true).cuboid("left_upper_arm", -4f, 0f, -5f, 8f, 18f, 10f), ModelTransform.pivot(19f, -26f, 0f));
		p_left_arm.addChild("left_shoulder_spike_1", ModelPartBuilder.create().uv(156, 59).mirrored(true).cuboid("left_shoulder_spike_1", -1.5f, -10f, -1.5f, 3f, 10f, 3f), ModelTransform.of(2f, -6f, 0f, 0f, 0f, 0.5236f));
		p_left_arm.addChild("left_shoulder_spike_2", ModelPartBuilder.create().uv(0, 76).mirrored(true).cuboid("left_shoulder_spike_2", -1f, -6f, -1f, 2f, 6f, 2f), ModelTransform.of(-2f, -6f, 4f, -0.3491f, 0f, 0f));
		ModelPartData p_left_forearm = p_left_arm.addChild("left_forearm", ModelPartBuilder.create().uv(92, 0).mirrored(true).cuboid("left_forearm", -6f, 0f, -6f, 12f, 20f, 12f).uv(144, 34).mirrored(true).cuboid("left_fist", -7f, 20f, -7f, 14f, 8f, 14f), ModelTransform.pivot(0f, 18f, 0f));
		p_left_forearm.addChild("left_claw_1", ModelPartBuilder.create().uv(232, 59).mirrored(true).cuboid("left_claw_1", -1.5f, 0f, -1.5f, 3f, 7f, 3f), ModelTransform.of(4f, 28f, -5f, -0.3491f, 0f, 0f));
		p_left_forearm.addChild("left_claw_2", ModelPartBuilder.create().uv(232, 59).mirrored(true).cuboid("left_claw_2", -1.5f, 0f, -1.5f, 3f, 7f, 3f), ModelTransform.of(0f, 28f, -5f, -0.3491f, 0f, 0f));
		p_left_forearm.addChild("left_claw_3", ModelPartBuilder.create().uv(232, 59).mirrored(true).cuboid("left_claw_3", -1.5f, 0f, -1.5f, 3f, 7f, 3f), ModelTransform.of(-4f, 28f, -5f, -0.3491f, 0f, 0f));
		ModelPartData p_right_leg = p_pelvis.addChild("right_leg", ModelPartBuilder.create().uv(0, 34).mirrored(false).cuboid("right_thigh", -5f, 0f, -5f, 10f, 15f, 10f), ModelTransform.pivot(-8f, -2f, 0f));
		ModelPartData p_right_shin = p_right_leg.addChild("right_shin", ModelPartBuilder.create().uv(200, 34).mirrored(false).cuboid("right_shin", -4f, 0f, -4f, 8f, 11f, 8f).uv(110, 59).mirrored(false).cuboid("right_foot", -5f, 11f, -8f, 10f, 4f, 13f).uv(8, 76).mirrored(false).cuboid("right_toes", -5f, 12f, -11f, 10f, 3f, 3f), ModelTransform.pivot(0f, 15f, 0f));
		ModelPartData p_left_leg = p_pelvis.addChild("left_leg", ModelPartBuilder.create().uv(0, 34).mirrored(true).cuboid("left_thigh", -5f, 0f, -5f, 10f, 15f, 10f), ModelTransform.pivot(8f, -2f, 0f));
		ModelPartData p_left_shin = p_left_leg.addChild("left_shin", ModelPartBuilder.create().uv(200, 34).mirrored(true).cuboid("left_shin", -4f, 0f, -4f, 8f, 11f, 8f).uv(110, 59).mirrored(true).cuboid("left_foot", -5f, 11f, -8f, 10f, 4f, 13f).uv(8, 76).mirrored(true).cuboid("left_toes", -5f, 12f, -11f, 10f, 3f, 3f), ModelTransform.pivot(0f, 15f, 0f));
		return TexturedModelData.of(data, 256, 128);
	}

	// ------------------------------------------------------------------
	//  ANIMACION (todos los angulos en grados, convencion de modelos Java:
	//  pitch negativo = brazo hacia delante; pitch positivo en la mandibula = boca abierta)
	// ------------------------------------------------------------------
	private static void a(ModelPart p, float pitch, float yaw, float roll) {
		p.pitch += (float) Math.toRadians(pitch);
		p.yaw += (float) Math.toRadians(yaw);
		p.roll += (float) Math.toRadians(roll);
	}

	@Override
	public void setAngles(MiniBossRenderState s) {
		rootBone.resetTransform();
		pelvis.resetTransform();
		torso.resetTransform();
		head.resetTransform();
		jaw.resetTransform();
		rArm.resetTransform();
		rFore.resetTransform();
		lArm.resetTransform();
		lFore.resetTransform();
		rLeg.resetTransform();
		rShin.resetTransform();
		lLeg.resetTransform();
		lShin.resetTransform();

		float age = s.age;
		float breath = MathHelper.sin(age * 0.07f);
		a(torso, breath * 1.2f, 0, 0);
		a(rArm, 0, 0, 3.0f + breath);
		a(lArm, 0, 0, -3.0f - breath);
		a(head, -breath * 0.8f, 0, 0);

		boolean armsBusy = false;
		switch (s.pose) {
			case MiniBossRenderState.POSE_ROAR -> {
				armsBusy = true;
				float shake = MathHelper.sin(age * 2.4f);
				a(torso, -12, shake * 2, 0);
				a(head, -28, 0, shake * 2);
				a(jaw, 38 + 10 * MathHelper.sin(age * 0.9f), 0, 0);
				a(rArm, -70, 0, 35);
				a(lArm, -70, 0, -35);
				a(rFore, -25, 0, 0);
				a(lFore, -25, 0, 0);
			}
			case MiniBossRenderState.POSE_SNIFF -> {
				a(torso, 8, 0, 0);
				a(head, 22 + MathHelper.sin(age * 0.35f) * 8, MathHelper.sin(age * 0.12f) * 20, 0);
				a(jaw, 6, 0, 0);
			}
			case MiniBossRenderState.POSE_EMERGE -> {
				armsBusy = true;
				float t = s.poseTicks;
				rootBone.pivotY += 72.0f * Math.max(0.0f, 1.0f - t / 120.0f);
				float flail = MathHelper.sin(t * 0.4f);
				a(rArm, -50 + flail * 10, 0, 15);
				a(lArm, -50 - flail * 10, 0, -15);
				a(head, 10, 0, 0);
			}
			case MiniBossRenderState.POSE_DIG -> {
				armsBusy = true;
				float t = s.poseTicks;
				rootBone.pivotY += 78.0f * Math.min(1.0f, t / 80.0f);
				a(rArm, -35, 0, 10);
				a(lArm, -35, 0, -10);
			}
			case MiniBossRenderState.POSE_SONIC -> {
				armsBusy = true;
				float p = s.sonicProgress;
				float charge = Math.min(1.0f, p / 0.7f);
				a(head, -25 * charge, 0, 0);
				a(jaw, 40 * charge, 0, 0);
				a(torso, -10 * charge, 0, 0);
				a(rArm, -20 * charge, 0, 30 * charge);
				a(lArm, -20 * charge, 0, -30 * charge);
				a(rFore, -20 * charge, 0, 0);
				a(lFore, -20 * charge, 0, 0);
				if (p > 0.75f) { // disparo: se lanza hacia delante
					float k = Math.min(1.0f, (p - 0.75f) / 0.1f);
					a(torso, 28 * k, 0, 0);
					a(head, 45 * k, 0, 0);
				}
			}
			default -> { }
		}

		// golpe cuerpo a cuerpo con los dos brazos (se puede dar caminando)
		if (s.attackProgress > 0.0f && s.pose == MiniBossRenderState.POSE_STAND) {
			armsBusy = true;
			float ap = s.attackProgress;
			float ang;
			if (ap < 0.35f) {
				ang = -145.0f * (ap / 0.35f);                    // levanta
			} else if (ap < 0.6f) {
				ang = -145.0f + 185.0f * ((ap - 0.35f) / 0.25f); // golpea
			} else {
				ang = 40.0f * (1.0f - (ap - 0.6f) / 0.4f);       // recupera
			}
			a(rArm, ang, 0, 0);
			a(lArm, ang, 0, 0);
			a(rFore, ang < 0 ? -15 : 0, 0, 0);
			a(lFore, ang < 0 ? -15 : 0, 0, 0);
			a(torso, ap >= 0.35f && ap < 0.7f ? 16 : -6, 0, 0);
			a(head, ap >= 0.35f && ap < 0.7f ? 10 : -8, 0, 0);
			a(jaw, ap >= 0.35f && ap < 0.7f ? 25 : 0, 0, 0);
		}

		walk(s, !armsBusy);

		if (s.pose != MiniBossRenderState.POSE_EMERGE && s.pose != MiniBossRenderState.POSE_DIG) {
			// temblor leve de furia contenida
			a(head, 0, MathHelper.sin(age * 0.5f) * 0.8f, 0);
		}
	}

	private void walk(MiniBossRenderState s, boolean swingArms) {
		if (s.pose == MiniBossRenderState.POSE_EMERGE || s.pose == MiniBossRenderState.POSE_DIG) return;
		float amp = Math.min(1.0f, s.limbAmplitudeMultiplier * 1.6f);
		if (amp < 0.001f) return;
		float p = s.limbFrequency * 0.45f;
		float c = MathHelper.cos(p);
		float sn = MathHelper.sin(p);
		a(rLeg, 35 * c * amp, 0, 0);
		a(lLeg, -35 * c * amp, 0, 0);
		a(rShin, 40 * Math.max(0.0f, sn) * amp, 0, 0);
		a(lShin, 40 * Math.max(0.0f, -sn) * amp, 0, 0);
		rootBone.pivotY += 1.5f * Math.abs(c) * amp;
		a(torso, 5 * amp, 5 * c * amp, 0);
		a(pelvis, 0, -3 * c * amp, 0);
		if (swingArms) {
			a(rArm, -22 * c * amp, 0, 0);
			a(lArm, 22 * c * amp, 0, 0);
			a(rFore, -12 * amp, 0, 0);
			a(lFore, -12 * amp, 0, 0);
		}
	}
}
