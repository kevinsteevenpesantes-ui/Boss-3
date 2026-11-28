package com.example.bossmod;

import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Renderer del mini boss oscuro: modelo de mini_boss_oscuro.bbmodel + textures/entity/mini_boss_oscuro.png. */
public class MiniBossRenderer extends MobEntityRenderer<MiniBossEntity, MiniBossRenderState, MiniBossModel> {
	private static final Identifier TEXTURE = Identifier.of(BossMod.MOD_ID, "textures/entity/mini_boss_oscuro.png");
	/** El bbmodel mide 81 pixeles (5 bloques) con cuernos; con 0.65 queda en unos 3.3 bloques. */
	private static final float MODEL_SCALE = 0.65f;

	public MiniBossRenderer(EntityRendererFactory.Context ctx) {
		super(ctx, new MiniBossModel(ctx.getPart(MiniBossModel.LAYER)), 1.5f);
	}

	@Override
	public MiniBossRenderState createRenderState() {
		return new MiniBossRenderState();
	}

	@Override
	public Identifier getTexture(MiniBossRenderState state) {
		return TEXTURE;
	}

	@Override
	public void updateRenderState(MiniBossEntity entity, MiniBossRenderState state, float tickDelta) {
		super.updateRenderState(entity, state, tickDelta);
		state.pose = entity.getPoseId();
		state.poseTicks = entity.getPoseTicks() + tickDelta;
		state.attackProgress = entity.getAttackProgress();
		state.sonicProgress = entity.getSonicProgress();
	}

	@Override
	protected void scale(MiniBossRenderState state, MatrixStack matrices) {
		matrices.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
	}
}
