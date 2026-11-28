package com.example.bossmod;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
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
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class BossEntity extends HostileEntity {

	// =====================================================================
	//  CONFIGURACION (cambia estos numeros para balancear el boss)
	// =====================================================================
	/** Corazones por fase. 1 corazon = 2 de vida. */
	private static final double[] PHASE_HEARTS = {1000, 1700, 2500};
	/** Multiplicador de dano por fase (1.0 = los corazones de abajo tal cual). */
	private static final double[] DAMAGE_MULT = {1.0, 1.0, 1.0};
	/** DANO EN CORAZONES de cada ataque (1 corazon = 2 de vida), antes de armadura. */
	private static final double HEARTS_LEAP = 20;        // onda del salto
	private static final double HEARTS_MELEE = 7;        // golpe normal y cada golpe del abanico
	private static final double HEARTS_EXPLOSION = 10;   // cada explosion de pilar
	private static final double HEARTS_THRUST = 12;      // estocada
	private static final double HEARTS_WHIRL_TICK = 3;   // torbellino: cada golpe de giro
	private static final double HEARTS_WHIRL_FINAL = 14; // torbellino: explosion final
	private static final double HEARTS_METEOR = 8;       // cada meteoro
	private static final double HEARTS_ERUPTION = 8;     // cada erupcion de la linea
	private static final double HEARTS_BEAM = 5;         // rayo de sombra: cada golpe del haz (se repite cada 6 ticks)
	private static final double HEARTS_SINGULARITY = 18; // singularidad: explosion final
	private static final double HEARTS_SLAM = 14;        // cadenas del abismo: impacto al ser arrastrado
	/** Explosiones de pilar apiladas sobre CADA jugador: fase 1 / 2 / 3 (la fase 1 no usa pilares). */
	private static final int[] PILLAR_STACK = {0, 5, 10};
	/** Probabilidad (%) de encadenar otro ataque casi sin pausa: fase 1 / 2 / 3. */
	private static final int[] COMBO_CHANCE = {0, 20, 35};
	/** Velocidad de movimiento por fase. */
	private static final double[] SPEED = {0.26, 0.30, 0.34};
	/** Ticks de espera entre ataques por fase (20 ticks = 1 segundo). */
	private static final int[] COOLDOWN = {50, 35, 20};
	/** Por debajo de este % de vida (de la fase actual) es inmune a flechas. */
	private static final double ARROW_IMMUNE_BELOW = 0.5;
	/** Ticks que se desactiva un escudo al ser golpeado (100 = 5 segundos). */
	private static final int SHIELD_DISABLE_TICKS = 100;

	// =====================================================================
	private static final TrackedData<Integer> ANIM =
			DataTracker.registerData(BossEntity.class, TrackedDataHandlerRegistry.INTEGER);

	/** Animacion en curso para el renderer: id (3 bits) | progreso en milesimas << 3. */
	private static final TrackedData<Integer> CLIP =
			DataTracker.registerData(BossEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final int CLIP_ESTOCADA = 1;
	private static final int CLIP_GOLPE = 2;
	private static final int CLIP_SALTO = 3;

	private enum Attack { NONE, THRUST, LEAP, FLURRY, PILLARS, WHIRL, SUMMON, METEORS, ERUPTION, BEAM, SINGULARITY, PULLSLAM }

	private final ServerBossBar bossBar = new ServerBossBar(
			Text.literal("Coloso Ancestral"), BossBar.Color.YELLOW, BossBar.Style.PROGRESS);

	private int phase = 1;
	private double hp;
	private double maxHp;
	private int iFrames;
	private int transition;
	private int cooldown = 60;

	private Attack attack = Attack.NONE;
	private Attack lastAttack = Attack.NONE;
	private int attackTick;
	private Vec3d dir = Vec3d.ZERO;
	private final Set<UUID> hitSet = new HashSet<>();

	// salto
	private int leapStage;
	private int leapsLeft;
	private int shockTick;
	private Vec3d leapStart = Vec3d.ZERO;
	private Vec3d leapEnd = Vec3d.ZERO;
	private double leapHeight;

	// pilares
	private final List<Vec3d> pillars = new ArrayList<>();
	private int wavesLeft;

	// meteoros
	private final List<Vec3d> meteors = new ArrayList<>();
	private final List<Integer> meteorImpact = new ArrayList<>();

	// esbirros
	private boolean forceSummon;
	/** Maximo de esbirros vivos a la vez: fase 2 / fase 3. */
	private static final int[] MINION_CAP = {0, 6, 10};
	/** Esbirros por invocacion: fase 2 / fase 3. */
	private static final int[] MINION_BATCH = {0, 3, 5};

	public BossEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
		this.maxHp = PHASE_HEARTS[0] * 2;
		this.hp = this.maxHp;
		this.experiencePoints = 500;
		this.setPersistent();
	}

	public static DefaultAttributeContainer.Builder createBossAttributes() {
		// La vida real del boss se lleva en el campo "hp" (el atributo de vida de
		// Minecraft tiene un tope de 1024, menos de lo que necesitamos).
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.MAX_HEALTH, 1000.0)
				.add(EntityAttributes.MOVEMENT_SPEED, SPEED[0])
				.add(EntityAttributes.ATTACK_DAMAGE, 12.0)
				.add(EntityAttributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(EntityAttributes.FOLLOW_RANGE, 48.0);
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		super.initDataTracker(builder);
		builder.add(ANIM, 0);
		builder.add(CLIP, 0);
	}

	private boolean raisedFlag;

	/** Lo usa el renderer: brazos arriba durante ataques (bit 1 de ANIM). */
	public boolean isRaised() {
		return (this.dataTracker.get(ANIM) & 1) != 0;
	}

	/** Lo usa el renderer: el boss pulsa y echa humo rojo en la furia (bit 2 de ANIM). */
	public boolean isEnraged() {
		return (this.dataTracker.get(ANIM) & 2) != 0;
	}

	/** Lo usa el renderer: que animacion del bbmodel se esta reproduciendo (0 = ninguna). */
	public int getClipId() {
		return this.dataTracker.get(CLIP) & 7;
	}

	/** Lo usa el renderer: progreso 0..1 de esa animacion. */
	public float getClipProgress() {
		return (this.dataTracker.get(CLIP) >> 3) / 1000.0f;
	}

	private int clipId;
	private int clipStart;
	private int clipLen = 1;

	/** Reproduce una animacion del bbmodel estirada a {@code ticks} ticks. */
	private void playClip(int id, int ticks) {
		clipId = id;
		clipStart = age;
		clipLen = Math.max(1, ticks);
	}

	private void tickClip() {
		int v = 0;
		if (clipId != 0) {
			int el = age - clipStart;
			if (el >= clipLen) {
				clipId = 0;
			} else {
				v = clipId | ((int) (el * 1000.0f / clipLen) << 3);
			}
		}
		if (this.dataTracker.get(CLIP) != v) this.dataTracker.set(CLIP, v);
	}

	/** Furia: ultimo 25% de la fase 3. */
	private boolean enraged() {
		return phase == 3 && transition == 0 && hp < maxHp * 0.25;
	}

	private void setRaised(boolean raised) {
		this.raisedFlag = raised;
		syncAnim();
	}

	private void syncAnim() {
		this.dataTracker.set(ANIM, (raisedFlag ? 1 : 0) + (enraged() ? 2 : 0));
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new MeleeAttackGoal(this, 1.0, true) {
			@Override
			public boolean canStart() {
				return BossEntity.this.attack == Attack.NONE && BossEntity.this.transition == 0 && super.canStart();
			}

			@Override
			public boolean shouldContinue() {
				return BossEntity.this.attack == Attack.NONE && BossEntity.this.transition == 0 && super.shouldContinue();
			}
		});
		this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.8));
		this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 32.0f));
		this.goalSelector.add(7, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
		this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	// =====================================================================
	//  BARRA DE JEFE
	// =====================================================================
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

	private void updateBar() {
		this.bossBar.setPercent((float) MathHelper.clamp(hp / maxHp, 0.0, 1.0));
		long hearts = (long) Math.ceil(Math.max(hp, 0) / 2.0);
		this.bossBar.setName(Text.literal("Coloso Ancestral - Fase " + phase + "/3   \u2665 " + hearts));
		this.bossBar.setColor(phase == 1 ? BossBar.Color.YELLOW : phase == 2 ? BossBar.Color.PURPLE : BossBar.Color.RED);
		// Barra con marcas cuando esta en la mitad de la vida (inmune a flechas)
		this.bossBar.setStyle(arrowImmune() ? BossBar.Style.NOTCHED_6 : BossBar.Style.PROGRESS);
	}

	private boolean arrowImmune() {
		return hp <= maxHp * ARROW_IMMUNE_BELOW;
	}

	// =====================================================================
	//  DANO Y FASES
	// =====================================================================
	@Override
	public boolean damage(ServerWorld world, DamageSource source, float amount) {
		// /kill y vacio siempre funcionan
		if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.damage(world, source, amount);
		}
		if (transition > 0 || iFrames > 0 || isRemoved()) {
			return false;
		}
		// Inmune a flechas por debajo de la mitad de la vida
		if (source.getSource() instanceof PersistentProjectileEntity proj
				&& !(proj instanceof TridentEntity) && arrowImmune()) {
			world.spawnParticles(ParticleTypes.ENCHANTED_HIT, proj.getX(), proj.getY(), proj.getZ(), 8, 0.2, 0.2, 0.2, 0.2);
			snd(world, SoundEvents.ITEM_SHIELD_BLOCK, 1.0f, 0.8f);
			return false;
		}

		hp -= amount;
		iFrames = 10;
		world.sendEntityStatus(this, (byte) 2); // animacion de golpe
		if (getTarget() == null && source.getAttacker() instanceof LivingEntity attacker) {
			setTarget(attacker);
		}

		if (hp <= 0) {
			if (phase < 3) {
				startTransition(world);
			} else {
				hp = 0;
				updateBar();
				this.setInvulnerable(false);
				return super.damage(world, source, Float.MAX_VALUE);
			}
		}
		return true;
	}

	private void startTransition(ServerWorld w) {
		endAttack();
		clipId = 0;
		phase++;
		maxHp = PHASE_HEARTS[phase - 1] * 2;
		hp = 0;
		transition = 80;
		setRaised(true);
		getAttributeInstance(EntityAttributes.MOVEMENT_SPEED).setBaseValue(SPEED[phase - 1]);
		snd(w, SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 2.0f, 0.6f);
		snd(w, SoundEvents.ENTITY_WITHER_SPAWN, 1.0f, 1.2f);
		// Onda de rugido: aleja a los jugadores cercanos (sin dano)
		for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(14), this::validTarget)) {
			p.takeKnockback(2.0, getX() - p.getX(), getZ() - p.getZ());
			p.addVelocity(0, 0.5, 0);
			p.velocityModified = true;
		}
	}

	private void tickTransition(ServerWorld w) {
		transition--;
		getNavigation().stop();
		setVelocity(0, getVelocity().y, 0);
		// La vida se rellena poco a poco con la nueva barra
		hp = maxHp * (1.0 - transition / 80.0);
		double r = (80 - transition) * 0.25;
		ringParticles(w, phase == 2 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, getPos(), r, 28, 0.1);
		w.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.5, getZ(), 6, 0.6, 1.2, 0.6, 0.02);
		if (transition % 20 == 0) {
			snd(w, SoundEvents.ENTITY_RAVAGER_ROAR, 1.5f, 0.7f);
		}
		if (transition == 0) {
			setRaised(false);
			cooldown = 30;
			forceSummon = true; // al empezar cada fase nueva invoca esbirros
			snd(w, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f);
			w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 1, getZ(), 1, 0, 0, 0, 0);
		}
	}

	// =====================================================================
	//  TICK PRINCIPAL
	// =====================================================================
	@Override
	public void tick() {
		super.tick();
		if (!(getWorld() instanceof ServerWorld w)) {
			return;
		}
		if (iFrames > 0) iFrames--;
		updateBar();
		syncAnim();
		tickClip();
		if (enraged() && age % 4 == 0) {
			w.spawnParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 3.8, getZ(), 2, 0.6, 0.3, 0.6, 0.0);
			w.spawnParticles(ParticleTypes.LAVA, getX(), getY() + 2.0, getZ(), 2, 0.8, 1.2, 0.8, 0.0);
		}

		// Aura segun la fase
		if (age % 3 == 0 && phase >= 2) {
			w.spawnParticles(phase == 2 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME,
					getX(), getY() + 1.8, getZ(), 3, 0.5, 1.0, 0.5, 0.01);
		}
		if (age % 4 == 0 && arrowImmune()) {
			w.spawnParticles(ParticleTypes.ENCHANT, getX(), getY() + 1.8, getZ(), 4, 0.7, 1.2, 0.7, 0.3);
		}

		if (transition > 0) {
			tickTransition(w);
			return;
		}

		if (attack != Attack.NONE) {
			runAttack(w);
		} else if (cooldown > 0) {
			cooldown--;
		} else if (getTarget() != null && getTarget().isAlive()) {
			startAttack(w);
		}
	}

	private void startAttack(ServerWorld w) {
		LivingEntity t = getTarget();
		double d = distanceTo(t);

		List<Attack> pool = new ArrayList<>();
		if (d <= 5) { pool.add(Attack.FLURRY); pool.add(Attack.FLURRY); }
		if (d >= 3 && d <= 16) pool.add(Attack.THRUST);
		if (d >= 4 && d <= 26) pool.add(Attack.LEAP);
		if (phase >= 2 && d <= 34) pool.add(Attack.PILLARS);
		if (phase >= 3 && d <= 8) pool.add(Attack.WHIRL);
		if (d >= 5 && d <= 30) pool.add(Attack.ERUPTION);
		if (phase >= 2 && d <= 40) pool.add(Attack.METEORS);
		if (phase >= 2 && d <= 30) pool.add(Attack.BEAM);
		if (phase >= 2 && d <= 34) pool.add(Attack.SINGULARITY);
		if (phase >= 3 && d >= 6 && d <= 30) pool.add(Attack.PULLSLAM);
		boolean canSummon = phase >= 2 && d <= 40 && countMinions(w) < MINION_CAP[phase - 1];
		if (canSummon) pool.add(Attack.SUMMON);
		if (pool.isEmpty()) {
			cooldown = 10; // muy lejos: que lo persiga el goal normal
			return;
		}
		Attack pick = pool.get(random.nextInt(pool.size()));
		if (pick == lastAttack && pool.size() > 1) {
			pick = pool.get(random.nextInt(pool.size())); // evita repetir tanto
		}
		if (forceSummon && canSummon) { // al empezar una fase nueva siempre invoca primero
			pick = Attack.SUMMON;
			forceSummon = false;
		}

		attack = pick;
		attackTick = 0;
		hitSet.clear();
		setRaised(true);
		switch (pick) {
			case LEAP -> { leapsLeft = phase; leapStage = 0; } // fase 1: 1 salto, fase 2: 2, fase 3: 3 seguidos
			case PILLARS -> wavesLeft = phase == 3 ? 2 : 1;
			case SINGULARITY -> orbs.clear();
			default -> { }
		}
	}

	private void runAttack(ServerWorld w) {
		getNavigation().stop();
		switch (attack) {
			case THRUST -> thrust(w);
			case LEAP -> leap(w);
			case FLURRY -> flurry(w);
			case PILLARS -> pillars(w);
			case WHIRL -> whirl(w);
			case SUMMON -> summon(w);
			case METEORS -> meteors(w);
			case ERUPTION -> eruption(w);
			case BEAM -> beam(w);
			case SINGULARITY -> singularity(w);
			case PULLSLAM -> pullSlam(w);
			default -> endAttack();
		}
		if (attack != Attack.NONE) {
			attackTick++;
		}
	}

	private void endAttack() {
		if (attack != Attack.NONE) lastAttack = attack;
		attack = Attack.NONE;
		attackTick = 0;
		setRaised(false);
		int base = COOLDOWN[phase - 1] + random.nextInt(10);
		// Ultimo 25% de la fase 3: furia (ataca mas rapido)
		if (phase == 3 && hp < maxHp * 0.25) base = (int) (base * 0.6);
		// Combo: a veces encadena el siguiente ataque casi sin pausa
		if (random.nextInt(100) < COMBO_CHANCE[phase - 1]) base = 6;
		cooldown = base;
	}

	// =====================================================================
	//  ATAQUE 1: ESTOCADA  (telegrafia con linea de particulas y embestida)
	// =====================================================================
	private void thrust(ServerWorld w) {
		LivingEntity t = getTarget();
		if (attackTick < 14 && t != null) {
			dir = flat(t.getPos().subtract(getPos())).normalize();
			faceDir(dir);
		}
		if (attackTick == 12) playClip(CLIP_ESTOCADA, 20); // el golpe de la animacion cae justo al empezar la embestida
		if (attackTick < 20) {
			if (attackTick == 0) snd(w, SoundEvents.ENTITY_RAVAGER_ROAR, 1.0f, 1.3f);
			if (attackTick % 2 == 0) {
				for (int i = 1; i <= 10; i++) {
					Vec3d p = getPos().add(dir.multiply(i));
					w.spawnParticles(ParticleTypes.CRIT, p.x, p.y + 0.15, p.z, 1, 0.1, 0, 0.1, 0);
				}
			}
			w.spawnParticles(ParticleTypes.CLOUD, getX() - dir.x, getY() + 0.2, getZ() - dir.z, 2, 0.3, 0.1, 0.3, 0.02);
		} else if (attackTick < 30) {
			if (attackTick == 20) snd(w, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.5f, 0.6f);
			setVelocity(dir.x * 1.5, getVelocity().y, dir.z * 1.5);
			velocityModified = true;
			w.spawnParticles(ParticleTypes.SWEEP_ATTACK, getX() + dir.x, getY() + 1.4, getZ() + dir.z, 1, 0, 0, 0, 0);
			w.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 3, 0.4, 0.1, 0.4, 0.02);
			for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(1.2, 0.4, 1.2),
					pl -> validTarget(pl) && !hitSet.contains(pl.getUuid()))) {
				hitSet.add(p.getUuid());
				hitPlayer(w, p, HEARTS_THRUST, 1.4, 0.3);
			}
		} else {
			setVelocity(0, getVelocity().y, 0);
			endAttack();
		}
	}

	// =====================================================================
	//  ATAQUE 2: SALTO + ONDA EXPANSIVA (en fase 2 y 3 encadena 2 y 3 saltos)
	// =====================================================================
	private void leap(ServerWorld w) {
		LivingEntity t = getTarget();
		if (leapStage == 0) { // agacharse y apuntar
			if (t == null || !t.isAlive()) { endAttack(); return; }
			int duration = (leapsLeft == phase) ? 16 : 6;
			faceDir(flat(t.getPos().subtract(getPos())).normalize());
			if (attackTick == 0) snd(w, SoundEvents.ENTITY_RAVAGER_STEP, 1.5f, 0.5f);
			w.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 0.1, getZ(), 3, 0.7, 0.05, 0.7, 0.03);
			if (attackTick >= duration) {
				leapStart = getPos();
				leapEnd = new Vec3d(t.getX(), t.getY(), t.getZ());
				leapHeight = 6.0 + leapStart.distanceTo(leapEnd) * 0.15;
				leapStage = 1;
				attackTick = -1;
				playClip(CLIP_SALTO, 26);
				snd(w, SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 1.5f, 0.5f);
			}
			return;
		}
		if (leapStage == 1) { // vuelo en arco
			final int total = 26;
			double f = (attackTick + 1) / (double) total;
			double x = MathHelper.lerp(f, leapStart.x, leapEnd.x);
			double z = MathHelper.lerp(f, leapStart.z, leapEnd.z);
			double y = MathHelper.lerp(f, leapStart.y, leapEnd.y) + 4.0 * leapHeight * f * (1.0 - f);
			refreshPositionAndAngles(x, y, z, getYaw(), getPitch());
			setVelocity(Vec3d.ZERO);
			fallDistance = 0;
			w.spawnParticles(ParticleTypes.FLAME, x, y + 0.5, z, 4, 0.4, 0.4, 0.4, 0.02);
			w.spawnParticles(ParticleTypes.CLOUD, x, y, z, 2, 0.3, 0.1, 0.3, 0.01);
			if (attackTick + 1 >= total) {
				leapStage = 2;
				shockTick = 0;
				hitSet.clear();
				attackTick = -1;
				snd(w, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.6f, 0.7f);
				snd(w, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.8f, 1.2f);
				w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, x, y + 0.5, z, 1, 0, 0, 0, 0);
			}
			return;
		}
		// Onda expansiva: anillo que crece; se esquiva SALTANDO justo cuando llega
		double r = 1.5 + shockTick * 1.3;
		BlockState below = w.getBlockState(getBlockPos().down());
		if (below.isAir()) below = Blocks.STONE.getDefaultState();
		ringParticles(w, new BlockStateParticleEffect(ParticleTypes.BLOCK, below), getPos().add(0, 0.15, 0), r, (int) (r * 8), 0.0);
		ringParticles(w, ParticleTypes.CLOUD, getPos().add(0, 0.3, 0), r, (int) (r * 3), 0.02);
		double gy = getY();
		for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(r + 2, 3, r + 2),
				pl -> validTarget(pl) && !hitSet.contains(pl.getUuid()))) {
			double dist = Math.hypot(p.getX() - getX(), p.getZ() - getZ());
			if (Math.abs(dist - r) <= 1.6 && p.getY() < gy + 1.4) {
				hitSet.add(p.getUuid());
				hitPlayer(w, p, HEARTS_LEAP, 1.8, 0.55);
			}
		}
		shockTick++;
		if (shockTick >= 14) {
			if (--leapsLeft > 0 && t != null && t.isAlive()) {
				leapStage = 0;
				attackTick = -1;
			} else {
				endAttack();
			}
		}
	}

	// =====================================================================
	//  ATAQUE 3: ATAQUE RAPIDO (6 golpes en abanico, pega a todos los cercanos)
	// =====================================================================
	private void flurry(ServerWorld w) {
		LivingEntity t = getTarget();
		if (t != null && t.isAlive()) {
			dir = flat(t.getPos().subtract(getPos())).normalize();
			faceDir(dir);
		}
		// cada golpe del abanico reproduce la animacion "golpe" 2-3 ticks antes de pegar
		if (attackTick >= 4 && (attackTick - 4) % 4 == 0 && (attackTick - 4) / 4 < 6) playClip(CLIP_GOLPE, 6);
		if (attackTick < 6) {
			if (attackTick == 0) snd(w, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.8f);
			w.spawnParticles(ParticleTypes.CRIT, getX() + dir.x, getY() + 1.6, getZ() + dir.z, 3, 0.3, 0.3, 0.3, 0.1);
			return;
		}
		int n = attackTick - 6;
		if (n % 4 == 0 && n / 4 < 6) {
			swingHand(Hand.MAIN_HAND);
			snd(w, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.9f + 0.05f * (n / 4));
			w.spawnParticles(ParticleTypes.SWEEP_ATTACK, getX() + dir.x * 1.8, getY() + 1.3, getZ() + dir.z * 1.8, 1, 0, 0, 0, 0);
			// pequeno avance hacia el objetivo en cada golpe
			if (t != null && distanceTo(t) > 2.5) {
				setVelocity(dir.x * 0.55, getVelocity().y, dir.z * 0.55);
				velocityModified = true;
			}
			for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(3.4, 0.6, 3.4), this::validTarget)) {
				Vec3d to = flat(p.getPos().subtract(getPos()));
				if (to.lengthSquared() < 0.0001 || to.normalize().dotProduct(dir) > -0.2) {
					hitPlayer(w, p, HEARTS_MELEE, 0.5, 0.15);
				}
			}
		}
		if (attackTick >= 34) endAttack();
	}

	// =====================================================================
	//  ATAQUE 4 (fase 2+): PILARES - marca la posicion de CADA jugador y explota
	// =====================================================================
	private void pillars(ServerWorld w) {
		LivingEntity t = getTarget();
		if (t != null) faceDir(flat(t.getPos().subtract(getPos())).normalize());

		if (attackTick == 0) {
			pillars.clear();
			snd(w, SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, 1.5f, 0.7f);
			for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(40), this::validTarget)) {
				// Explosiones apiladas justo encima del jugador
				Vec3d at = groundPos(w, p.getPos());
				for (int i = 0; i < Math.max(1, PILLAR_STACK[phase - 1]); i++) pillars.add(at);
				if (phase >= 2) { // pilares extra alrededor para cortar la huida
					for (int i = 0; i < 2; i++) {
						Vec3d off = new Vec3d(random.nextDouble() * 10 - 5, 0, random.nextDouble() * 10 - 5);
						pillars.add(groundPos(w, p.getPos().add(off)));
					}
				}
			}
		}
		if (attackTick < 34) {
			if (attackTick % 2 == 0) {
				double growth = 0.4 + 2.0 * (attackTick / 34.0);
				for (int pi = 0; pi < pillars.size(); pi++) {
					Vec3d c = pillars.get(pi);
					if (pi > 0 && pillars.get(pi - 1) == c) continue; // apiladas: se dibuja una sola vez
					ringParticles(w, ParticleTypes.SOUL_FIRE_FLAME, c.add(0, 0.1, 0), 2.5, 18, 0.0);
					w.spawnParticles(ParticleTypes.FLAME, c.x, c.y + 0.1, c.z, 3, growth * 0.3, 0.05, growth * 0.3, 0.01);
				}
			}
		} else if (attackTick == 34) {
			snd(w, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.2f, 0.9f);
			for (int pi = 0; pi < pillars.size(); pi++) {
				Vec3d c = pillars.get(pi);
				boolean repeat = pi > 0 && pillars.get(pi - 1) == c; // apiladas: efectos una sola vez, dano en cada una
				if (!repeat) {
					for (int h = 0; h < 9; h++) {
						w.spawnParticles(ParticleTypes.FLAME, c.x, c.y + h, c.z, 8, 0.5, 0.0, 0.5, 0.05);
					}
					w.spawnParticles(ParticleTypes.EXPLOSION, c.x, c.y + 1, c.z, 2, 0.8, 0.5, 0.8, 0.0);
				}
				for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, new Box(c.x - 2.6, c.y - 1, c.z - 2.6, c.x + 2.6, c.y + 3.5, c.z + 2.6), this::validTarget)) {
					if (Math.hypot(p.getX() - c.x, p.getZ() - c.z) <= 2.6) {
						hitPlayer(w, p, HEARTS_EXPLOSION, 0.4, 0.9);
					}
				}
			}
		} else if (attackTick >= 44) {
			if (--wavesLeft > 0) {
				attackTick = -1; // segunda oleada (fase 3)
			} else {
				endAttack();
			}
		}
	}

	// =====================================================================
	//  ATAQUE 5 (fase 3): TORBELLINO - gira, atrae a todos y los lanza
	// =====================================================================
	private void whirl(ServerWorld w) {
		float yaw = getYaw() + 40f;
		setYaw(yaw); setBodyYaw(yaw); setHeadYaw(yaw);

		if (attackTick < 10) {
			if (attackTick == 0) snd(w, SoundEvents.ENTITY_RAVAGER_ROAR, 1.5f, 0.8f);
			ringParticles(w, ParticleTypes.CLOUD, getPos().add(0, 0.2, 0), 3 + attackTick * 0.3, 16, 0.02);
			return;
		}
		if (attackTick < 60) {
			double a = Math.toRadians(yaw);
			for (int i = 0; i < 3; i++) {
				double ang = a + i * (Math.PI * 2 / 3);
				w.spawnParticles(ParticleTypes.SWEEP_ATTACK, getX() + Math.cos(ang) * 3.5, getY() + 1.2, getZ() + Math.sin(ang) * 3.5, 1, 0, 0, 0, 0);
			}
			for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(12, 3, 12), this::validTarget)) {
				double dist = Math.hypot(p.getX() - getX(), p.getZ() - getZ());
				if (dist > 3.0) {
					Vec3d pull = flat(getPos().subtract(p.getPos())).normalize().multiply(0.12);
					p.addVelocity(pull.x, 0, pull.z);
					p.velocityModified = true;
				}
				if (attackTick % 4 == 0 && dist <= 4.4) {
					hitPlayer(w, p, HEARTS_WHIRL_TICK, 0.3, 0.1);
				}
			}
			if (attackTick % 6 == 0) snd(w, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.7f);
		} else if (attackTick == 60) {
			snd(w, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.6f, 0.6f);
			w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 1, getZ(), 1, 0, 0, 0, 0);
			ringParticles(w, ParticleTypes.FLAME, getPos().add(0, 0.3, 0), 6, 40, 0.1);
			for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(10, 3, 10), this::validTarget)) {
				hitPlayer(w, p, HEARTS_WHIRL_FINAL, 2.0, 0.7);
			}
		} else if (attackTick >= 72) {
			endAttack();
		}
	}

	// =====================================================================
	//  ATAQUE 6 (fase 2+): INVOCAR ESBIRROS (esqueletos oscuro / consumido / fantasma)
	// =====================================================================
	private int countMinions(ServerWorld w) {
		return w.getEntitiesByClass(MinionEntity.class, getBoundingBox().expand(48), Entity::isAlive).size();
	}

	private void summon(ServerWorld w) {
		LivingEntity t = getTarget();
		if (t != null) faceDir(flat(t.getPos().subtract(getPos())).normalize());

		if (attackTick == 0) {
			pillars.clear();
			int amount = Math.min(MINION_BATCH[phase - 1], MINION_CAP[phase - 1] - countMinions(w));
			for (int i = 0; i < amount; i++) {
				double a = random.nextDouble() * Math.PI * 2;
				double r = 4 + random.nextDouble() * 3;
				pillars.add(groundPos(w, getPos().add(Math.cos(a) * r, 0, Math.sin(a) * r)));
			}
			snd(w, SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, 1.5f, 0.6f);
		}
		if (attackTick < 40) {
			if (attackTick % 2 == 0) {
				for (Vec3d c : pillars) {
					ringParticles(w, ParticleTypes.SOUL_FIRE_FLAME, c.add(0, 0.1, 0), 1.2, 12, 0.0);
					w.spawnParticles(ParticleTypes.SOUL, c.x, c.y + 0.2 + attackTick * 0.04, c.z, 2, 0.2, 0.1, 0.2, 0.02);
				}
			}
		} else if (attackTick == 40) {
			snd(w, SoundEvents.ENTITY_WITHER_SPAWN, 0.6f, 1.6f);
			List<EntityType<MinionEntity>> kinds = new ArrayList<>();
			kinds.add(BossMod.MINION_OSCURO);
			kinds.add(BossMod.MINION_CONSUMIDO);
			if (phase >= 3) kinds.add(BossMod.MINION_FANTASMA);
			for (Vec3d c : pillars) {
				MinionEntity m = kinds.get(random.nextInt(kinds.size())).create(w, SpawnReason.MOB_SUMMONED);
				if (m == null) continue;
				m.refreshPositionAndAngles(c.x, c.y, c.z, random.nextFloat() * 360f, 0f);
				m.setBossId(getUuid());
				if (t != null) m.setTarget(t);
				w.spawnEntityAndPassengers(m);
				w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y + 1, c.z, 20, 0.4, 0.8, 0.4, 0.05);
				w.spawnParticles(ParticleTypes.EXPLOSION, c.x, c.y + 0.5, c.z, 1, 0, 0, 0, 0);
			}
		} else if (attackTick >= 52) {
			endAttack();
		}
	}

	// =====================================================================
	//  ATAQUE 7 (fase 2+): LLUVIA DE METEOROS - marcas rojas, caen escalonados
	// =====================================================================
	private void meteors(ServerWorld w) {
		LivingEntity t = getTarget();
		if (t != null) faceDir(flat(t.getPos().subtract(getPos())).normalize());

		if (attackTick == 0) {
			meteors.clear();
			meteorImpact.clear();
			snd(w, SoundEvents.ENTITY_WITHER_SHOOT, 1.5f, 0.5f);
			List<PlayerEntity> players = w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(40), this::validTarget);
			int count = phase == 2 ? 8 : 14;
			for (int i = 0; i < count; i++) {
				Vec3d center = players.isEmpty() ? getPos() : players.get(random.nextInt(players.size())).getPos();
				// 1 de cada 3 cae casi directo sobre el jugador, el resto alrededor
				double spread = (i % 3 == 0) ? 0.5 : 8.0;
				Vec3d off = new Vec3d((random.nextDouble() * 2 - 1) * spread, 0, (random.nextDouble() * 2 - 1) * spread);
				meteors.add(groundPos(w, center.add(off)));
				meteorImpact.add(30 + i * 3);
			}
		}

		boolean pending = false;
		for (int i = 0; i < meteors.size(); i++) {
			int impact = meteorImpact.get(i);
			if (attackTick > impact) continue;
			pending = true;
			Vec3d c = meteors.get(i);
			if (attackTick % 2 == 0) {
				ringParticles(w, ParticleTypes.FLAME, c.add(0, 0.1, 0), 2.2, 12, 0.0);
			}
			if (attackTick >= impact - 14 && attackTick < impact) {
				double fall = (impact - attackTick);
				w.spawnParticles(ParticleTypes.FLAME, c.x, c.y + fall, c.z, 4, 0.3, 0.3, 0.3, 0.02);
				w.spawnParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + fall, c.z, 2, 0.3, 0.3, 0.3, 0.01);
			}
			if (attackTick == impact) {
				sndAt(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);
				w.spawnParticles(ParticleTypes.EXPLOSION, c.x, c.y + 1, c.z, 2, 0.6, 0.4, 0.6, 0.0);
				w.spawnParticles(ParticleTypes.FLAME, c.x, c.y + 0.5, c.z, 25, 0.8, 0.5, 0.8, 0.1);
				for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class,
						new Box(c.x - 2.4, c.y - 1, c.z - 2.4, c.x + 2.4, c.y + 3.0, c.z + 2.4), this::validTarget)) {
					if (Math.hypot(p.getX() - c.x, p.getZ() - c.z) <= 2.4) {
						hitPlayer(w, p, HEARTS_METEOR, 0.5, 0.7);
					}
				}
			}
		}
		if (!pending) endAttack();
	}

	// =====================================================================
	//  ATAQUE 8: ERUPCIONES - linea de explosiones que corre hacia ti (fase 3: abanico de 3)
	//  Se esquiva moviendose de lado.
	// =====================================================================
	private static Vec3d rotated(Vec3d d, double angle) {
		double cos = Math.cos(angle), sin = Math.sin(angle);
		return new Vec3d(d.x * cos - d.z * sin, 0, d.x * sin + d.z * cos);
	}

	private void eruption(ServerWorld w) {
		LivingEntity t = getTarget();
		double[] angles = phase >= 3 ? new double[]{-0.45, 0.0, 0.45} : new double[]{0.0};

		if (attackTick < 22) {
			if (t != null && attackTick < 16) {
				dir = flat(t.getPos().subtract(getPos())).normalize();
				faceDir(dir);
			}
			if (attackTick == 0) snd(w, SoundEvents.ENTITY_RAVAGER_ROAR, 1.2f, 0.7f);
			if (attackTick % 2 == 0) {
				for (double a : angles) {
					Vec3d d = rotated(dir, a);
					for (int i = 2; i <= 26; i += 2) {
						Vec3d c = groundPos(w, getPos().add(d.multiply(i)).add(0, 1, 0));
						w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y + 0.1, c.z, 1, 0.15, 0.0, 0.15, 0.0);
					}
				}
			}
			return;
		}

		int n = attackTick - 22;
		double dist = 2.0 + n * 1.1;
		if (dist > 26) {
			endAttack();
			return;
		}
		for (double a : angles) {
			Vec3d d = rotated(dir, a);
			Vec3d c = groundPos(w, getPos().add(d.multiply(dist)).add(0, 1, 0));
			for (int h = 0; h < 4; h++) {
				w.spawnParticles(ParticleTypes.FLAME, c.x, c.y + h, c.z, 4, 0.4, 0.0, 0.4, 0.04);
			}
			w.spawnParticles(ParticleTypes.EXPLOSION, c.x, c.y + 0.5, c.z, 1, 0.3, 0.2, 0.3, 0.0);
			if (n % 3 == 0) sndAt(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 0.6f, 1.3f);
			for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class,
					new Box(c.x - 2.0, c.y - 1, c.z - 2.0, c.x + 2.0, c.y + 3.0, c.z + 2.0),
					pl -> validTarget(pl) && !hitSet.contains(pl.getUuid()))) {
				if (Math.hypot(p.getX() - c.x, p.getZ() - c.z) <= 2.0) {
					hitSet.add(p.getUuid());
					hitPlayer(w, p, HEARTS_ERUPTION, 0.5, 0.8);
				}
			}
		}
	}

	// =====================================================================
	//  ATAQUE 9 (fase 2+): RAYO DE SOMBRA - haz que barre el suelo (fase 3: dos haces en cruz)
	//  Se esquiva SALTANDO el haz o corriendo por delante del barrido.
	// =====================================================================
	private double beamAngle;

	private void beam(ServerWorld w) {
		final int charge = 34;
		final int fire = 56;
		LivingEntity t = getTarget();
		int beams = phase >= 3 ? 2 : 1;
		if (attackTick == 0) {
			Vec3d to = (t != null) ? flat(t.getPos().subtract(getPos())).normalize() : new Vec3d(0, 0, 1);
			beamAngle = Math.atan2(to.z, to.x) - 1.0; // empieza a un lado del jugador y barre hacia el
			snd(w, SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, 2.0f, 0.7f);
		}
		faceDir(new Vec3d(Math.cos(beamAngle), 0, Math.sin(beamAngle)));
		double sweep = phase >= 3 ? 0.052 : 0.038; // radianes por tick
		Vec3d eye = getPos().add(0, 2.4, 0);

		if (attackTick < charge) {
			// carga: particulas succionadas hacia el pecho + lineas de aviso
			w.spawnParticles(ParticleTypes.REVERSE_PORTAL, eye.x, eye.y, eye.z, 10, 2.2, 2.0, 2.2, 0.08);
			if (attackTick % 2 == 0) w.spawnParticles(ParticleTypes.SCULK_SOUL, eye.x, eye.y, eye.z, 2, 0.4, 0.4, 0.4, 0.03);
			double g = attackTick / (double) charge;
			ringParticles(w, ParticleTypes.DRAGON_BREATH, getPos().add(0, 0.2, 0), 1.0 + (1.0 - g) * 4.0, 20, 0.0);
			if (attackTick % 3 == 0) {
				for (int k = 0; k < beams; k++) {
					double a = beamAngle + k * Math.PI;
					for (double i = 2; i <= 26; i += 1.5) {
						w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX() + Math.cos(a) * i, getY() + 0.15, getZ() + Math.sin(a) * i, 1, 0.05, 0, 0.05, 0);
					}
				}
			}
			if (attackTick == charge - 6) snd(w, SoundEvents.ENTITY_WARDEN_ROAR, 1.6f, 1.3f);
			return;
		}
		if (attackTick < charge + fire) {
			if (attackTick == charge) snd(w, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 2.0f, 0.8f);
			if (attackTick % 4 == 0) snd(w, SoundEvents.BLOCK_BEACON_AMBIENT, 1.4f, 1.6f);
			if (attackTick % 6 == 0) hitSet.clear(); // el haz puede golpear de nuevo cada 6 ticks
			beamAngle += sweep;
			w.spawnParticles(ParticleTypes.FLASH, eye.x, eye.y, eye.z, 1, 0, 0, 0, 0);
			for (int k = 0; k < beams; k++) {
				double a = beamAngle + k * Math.PI;
				double dx = Math.cos(a), dz = Math.sin(a);
				for (double i = 1.5; i <= 28; i += 1.1) {
					double px = getX() + dx * i, pz = getZ() + dz * i;
					double py = groundPos(w, new Vec3d(px, getY() + 1, pz)).y + 0.4;
					w.spawnParticles(ParticleTypes.DRAGON_BREATH, px, py, pz, 2, 0.12, 0.2, 0.12, 0.0);
					w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 1, 0.1, 0.1, 0.1, 0.01);
					if (((int) (i / 1.1) + attackTick) % 5 == 0) w.spawnParticles(ParticleTypes.END_ROD, px, py + 0.3, pz, 1, 0.05, 0.3, 0.05, 0.02);
				}
				w.spawnParticles(ParticleTypes.EXPLOSION, getX() + dx * 28, getY() + 0.3, getZ() + dz * 28, 1, 0.4, 0.2, 0.4, 0);
			}
			for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(30, 4, 30),
					pl -> validTarget(pl) && !hitSet.contains(pl.getUuid()))) {
				Vec3d v = flat(p.getPos().subtract(getPos()));
				for (int k = 0; k < beams; k++) {
					double a = beamAngle + k * Math.PI;
					Vec3d d = new Vec3d(Math.cos(a), 0, Math.sin(a));
					double along = v.dotProduct(d);
					if (along < 0 || along > 28) continue;
					double side = v.subtract(d.multiply(along)).length();
					if (side <= 1.3 && p.getY() < getY() + 1.4) { // saltando el haz se esquiva
						hitSet.add(p.getUuid());
						hitPlayer(w, p, HEARTS_BEAM, 0.5, 0.45);
						break;
					}
				}
			}
			return;
		}
		if (attackTick >= charge + fire + 8) endAttack();
	}

	// =====================================================================
	//  ATAQUE 10 (fase 2+): SINGULARIDAD - esfera de vacio que arrastra y explota (fase 3: dos)
	//  Hay que huir del radio de succion antes de que explote.
	// =====================================================================
	private final List<Vec3d> orbs = new ArrayList<>();

	private void singularity(ServerWorld w) {
		final int appear = 24;
		final int pull = 56;
		LivingEntity t = getTarget();
		if (t != null) faceDir(flat(t.getPos().subtract(getPos())).normalize());

		if (attackTick == 0) {
			orbs.clear();
			List<PlayerEntity> players = w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(40), this::validTarget);
			int count = phase >= 3 ? 2 : 1;
			for (int i = 0; i < count; i++) {
				Vec3d base = (t != null && i == 0) ? t.getPos()
						: players.isEmpty() ? getPos() : players.get(random.nextInt(players.size())).getPos();
				Vec3d off = (i == 0) ? Vec3d.ZERO : new Vec3d(random.nextDouble() * 10 - 5, 0, random.nextDouble() * 10 - 5);
				orbs.add(groundPos(w, base.add(off)).add(0, 1.8, 0));
			}
			snd(w, SoundEvents.ENTITY_WITHER_SPAWN, 1.2f, 0.5f);
		}

		for (Vec3d c : orbs) {
			Vec3d ground = new Vec3d(c.x, c.y - 1.8, c.z);
			if (attackTick < appear) {
				// aparicion: circulo de aviso y el nucleo creciendo
				double g = attackTick / (double) appear;
				ringParticles(w, ParticleTypes.SOUL_FIRE_FLAME, ground.add(0, 0.1, 0), 8.0, 36, 0.0);
				w.spawnParticles(ParticleTypes.DRAGON_BREATH, c.x, c.y, c.z, (int) (4 + 12 * g), 0.3 + g * 0.5, 0.3 + g * 0.5, 0.3 + g * 0.5, 0.01);
			} else if (attackTick < appear + pull) {
				int n = attackTick - appear;
				double g = n / (double) pull;
				// nucleo oscuro + espiral que cae hacia adentro
				w.spawnParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 6, 0.5, 0.5, 0.5, 0.01);
				w.spawnParticles(ParticleTypes.DRAGON_BREATH, c.x, c.y, c.z, 10, 0.7, 0.7, 0.7, 0.01);
				w.spawnParticles(ParticleTypes.SQUID_INK, c.x, c.y, c.z, 4, 0.4, 0.4, 0.4, 0.0);
				for (int arm = 0; arm < 4; arm++) {
					double a = n * 0.35 + arm * (Math.PI / 2);
					double rr = 8.0 * (1.0 - (n % 14) / 14.0);
					w.spawnParticles(ParticleTypes.PORTAL, c.x + Math.cos(a) * rr, c.y + (rr * 0.2) * Math.sin(a * 2), c.z + Math.sin(a) * rr, 2, 0.1, 0.1, 0.1, 0.0);
					w.spawnParticles(ParticleTypes.REVERSE_PORTAL, c.x + Math.cos(a + 1) * rr, c.y, c.z + Math.sin(a + 1) * rr, 1, 0.05, 0.05, 0.05, 0.0);
				}
				ringParticles(w, ParticleTypes.SOUL_FIRE_FLAME, ground.add(0, 0.1, 0), 8.0 - g * 4.0, 28, 0.0);
				if (n % 10 == 0) sndAt(w, c, SoundEvents.BLOCK_END_PORTAL_FRAME_FILL, 1.6f, 0.5f + (float) g);
				// succion
				for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, new Box(c.x - 9, c.y - 5, c.z - 9, c.x + 9, c.y + 5, c.z + 9), this::validTarget)) {
					Vec3d to = c.subtract(p.getPos().add(0, 1, 0));
					double dist = to.length();
					if (dist < 9 && dist > 0.5) {
						Vec3d pullV = to.normalize().multiply(0.10 + 0.08 * g);
						p.addVelocity(pullV.x, pullV.y * 0.5, pullV.z);
						p.velocityModified = true;
					}
				}
			} else if (attackTick == appear + pull) {
				sndAt(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 2.0f, 0.5f);
				sndAt(w, c, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 1.5f, 0.7f);
				w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 2, 0.8, 0.8, 0.8, 0);
				w.spawnParticles(ParticleTypes.DRAGON_BREATH, c.x, c.y, c.z, 80, 2.5, 2.5, 2.5, 0.12);
				w.spawnParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
				ringParticles(w, ParticleTypes.CLOUD, ground.add(0, 0.3, 0), 5.0, 48, 0.25);
				ringParticles(w, ParticleTypes.SOUL_FIRE_FLAME, ground.add(0, 0.3, 0), 6.5, 48, 0.2);
				for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, new Box(c.x - 5, c.y - 5, c.z - 5, c.x + 5, c.y + 5, c.z + 5), this::validTarget)) {
					if (p.getPos().add(0, 1, 0).distanceTo(c) <= 5.0) {
						hitPlayer(w, p, HEARTS_SINGULARITY, 1.6, 0.6);
					}
				}
			}
		}
		if (attackTick >= appear + pull + 10) endAttack();
	}

	// =====================================================================
	//  ATAQUE 11 (fase 3): CADENAS DEL ABISMO - marca a cada jugador, los arrastra hasta el
	//  boss y revienta el suelo a su alrededor. Se esquiva rompiendo linea de vision / alejandose.
	// =====================================================================
	private void pullSlam(ServerWorld w) {
		final int telegraph = 30;
		final int slam = 46;
		LivingEntity t = getTarget();
		if (t != null) faceDir(flat(t.getPos().subtract(getPos())).normalize());
		Vec3d chest = getPos().add(0, 2.2, 0);

		if (attackTick == 0) snd(w, SoundEvents.ENTITY_EVOKER_PREPARE_ATTACK, 2.0f, 0.5f);

		if (attackTick < telegraph) {
			if (attackTick % 2 == 0) {
				for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(34), this::validTarget)) {
					Vec3d target = p.getPos().add(0, 1, 0);
					Vec3d seg = target.subtract(chest);
					int steps = (int) Math.max(6, seg.length() * 1.4);
					for (int i = 0; i <= steps; i += 2) {
						Vec3d pt = chest.add(seg.multiply(i / (double) steps));
						w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, pt.x, pt.y, pt.z, 1, 0.03, 0.03, 0.03, 0.0);
					}
					ringParticles(w, ParticleTypes.DRAGON_BREATH, p.getPos().add(0, 0.1, 0), 1.2, 14, 0.0);
				}
			}
			w.spawnParticles(ParticleTypes.REVERSE_PORTAL, chest.x, chest.y, chest.z, 8, 1.6, 1.4, 1.6, 0.06);
			// anillo de aviso del impacto
			if (attackTick % 4 == 0) ringParticles(w, ParticleTypes.FLAME, getPos().add(0, 0.15, 0), 6.0, 36, 0.0);
		} else if (attackTick == telegraph) {
			snd(w, SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 2.0f, 0.4f);
			snd(w, SoundEvents.BLOCK_CHAIN_BREAK, 2.0f, 0.5f);
			for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(34), this::validTarget)) {
				Vec3d pull = flat(getPos().subtract(p.getPos()));
				double dist = pull.length();
				if (dist > 3.0) {
					Vec3d v = pull.normalize().multiply(Math.min(2.2, 0.6 + dist * 0.09));
					p.setVelocity(v.x, 0.45, v.z);
					p.velocityModified = true;
					p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 2));
				}
				Vec3d seg = p.getPos().add(0, 1, 0).subtract(chest);
				int steps = (int) Math.max(6, seg.length() * 2);
				for (int i = 0; i <= steps; i++) {
					Vec3d pt = chest.add(seg.multiply(i / (double) steps));
					w.spawnParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0.02);
				}
			}
		} else if (attackTick == slam) {
			sndAt(w, getPos(), SoundEvents.ENTITY_GENERIC_EXPLODE, 2.0f, 0.5f);
			snd(w, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 1.6f, 0.8f);
			w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 0.5, getZ(), 2, 1.0, 0.2, 1.0, 0);
			BlockState below = w.getBlockState(getBlockPos().down());
			if (below.isAir()) below = Blocks.STONE.getDefaultState();
			for (int k = 1; k <= 3; k++) {
				ringParticles(w, new BlockStateParticleEffect(ParticleTypes.BLOCK, below), getPos().add(0, 0.2, 0), k * 2.0, k * 24, 0.0);
				ringParticles(w, ParticleTypes.SOUL_FIRE_FLAME, getPos().add(0, 0.3, 0), k * 2.0, k * 20, 0.15);
			}
			w.spawnParticles(ParticleTypes.DRAGON_BREATH, getX(), getY() + 1, getZ(), 60, 3.0, 1.2, 3.0, 0.1);
			for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(6.5, 3, 6.5), this::validTarget)) {
				if (Math.hypot(p.getX() - getX(), p.getZ() - getZ()) <= 6.5) {
					hitPlayer(w, p, HEARTS_SLAM, 1.4, 0.7);
				}
			}
		} else if (attackTick >= slam + 14) {
			endAttack();
		}
	}

	// =====================================================================
	//  GOLPE NORMAL (el que usa el goal de melee) 
	// =====================================================================
	@Override
	public boolean tryAttack(ServerWorld world, Entity target) {
		if (target instanceof PlayerEntity p) {
			swingHand(Hand.MAIN_HAND);
			playClip(CLIP_GOLPE, 14);
			hitPlayer(world, p, HEARTS_MELEE, 0.8, 0.25);
			return true;
		}
		return super.tryAttack(world, target);
	}

	/** Dano comun a todos los ataques. Si el jugador bloquea con escudo, se le desactiva 5 s. */
	private void hitPlayer(ServerWorld w, PlayerEntity p, double hearts, double knockback, double up) {
		boolean blocking = p.isBlocking();
		ItemStack shield = p.getActiveItem();
		float dmg = (float) (hearts * 2.0 * DAMAGE_MULT[phase - 1]);
		p.timeUntilRegen = 0; // el boss controla el ritmo: ignora los i-frames del jugador
		p.damage(w, w.getDamageSources().mobAttack(this), dmg);

		if (blocking && !shield.isEmpty()) {
			p.getItemCooldownManager().set(shield, SHIELD_DISABLE_TICKS);
			p.clearActiveItem();
			w.sendEntityStatus(p, (byte) 30); // sonido/animacion de escudo roto
		}
		p.takeKnockback(knockback, getX() - p.getX(), getZ() - p.getZ());
		p.addVelocity(0, up, 0);
		p.velocityModified = true;
	}

	// =====================================================================
	//  UTILIDADES
	// =====================================================================
	private boolean validTarget(PlayerEntity p) {
		return p.isAlive() && !p.isSpectator();
	}

	private static Vec3d flat(Vec3d v) {
		return new Vec3d(v.x, 0, v.z);
	}

	private void faceDir(Vec3d d) {
		if (d.lengthSquared() < 0.0001) return;
		float yaw = (float) (MathHelper.atan2(d.z, d.x) * 180.0 / Math.PI) - 90.0f;
		setYaw(yaw);
		setBodyYaw(yaw);
		setHeadYaw(yaw);
	}

	private Vec3d groundPos(ServerWorld w, Vec3d pos) {
		BlockPos.Mutable m = new BlockPos.Mutable(pos.x, pos.y, pos.z);
		int steps = 0;
		while (steps < 12 && m.getY() > w.getBottomY() && w.getBlockState(m).isAir()) {
			m.move(0, -1, 0);
			steps++;
		}
		double y = w.getBlockState(m).isAir() ? pos.y : m.getY() + 1.0;
		return new Vec3d(pos.x, y, pos.z);
	}

	private void ringParticles(ServerWorld w, ParticleEffect effect, Vec3d c, double r, int points, double speed) {
		points = Math.max(points, 8);
		for (int i = 0; i < points; i++) {
			double a = (Math.PI * 2 * i) / points;
			w.spawnParticles(effect, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, 1, 0, 0.15, 0, speed);
		}
	}

	private void snd(ServerWorld w, SoundEvent sound, float vol, float pitch) {
		w.playSound(null, getX(), getY(), getZ(), sound, SoundCategory.HOSTILE, vol, pitch);
	}

	private void snd(ServerWorld w, RegistryEntry<SoundEvent> sound, float vol, float pitch) {
		snd(w, sound.value(), vol, pitch);
	}

	private void sndAt(ServerWorld w, Vec3d c, SoundEvent sound, float vol, float pitch) {
		w.playSound(null, c.x, c.y, c.z, sound, SoundCategory.HOSTILE, vol, pitch);
	}

	private void sndAt(ServerWorld w, Vec3d c, RegistryEntry<SoundEvent> sound, float vol, float pitch) {
		sndAt(w, c, sound.value(), vol, pitch);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_IRON_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_IRON_GOLEM_DEATH;
	}

	@Override
	public boolean canImmediatelyDespawn(double distanceSquared) {
		return false;
	}

	// =====================================================================
	//  GUARDADO
	// =====================================================================
	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putInt("BossPhase", phase);
		nbt.putDouble("BossHp", hp);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		phase = MathHelper.clamp(nbt.contains("BossPhase") ? nbt.getInt("BossPhase") : 1, 1, 3);
		maxHp = PHASE_HEARTS[phase - 1] * 2;
		hp = nbt.contains("BossHp") ? nbt.getDouble("BossHp") : maxHp;
		getAttributeInstance(EntityAttributes.MOVEMENT_SPEED).setBaseValue(SPEED[phase - 1]);
		updateBar();
	}
}
