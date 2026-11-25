package com.igneko.aidirector.entity.infected;

import com.igneko.aidirector.core.combat.StaggerHandler;
import com.igneko.aidirector.core.survivor.PinService;
import com.igneko.aidirector.core.survivor.PinType;
import com.igneko.aidirector.registry.ModSounds;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import org.joml.Vector3f;
import software.bernie.geckolib.core.animation.RawAnimation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Acechador: depredador agazapado que salta sobre su presa y la inmoviliza en el suelo, desgarrándola cada
 * medio segundo. Un salto desde gran altura (≥ 15 bloques por encima) causa daño extra.
 *
 * <p>Salta desde hasta {@value #LEAP_RANGE} bloques con una trayectoria balística calculada para caer
 * justo donde estará la presa, y la corrige en el aire. Si falla, vuelve a intentarlo enseguida: hasta
 * {@value #LEAP_CHAIN} saltos seguidos; tras el tercer fallo descansa {@value #CHAIN_COOLDOWN} ticks.
 * Se libera matándolo o empujándolo; también se le puede derribar en pleno salto.
 */
public class LurkerEntity extends SpecialInfectedEntity implements PinService.Pinner {

    public static final int STATE_IDLE = 0, STATE_CROUCH = 1, STATE_LEAP = 2, STATE_PINNING = 3;

    /** Distancia máxima (horizontal) desde la que salta. */
    public static final double LEAP_RANGE = 7.0;
    /** Saltos seguidos antes del descanso, y lo que dura el descanso (10 s). */
    public static final int LEAP_CHAIN = 3, CHAIN_COOLDOWN = 200;
    private static final int CROUCH_TICKS = 9, RETRY_CROUCH_TICKS = 5;
    /** Tras soltar a una presa (o que lo empujen) espera un poco antes de volver a cazar. */
    private static final int RELEASE_COOLDOWN = 40;
    /** Gravedad del salto (algo mayor que la normal: saltos rápidos y tensos). */
    private static final double LEAP_GRAVITY = 0.09;
    /** Velocidad horizontal del salto (bloques/tick) y límites del tiempo de vuelo. */
    private static final double LEAP_SPEED = 0.85;
    private static final int MIN_FLIGHT = 6, MAX_FLIGHT = 14;

    private int cooldown = 20;
    private int stateTicks;
    private double leapStartY;
    /** Saltos fallidos seguidos. */
    private int misses;
    /** Trayectoria planificada del salto en curso. */
    private double leapVx, leapVy, leapVz;
    private int flightTicks;
    /** Cuándo terminó el último salto: si pasa un rato sin saltar, la racha de fallos se olvida. */
    private long lastLeapEnd;

    public LurkerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, new Sounds(ModSounds.LURKER_AMBIENT, ModSounds.LURKER_HURT, ModSounds.LURKER_DEATH, ModSounds.LURKER_SPAWN));
        this.xpReward = 40;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return baseAttributes(50, 0.34, l4d(5));
    }

    @Override
    protected void registerBehaviourGoals() {
        // Se acerca corriendo hasta tener a tiro el salto y ahí acecha; solo pelea cuerpo a cuerpo pegado a
        // la presa o mientras descansa tras fallar tres saltos.
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.3, true) {
            @Override
            public boolean canUse() { return getState() == STATE_IDLE && wantsToChase() && super.canUse(); }
            @Override
            public boolean canContinueToUse() { return getState() == STATE_IDLE && wantsToChase() && super.canContinueToUse(); }
        });
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    /** ¿Debe perseguir (en vez de acechar para saltar)? */
    private boolean wantsToChase() {
        LivingEntity target = getTarget();
        if (target == null) return true;
        double dx = target.getX() - getX(), dz = target.getZ() - getZ(), d2 = dx * dx + dz * dz;
        boolean inLeapRange = d2 <= (LEAP_RANGE - 0.5) * (LEAP_RANGE - 0.5) && d2 >= 2.25;
        return !inLeapRange || cooldown > 60 || !hasLineOfSight(target);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (cooldown > 0) cooldown--;
        stateTicks++;
        switch (getState()) {
            case STATE_PINNING -> tickPinning();
            case STATE_LEAP -> tickLeap();
            case STATE_CROUCH -> tickCrouch();
            default -> tryStartPounce();
        }
    }

    private void tryStartPounce() {
        LivingEntity target = getTarget();
        if (misses > 0 && tickCount - lastLeapEnd > 100) misses = 0;
        if (cooldown > 0 || target == null || !onGround() || !isFreeSurvivor(target)) return;
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double dy = target.getY() - getY();
        // Desde lo alto puede lanzarse desde más abajo de la presa hasta 7 bloques por encima (o por debajo).
        if (horizontal < 1.5 || horizontal > LEAP_RANGE || dy > 3 || dy < -LEAP_RANGE || !hasLineOfSight(target)) return;
        setState(STATE_CROUCH);
        stateTicks = misses > 0 ? CROUCH_TICKS - RETRY_CROUCH_TICKS : 0;
        getNavigation().stop();
        playSound(ModSounds.LURKER_AMBIENT.get(), 1.2f, 0.8f);
    }

    private void tickCrouch() {
        LivingEntity target = getTarget();
        getNavigation().stop();
        if (target == null || !target.isAlive()) {
            setState(STATE_IDLE);
            return;
        }
        getLookControl().setLookAt(target, 60f, 60f);
        if (stateTicks < CROUCH_TICKS) return;

        // Trayectoria balística: tiempo de vuelo según la distancia y punto de caída donde estará la presa.
        double dist = Math.sqrt(distanceToSqr(target.getX(), getY(), target.getZ()));
        flightTicks = (int) Math.max(MIN_FLIGHT, Math.min(MAX_FLIGHT, Math.round(dist / LEAP_SPEED)));
        Vec3 drift = target.getDeltaMovement().multiply(1, 0, 1).scale(flightTicks * 0.85);
        Vec3 aim = target.position().add(drift).add(0, 0.4, 0);
        leapVx = (aim.x - getX()) / flightTicks;
        leapVz = (aim.z - getZ()) / flightTicks;
        // y(t) = y0 + vy·t − g·t²/2  →  vy para caer a la altura de la presa al acabar el vuelo.
        leapVy = (aim.y - getY()) / flightTicks + LEAP_GRAVITY * flightTicks / 2.0;
        faceTowards(aim);
        setDeltaMovement(leapVx, leapVy, leapVz);
        hasImpulse = true;
        leapStartY = getY();
        setState(STATE_LEAP);
        stateTicks = 0;
        level().playSound(null, getX(), getY(), getZ(), ModSounds.LURKER_POUNCE.get(), SoundSource.HOSTILE, 1.6f, 1.0f);
    }

    private void tickLeap() {
        // Un empujón en pleno salto lo derriba ("skeet").
        if (StaggerHandler.isStaggered(this)) {
            endLeap();
            return;
        }
        for (Entity e : level().getEntities(this, getBoundingBox().inflate(0.6))) {
            if (e instanceof ServerPlayer victim && isFreeSurvivor(victim) && PinService.pin(victim, this, PinType.POUNCE)) {
                double fall = leapStartY - getY();
                hurtPinned(victim, 5f + (fall >= 15 ? (float) Math.min(25, fall) : 0f));
                setState(STATE_PINNING);
                stateTicks = 0;
                misses = 0;
                setTarget(victim);
                return;
            }
        }
        // Vuelo guiado: sigue la parábola y, mientras queda vuelo, corrige el rumbo hacia la presa.
        if (stateTicks <= flightTicks + 6 && !horizontalCollision) {
            LivingEntity target = getTarget();
            int remaining = flightTicks - stateTicks;
            if (target != null && target.isAlive() && remaining > 1) {
                double wantX = (target.getX() - getX()) / remaining, wantZ = (target.getZ() - getZ()) / remaining;
                leapVx += (wantX - leapVx) * 0.3;
                leapVz += (wantZ - leapVz) * 0.3;
                double speed = Math.sqrt(leapVx * leapVx + leapVz * leapVz);
                if (speed > 1.3) {
                    leapVx *= 1.3 / speed;
                    leapVz *= 1.3 / speed;
                }
            }
            setDeltaMovement(leapVx, leapVy - LEAP_GRAVITY * stateTicks, leapVz);
        }
        if (stateTicks > 3 && (onGround() || isInWater())) endLeap();
        if (stateTicks > 60) endLeap();
    }

    /** Salto fallido: lo vuelve a intentar enseguida, hasta {@link #LEAP_CHAIN} veces; luego descansa. */
    private void endLeap() {
        setState(STATE_IDLE);
        lastLeapEnd = tickCount;
        misses++;
        if (misses >= LEAP_CHAIN) {
            misses = 0;
            cooldown = CHAIN_COOLDOWN;
        } else {
            cooldown = 2;
        }
    }

    /** Para las pruebas: saltos fallidos seguidos y espera actual. */
    public int misses() {
        return misses;
    }

    public int leapCooldown() {
        return cooldown;
    }

    private void tickPinning() {
        ServerPlayer victim = PinService.victimOf(this);
        if (victim == null) {
            setState(STATE_IDLE);
            cooldown = RELEASE_COOLDOWN;
            return;
        }
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        moveTo(victim.getX(), victim.getY() + 0.15, victim.getZ(), victim.getYRot() + 180f, 30f);
        if (stateTicks % 10 == 0) {
            hurtPinned(victim, 10f);
            level().playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.HOSTILE, 0.7f, 0.6f + random.nextFloat() * 0.3f);
        }
        if (stateTicks % 40 == 0) playSound(ModSounds.LURKER_AMBIENT.get(), 1.0f, 1.2f);
    }

    @Override
    public void onVictimReleased(ServerPlayer victim) {
        setState(STATE_IDLE);
        misses = 0;
        cooldown = RELEASE_COOLDOWN;
        knockback(0.6, victim.getX() - getX(), victim.getZ() - getZ());
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return getState() == STATE_IDLE && super.doHurtTarget(target);
    }

    // ================================================================== GeckoLib

    @Override
    public boolean shouldTrackHead() {
        return getState() != STATE_PINNING && getState() != STATE_LEAP;
    }

    @Override
    protected RawAnimation mainAnimation(boolean moving) {
        switch (getState()) {
            case STATE_PINNING -> { return loop("pin"); }
            case STATE_LEAP -> { return loop("leap"); }
            case STATE_CROUCH -> { return loop("crouch"); }
            default -> { }
        }
        if (!moving) return loop("idle");
        return getDeltaMovement().horizontalDistance() > 0.13 ? loop("run") : loop("walk");
    }

    @Override
    protected boolean hasAttackAnimation() {
        return false;
    }

    // ================================================================== efectos visuales (cliente)

    @Override
    protected void clientEffects() {
        int state = getState();
        if (state == STATE_CROUCH) {
            if (random.nextInt(3) == 0) {
                level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, getBlockStateOn()),
                        getX() + (random.nextDouble() - 0.5) * 0.8, getY() + 0.05, getZ() + (random.nextDouble() - 0.5) * 0.8, 0, 0.05, 0);
            }
            if (tickCount % 12 == 0) {
                Vec3 mouth = getEyePosition().add(getLookAngle().scale(0.45));
                level().addParticle(ParticleTypes.POOF, mouth.x, mouth.y - 0.15, mouth.z, 0, 0.01, 0);
            }
        } else if (state == STATE_LEAP) {
            level().addParticle(TRAIL, getX(), getY() + 0.6, getZ(), 0, 0, 0);
        } else if (state == STATE_PINNING && tickCount % 5 == 0) {
            Vec3 at = position().add(getLookAngle().multiply(0.6, 0, 0.6));
            for (int i = 0; i < 4; i++) {
                level().addParticle(GORE, at.x + (random.nextDouble() - 0.5) * 0.5, at.y + 0.3 + random.nextDouble() * 0.4,
                        at.z + (random.nextDouble() - 0.5) * 0.5, (random.nextDouble() - 0.5) * 0.2, 0.15, (random.nextDouble() - 0.5) * 0.2);
            }
        }
    }

    private static final DustParticleOptions TRAIL = new DustParticleOptions(new Vector3f(0.55f, 0.42f, 0.18f), 1.2f);
    private static final DustParticleOptions GORE = new DustParticleOptions(new Vector3f(0.45f, 0.04f, 0.03f), 1.0f);

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }
}
