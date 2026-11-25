package com.igneko.aidirector.core.survivor;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SurvivorHealthDataTest {

    private static final SurvivorRules R = SurvivorRules.DEFAULTS;
    private static final float EPS = 1e-3f;

    private static void ticks(SurvivorHealthData d, int n) {
        for (int i = 0; i < n; i++) d.tick(R);
    }

    @Test
    void damageIsTakenFromTempHealthFirst() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.applyDamage(R, 60);           // perm 40
        d.usePainPills(R);              // temp 50 → total 90
        assertEquals(50, d.tempHealth(), EPS);
        d.applyDamage(R, 70);           // 50 del temporal, 20 del permanente
        assertEquals(0, d.tempHealth(), EPS);
        assertEquals(20, d.permHealth(), EPS);
    }

    @Test
    void tempHealthIsCappedByMaxMinusPerm() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.applyDamage(R, 20);           // perm 80
        d.usePainPills(R);
        assertEquals(20, d.tempHealth(), EPS);
        assertTrue(d.totalHealth() <= R.maxHealth() + EPS);
    }

    @Test
    void tempHealthDecaysOnePointEveryFiveSeconds() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.applyDamage(R, 60);
        d.usePainPills(R);
        ticks(d, 5 * 20);
        assertEquals(49, d.tempHealth(), 0.01f);
    }

    @Test
    void firstAidRestoresEightyPercentOfMissingAndClearsBlackAndWhite() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.restore(50, 0, SurvivorState.ALIVE, 2, 0, 0, 0, false);
        assertTrue(d.isBlackAndWhite(R));
        d.useFirstAid(R);
        assertEquals(90, d.permHealth(), EPS);
        assertEquals(0, d.incapCount());
        assertFalse(d.isBlackAndWhite(R));
    }

    @Test
    void lethalDamageIncapacitatesUntilThirdStrike() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        for (int strike = 0; strike < R.maxIncaps(); strike++) {
            assertEquals(SurvivorHealthData.Outcome.INCAPACITATED, d.applyDamage(R, 500));
            assertEquals(R.bleedPool(), d.bleedHealth(), EPS);
            d.completeRevive(R);
            assertEquals(1, d.permHealth(), EPS);
            assertEquals(30, d.tempHealth(), EPS);
        }
        assertTrue(d.isBlackAndWhite(R));
        // La caída en Blanco y Negro ya no mata en el acto: deja una muerte aparente de LIMBO_SECONDS.
        assertEquals(SurvivorHealthData.Outcome.LIMBO, d.applyDamage(R, 500));
        assertTrue(d.isLimbo());
        assertFalse(d.isDead());
        assertEquals(SurvivorRules.LIMBO_TICKS, d.limboTicks());
    }

    @Test
    void limboExpiresIntoRealDeathAfterFiveSeconds() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.restore(50, 0, SurvivorState.ALIVE, R.maxIncaps(), 0, 0, 0, false);
        assertEquals(SurvivorHealthData.Outcome.LIMBO, d.applyDamage(R, 500));
        ticks(d, SurvivorRules.LIMBO_TICKS - 1);
        assertTrue(d.isLimbo());
        assertEquals(SurvivorHealthData.Outcome.KILLED, d.tick(R));
        assertTrue(d.isDead());
    }

    @Test
    void limboIgnoresFurtherDamageAndCannotBeRevivedByHand() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.restore(50, 0, SurvivorState.ALIVE, R.maxIncaps(), 0, 0, 0, false);
        d.applyDamage(R, 500);
        assertEquals(SurvivorHealthData.Outcome.NONE, d.applyDamage(R, 500));
        assertEquals(SurvivorHealthData.Outcome.NONE, d.forceIncapacitate(R));
        assertFalse(d.beginRevive(UUID.randomUUID()), "solo el desfibrilador reanima en muerte aparente");
        assertTrue(d.isLimbo());
        assertEquals(0f, d.speedMultiplier(R), 0f);
    }

    @Test
    void defibrillatorBringsLimboBackWithHealthAndNoStrikes() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.restore(50, 0, SurvivorState.ALIVE, R.maxIncaps(), 0, 0, 0, false);
        d.applyDamage(R, 500);
        ticks(d, 40);
        assertTrue(d.reviveFromLimbo(R, 50));
        assertTrue(d.isAlive());
        assertEquals(50, d.permHealth(), EPS);
        assertEquals(0, d.incapCount());
        assertEquals(0, d.limboTicks());
        assertFalse(d.reviveFromLimbo(R, 50), "ya no está en muerte aparente");
    }

    @Test
    void limboSurvivesCopyAndRestoreWithItsClock() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.restore(50, 0, SurvivorState.ALIVE, R.maxIncaps(), 0, 0, 0, false);
        d.applyDamage(R, 500);
        ticks(d, 30);
        SurvivorHealthData copy = new SurvivorHealthData(R);
        copy.copyFrom(d);
        assertTrue(copy.isLimbo());
        assertEquals(d.limboTicks(), copy.limboTicks());
        // El reloj no se reinicia por un restore sin dato de limbo (comandos de depuración).
        d.restore(0, 0, d.state(), d.incapCount(), 0, 0, 0, false);
        assertEquals(copy.limboTicks(), d.limboTicks());
    }

    @Test
    void bleedOutKillsAfterPoolDrains() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.forceIncapacitate(R);
        ticks(d, 299 * 20);
        assertTrue(d.isIncapacitated());
        ticks(d, 2 * 20);
        assertTrue(d.isDead());
    }

    @Test
    void bleedingPausesWhileBeingRevived() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.forceIncapacitate(R);
        assertTrue(d.beginRevive(UUID.randomUUID()));
        ticks(d, 100);
        assertEquals(R.bleedPool(), d.bleedHealth(), EPS);
    }

    @Test
    void reviveTakesFiveSecondsOrHalfWithAdrenaline() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.forceIncapacitate(R);
        UUID reviver = UUID.randomUUID();
        d.beginRevive(reviver);
        int t = 0;
        while (!d.advanceRevive(R, false)) t++;
        assertEquals(99, t);
        assertTrue(d.isAlive());
        assertEquals(1, d.incapCount());

        d.forceIncapacitate(R);
        d.beginRevive(reviver);
        t = 0;
        while (!d.advanceRevive(R, true)) t++;
        assertEquals(49, t);
    }

    @Test
    void secondReviverIsRejected() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.forceIncapacitate(R);
        assertTrue(d.beginRevive(UUID.randomUUID()));
        assertFalse(d.beginRevive(UUID.randomUUID()));
    }

    @Test
    void limpModeFollowsTotalHealth() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        assertEquals(1f, d.speedMultiplier(R), EPS);
        d.applyDamage(R, 61);
        assertEquals(R.limpSpeed(), d.speedMultiplier(R), EPS);
        d.restore(1, 0, SurvivorState.ALIVE, 0, 0, 0, 0, false);
        assertEquals(R.severeLimpSpeed(), d.speedMultiplier(R), EPS);
        d.forceIncapacitate(R);
        assertEquals(0f, d.speedMultiplier(R), EPS);
    }

    @Test
    void pinnedSurvivorCannotMoveAndPinClearsOnDeath() {
        SurvivorHealthData d = new SurvivorHealthData(R);
        d.setPin(42, PinType.POUNCE);
        assertTrue(d.isPinned());
        assertEquals(42, d.pinnerEntityId());
        assertEquals(0f, d.speedMultiplier(R), EPS);
        d.clearPin();
        assertFalse(d.isPinned());
        assertEquals(-1, d.pinnerEntityId());
        assertEquals(1f, d.speedMultiplier(R), EPS);

        d.setPin(7, PinType.CHOKE);
        d.forceDead();
        assertFalse(d.isPinned());
    }
}
