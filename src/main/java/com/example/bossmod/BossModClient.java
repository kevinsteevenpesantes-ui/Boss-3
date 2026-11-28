package com.example.bossmod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class BossModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// modelo de la Sombra Voraz (sale de sombra_voraz.bbmodel)
		EntityModelLayerRegistry.registerModelLayer(BossModel.LAYER, BossModel::getTexturedModelData);

		EntityRendererRegistry.register(BossMod.BOSS, BossRenderer::new);
		// mini boss oscuro (Warden con tu modelo de mini_boss_oscuro.bbmodel)
		EntityModelLayerRegistry.registerModelLayer(MiniBossModel.LAYER, MiniBossModel::getTexturedModelData);
		EntityRendererRegistry.register(BossMod.MINI_BOSS, MiniBossRenderer::new);
		EntityRendererRegistry.register(BossMod.MINION_OSCURO, ctx -> new MinionRenderer(ctx, "esqueleto_oscuro"));
		EntityRendererRegistry.register(BossMod.MINION_CONSUMIDO, ctx -> new MinionRenderer(ctx, "esqueleto_consumido"));
		EntityRendererRegistry.register(BossMod.MINION_FANTASMA, ctx -> new MinionRenderer(ctx, "esqueleto_fantasma"));
	}
}
