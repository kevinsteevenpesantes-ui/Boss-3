package com.example.bossmod;

import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/** Renderer de la Sombra Voraz: usa BossModel (generado del bbmodel) y textures/entity/boss.png. */
public class BossRenderer extends MobEntityRenderer<BossEntity, BossRenderState, BossModel> {
	private static final Identifier TEXTURE = Identifier.of(BossMod.MOD_ID, "textures/entity/boss.png");
	/** Tamano del modelo. 1.0 = tal cual el bbmodel (unos 3.4 bloques con los cuernos). */
	private static final float MODEL_SCALE = 1.15f;

	public BossRenderer(EntityRendererFactory.Context ctx) {
		super(ctx, new BossModel(ctx.getPart(BossModel.LAYER)), 1.6f);
	}

	@Override
	public BossRenderState createRenderState() {
		return new BossRenderState();
	}

	@Override
	public Identifier getTexture(BossRenderState state) {
		return TEXTURE;
	}

	@Override
	public void updateRenderState(BossEntity entity, BossRenderState state, float tickDelta) {
		super.updateRenderState(entity, state, tickDelta);
		state.raised = entity.isRaised();
		state.enraged = entity.isEnraged();
		state.clip = entity.getClipId();
		state.clipProgress = entity.getClipProgress();
	}

	@Override
	protected void scale(BossRenderState state, MatrixStack matrices) {
		float s = MODEL_SCALE;
		if (state.enraged) {
			s += 0.04f * MathHelper.sin(state.age * 0.9f); // late en la furia
		}
		matrices.scale(s, s, s);
	}
}
