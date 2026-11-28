package com.example.bossmod;

import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.world.World;

/**
 * Mini boss oscuro: ES un Warden de verdad (hereda TODAS sus mecanicas vanilla: sentir
 * vibraciones, olfatear, enfado, rugido, onda sonica, golpe fuerte, emerger/excavar),
 * pero con mas vida y mas dano.
 *
 *  Warden vanilla:  500 de vida (250 corazones), 30 de dano cuerpo a cuerpo (dificil)
 *  Este mini boss:  800 de vida (400 corazones), 45 de dano cuerpo a cuerpo
 *
 * Invocar: /summon bossmod:mini_boss_oscuro   (o con su huevo generador)
 */
public class MiniBossEntity extends WardenEntity {
	// ---- CONFIGURACION ----
	private static final double HEALTH = 800.0;
	private static final double MELEE_DAMAGE = 45.0;
	private static final double FOLLOW_RANGE = 32.0;

	private final ServerBossBar bossBar = new ServerBossBar(
			Text.literal("Guardian Oscuro"), BossBar.Color.PURPLE, BossBar.Style.NOTCHED_10);

	public MiniBossEntity(EntityType<? extends MiniBossEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 250;
		this.setPersistent();
	}

	public static DefaultAttributeContainer.Builder createMiniBossAttributes() {
		return WardenEntity.addAttributes()
				.add(EntityAttributes.MAX_HEALTH, HEALTH)
				.add(EntityAttributes.ATTACK_DAMAGE, MELEE_DAMAGE)
				.add(EntityAttributes.FOLLOW_RANGE, FOLLOW_RANGE);
	}

	// ---- datos de animacion para el renderer (se calculan en el cliente) ----
	private int miniAttackAnim;
	private int miniSonicAnim;
	private EntityPose miniLastPose = EntityPose.STANDING;
	private int miniPoseTicks;

	/** 0 = de pie, 1 = rugido, 2 = olfateo, 3 = emergiendo, 4 = excavando, 5 = onda sonica. */
	public int getPoseId() {
		EntityPose pose = getPose();
		if (pose == EntityPose.ROARING) return MiniBossRenderState.POSE_ROAR;
		if (pose == EntityPose.SNIFFING) return MiniBossRenderState.POSE_SNIFF;
		if (pose == EntityPose.EMERGING) return MiniBossRenderState.POSE_EMERGE;
		if (pose == EntityPose.DIGGING) return MiniBossRenderState.POSE_DIG;
		if (pose == EntityPose.SONIC_BOOM || miniSonicAnim > 0) return MiniBossRenderState.POSE_SONIC;
		return MiniBossRenderState.POSE_STAND;
	}

	public int getPoseTicks() {
		return miniPoseTicks;
	}

	public float getAttackProgress() {
		return miniAttackAnim > 0 ? 1.0f - miniAttackAnim / 14.0f : 0.0f;
	}

	public float getSonicProgress() {
		return miniSonicAnim > 0 ? 1.0f - miniSonicAnim / 40.0f : 0.0f;
	}

	@Override
	public void handleStatus(byte status) {
		if (status == 4) {
			miniAttackAnim = 14;   // golpe cuerpo a cuerpo
		} else if (status == 62) {
			miniSonicAnim = 40;    // carga de la onda sonica
		}
		super.handleStatus(status);
	}

	@Override
	public void tick() {
		super.tick();
		if (getPose() != miniLastPose) {
			miniLastPose = getPose();
			miniPoseTicks = 0;
		} else {
			miniPoseTicks++;
		}
		if (miniAttackAnim > 0) miniAttackAnim--;
		if (miniSonicAnim > 0) miniSonicAnim--;
		if (getWorld() instanceof ServerWorld w) {
			bossBar.setPercent(Math.max(0.0f, Math.min(1.0f, getHealth() / getMaxHealth())));
			// aura oscura
			if (age % 3 == 0) {
				w.spawnParticles(ParticleTypes.SCULK_SOUL, getX(), getY() + 1.6, getZ(), 2, 0.5, 1.0, 0.5, 0.01);
			}
			if (age % 8 == 0) {
				w.spawnParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.0, getZ(), 2, 0.6, 0.8, 0.6, 0.0);
			}
		}
	}

	@Override
	public void onStartedTrackingBy(ServerPlayerEntity player) {
		super.onStartedTrackingBy(player);
		this.bossBar.addPlayer(player);
	}

	@Override
	public void onStoppedTrackingBy(ServerPlayerEntity player) {
		super.onStoppedTrackingBy(player);
		this.bossBar.removePlayer(player);
	}

	@Override
	public void remove(RemovalReason reason) {
		this.bossBar.clearPlayers();
		super.remove(reason);
	}
}
