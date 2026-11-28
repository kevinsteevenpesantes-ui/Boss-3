package com.example.bossmod;

import net.minecraft.client.render.entity.state.LivingEntityRenderState;

public class BossRenderState extends LivingEntityRenderState {
	public boolean raised;
	public boolean enraged;
	/** 0 = ninguna; 1 = estocada, 2 = golpe, 3 = salto (ver BossModel.CLIP_*). */
	public int clip;
	/** Progreso de la animacion actual, de 0 a 1. */
	public float clipProgress;
}
