package com.example.bossmod;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * Esbirro del boss. Hay 3 tipos (mismo codigo, distinto EntityType):
 *  - oscuro:    MUY rapido, dispara flechas que aplican Lentitud y se mueve en circulos
 *  - consumido: ballesta que no falla (flechas con Wither); si te acercas saca un hacha
 *               (golpe fuerte tipo vindicator + Wither)
 *  - fantasma:  sin pies (aura), atraviesa paredes, te persigue a traves de ellas, espada blanca:
 *               2 corazones por golpe + levitacion de 0.5 s
 */
public class MinionEntity extends HostileEntity {
	// =====================================================================
	//  CONFIGURACION (balance de los esbirros)
	// =====================================================================
	// Fantasma
	private static final float GHOST_DAMAGE = 4.0f;          // 2 corazones
	private static final int GHOST_LEVITATION_TICKS = 10;    // 0.5 segundos
	private static final double GHOST_SPEED = 0.17;          // bloques por tick al perseguir
	// Consumido
	private static final int WITHER_TICKS = 160;             // antes 100 (5 s) -> ahora 8 s
	private static final int WITHER_LEVEL = 1;               // 0 = Wither I, 1 = Wither II (mas rapido)
	private static final float AXE_DAMAGE = 13.0f;           // como el hacha del vindicator en dificil
	private static final int CROSSBOW_COOLDOWN = 50;         // ticks entre disparos
	private static final float CROSSBOW_SPEED = 3.0f;        // sin dispersion: no falla
	// Oscuro
	private static final double DARK_SPEED = 0.42;           // skeleton vanilla = 0.25
	private static final int SLOW_TICKS = 100;
	private static final int SLOW_LEVEL = 2;                 // Lentitud III
	private static final int BOW_COOLDOWN = 22;

	private UUID bossId;
	private int noBossSeconds;
	private int shootCooldown = 30;
	private int meleeCooldown = 0;
	private boolean melee;
	private boolean lastMelee = true;
	private float strafeDir = 1.0f;

	public MinionEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 5;
		if (isGhost()) {
			this.noClip = true;
			this.setNoGravity(true);
			equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD)); // la espada blanca
		} else if (isConsumido()) {
			equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
		} else {
			equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
			getAttributeInstance(EntityAttributes.MOVEMENT_SPEED).setBaseValue(DARK_SPEED);
		}
		setEquipmentDropChance(EquipmentSlot.MAINHAND, 0.0f);
	}

	private boolean isGhost() {
		return getType() == BossMod.MINION_FANTASMA;
	}

	private boolean isConsumido() {
		return getType() == BossMod.MINION_CONSUMIDO;
	}

	public static DefaultAttributeContainer.Builder attributes(double health, double damage, double speed) {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.MAX_HEALTH, health)
				.add(EntityAttributes.ATTACK_DAMAGE, damage)
				.add(EntityAttributes.MOVEMENT_SPEED, speed)
				.add(EntityAttributes.FOLLOW_RANGE, 40.0);
	}

	public void setBossId(UUID id) {
		this.bossId = id;
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		if (!isGhost()) {
			// Solo persigue cuerpo a cuerpo cuando toca (hacha del consumido / oscuro muy cerca)
			this.goalSelector.add(2, new MeleeAttackGoal(this, 1.1, false) {
				@Override
				public boolean canStart() {
					return MinionEntity.this.melee && super.canStart();
				}

				@Override
				public boolean shouldContinue() {
					return MinionEntity.this.melee && super.shouldContinue();
				}
			});
			this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.8) {
				@Override
				public boolean canStart() {
					return MinionEntity.this.getTarget() == null && super.canStart();
				}
			});
			this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
		} else {
			// Fantasma: elige objetivo SIN necesitar linea de vision (te ve a traves de las paredes)
			this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, 10, false, false, null));
		}
		this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 16.0f));
		this.goalSelector.add(7, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
	}

	@Override
	public void tick() {
		if (isGhost()) {
			this.noClip = true; // atraviesa bloques
		}
		super.tick();
		if (!(getWorld() instanceof ServerWorld w)) {
			return;
		}

		// Si el boss muere o desaparece, los esbirros se desvanecen
		if (bossId != null && age % 20 == 0) {
			Entity boss = w.getEntity(bossId);
			boolean gone = (boss == null) ? ++noBossSeconds > 10 : !boss.isAlive();
			if (boss != null && boss.isAlive()) noBossSeconds = 0;
			if (gone) {
				w.spawnParticles(ParticleTypes.SOUL, getX(), getY() + 1, getZ(), 15, 0.4, 0.8, 0.4, 0.05);
				discard();
				return;
			}
		}

		if (shootCooldown > 0) shootCooldown--;
		if (meleeCooldown > 0) meleeCooldown--;
		LivingEntity t = getTarget();

		if (isGhost()) {
			tickGhost(w, t);
			return;
		}

		updateMode(t);
		if (t == null || !t.isAlive()) {
			setAttacking(false);
			return;
		}
		if (!melee) {
			// modo a distancia: apunta y dispara
			getLookControl().lookAt(t, 30.0f, 30.0f);
			double d = distanceTo(t);
			if (isConsumido()) {
				getNavigation().stop(); // la ballesta se queda quieta y apunta
			} else {
				// el oscuro corre en circulos alrededor de ti
				if (age % 40 == 0) strafeDir = -strafeDir;
				getMoveControl().strafeTo(d < 9 ? -0.6f : 0.4f, strafeDir * 0.9f);
			}
			if (shootCooldown <= 0 && d < 32 && canSee(t)) {
				shoot(w, t);
				shootCooldown = isConsumido() ? CROSSBOW_COOLDOWN : BOW_COOLDOWN;
			}
			setAttacking(shootCooldown > 8);
		} else {
			setAttacking(true);
		}
	}

	/** Decide si pelea cuerpo a cuerpo o dispara, y cambia el arma en la mano. */
	private void updateMode(LivingEntity t) {
		if (t == null) {
			melee = false;
		} else {
			double d = distanceTo(t);
			if (isConsumido()) {
				// histeresis: saca el hacha a menos de 6 bloques y guarda la ballesta a mas de 8
				melee = melee ? d <= 8.0 : d < 6.0;
			} else {
				melee = d < 3.0; // el oscuro solo pega si lo acorralan
			}
		}
		if (melee != lastMelee) {
			lastMelee = melee;
			if (isConsumido()) {
				equipStack(EquipmentSlot.MAINHAND, new ItemStack(melee ? Items.IRON_AXE : Items.CROSSBOW));
				if (melee) {
					playSound(SoundEvents.ITEM_AXE_STRIP, 1.0f, 0.7f);
				}
			}
		}
	}

	/** Dispara una flecha propia: la del consumido aplica Wither, la del oscuro aplica Lentitud. */
	private void shoot(ServerWorld w, LivingEntity t) {
		final boolean wither = isConsumido();
		ItemStack weapon = getMainHandStack();
		ArrowEntity arrow = new ArrowEntity(w, this, new ItemStack(Items.ARROW), weapon.isEmpty() ? null : weapon) {
			@Override
			protected void onEntityHit(EntityHitResult hit) {
				super.onEntityHit(hit);
				if (hit.getEntity() instanceof LivingEntity victim && victim != MinionEntity.this) {
					if (wither) {
						victim.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, WITHER_TICKS, WITHER_LEVEL), MinionEntity.this);
					} else {
						victim.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, SLOW_TICKS, SLOW_LEVEL), MinionEntity.this);
					}
				}
			}
		};
		arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
		double dx = t.getX() - getX();
		double dy = t.getBodyY(0.3333) - arrow.getY();
		double dz = t.getZ() - getZ();
		double h = Math.sqrt(dx * dx + dz * dz);
		// consumido: dispersion 0 -> no falla; oscuro: algo de dispersion
		arrow.setVelocity(dx, dy + h * 0.2, dz, wither ? CROSSBOW_SPEED : 2.0f, wither ? 0.0f : 3.0f);
		w.spawnEntity(arrow);
		w.playSound(null, getX(), getY(), getZ(),
				wither ? SoundEvents.ITEM_CROSSBOW_SHOOT : SoundEvents.ENTITY_SKELETON_SHOOT,
				SoundCategory.HOSTILE, 1.0f, 0.9f + random.nextFloat() * 0.2f);
		w.spawnParticles(wither ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SMOKE,
				getX(), getEyeY(), getZ(), 6, 0.2, 0.2, 0.2, 0.02);
	}

	// =====================================================================
	//  FANTASMA: flota, atraviesa paredes y rastrea sin linea de vision
	// =====================================================================
	private void tickGhost(ServerWorld w, LivingEntity t) {
		setNoGravity(true);
		// aura fantasmal donde deberian estar los pies
		if (age % 2 == 0) {
			w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 0.15, getZ(), 2, 0.25, 0.1, 0.25, 0.01);
			w.spawnParticles(ParticleTypes.SOUL, getX(), getY() + 0.4, getZ(), 1, 0.3, 0.3, 0.3, 0.01);
		}
		if (age % 6 == 0) {
			w.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 0.1, getZ(), 2, 0.3, 0.05, 0.3, 0.0);
		}
		if (t == null || !t.isAlive()) {
			setVelocity(getVelocity().multiply(0.8));
			setAttacking(false);
			return;
		}
		Vec3d to = t.getPos().add(0, 0.2, 0).subtract(getPos());
		double dist = to.length();
		if (dist > 1.7) {
			setVelocity(to.normalize().multiply(GHOST_SPEED)); // vuela directo hacia ti, paredes incluidas
		} else {
			setVelocity(getVelocity().multiply(0.4));
		}
		velocityModified = true;
		getLookControl().lookAt(t, 40.0f, 40.0f);
		float yaw = (float) (Math.atan2(to.z, to.x) * 180.0 / Math.PI) - 90.0f;
		setYaw(yaw);
		setBodyYaw(yaw);
		setHeadYaw(yaw);
		setAttacking(dist < 3.5);
		if (dist < 2.4 && meleeCooldown <= 0) {
			meleeCooldown = 20;
			swingHand(net.minecraft.util.Hand.MAIN_HAND);
			tryAttack(w, t);
		}
	}

	@Override
	public boolean tryAttack(ServerWorld world, Entity target) {
		if (!(target instanceof LivingEntity victim)) {
			return super.tryAttack(world, target);
		}
		DamageSource src = world.getDamageSources().mobAttack(this);
		if (isGhost()) {
			// espada blanca: 2 corazones + levitacion leve de 0.5 s
			boolean hit = victim.damage(world, src, GHOST_DAMAGE);
			if (hit) {
				victim.addStatusEffect(new StatusEffectInstance(StatusEffects.LEVITATION, GHOST_LEVITATION_TICKS, 0), this);
				world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, victim.getX(), victim.getBodyY(0.5), victim.getZ(), 8, 0.3, 0.4, 0.3, 0.03);
			}
			return hit;
		}
		if (isConsumido()) {
			// hacha: daño fuerte tipo vindicator + Wither
			swingHand(net.minecraft.util.Hand.MAIN_HAND);
			boolean hit = victim.damage(world, src, AXE_DAMAGE);
			if (hit) {
				victim.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, WITHER_TICKS, WITHER_LEVEL), this);
				victim.takeKnockback(0.5, getX() - victim.getX(), getZ() - victim.getZ());
			}
			return hit;
		}
		// oscuro (solo si lo acorralan): golpe con empuje
		boolean hit = super.tryAttack(world, target);
		if (hit) {
			victim.takeKnockback(0.9, getX() - victim.getX(), getZ() - victim.getZ());
		}
		return hit;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_SKELETON_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_SKELETON_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_SKELETON_DEATH;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		if (bossId != null) nbt.putUuid("BossId", bossId);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		if (nbt.containsUuid("BossId")) bossId = nbt.getUuid("BossId");
	}
}
