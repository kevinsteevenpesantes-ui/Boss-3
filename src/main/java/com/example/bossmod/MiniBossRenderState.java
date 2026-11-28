package com.example.bossmod;

import net.minecraft.client.render.entity.state.LivingEntityRenderState;

public class MiniBossRenderState extends LivingEntityRenderState {
	public static final int POSE_STAND = 0;
	public static final int POSE_ROAR = 1;
	public static final int POSE_SNIFF = 2;
	public static final int POSE_EMERGE = 3;
	public static final int POSE_DIG = 4;
	public static final int POSE_SONIC = 5;

	public int pose;
	/** Ticks desde que empezo la pose actual. */
	public float poseTicks;
	/** 0 = sin golpe; 0..1 = progreso del golpe. */
	public float attackProgress;
	/** Progreso 0..1 de la carga de la onda sonica. */
	public float sonicProgress;
}
