package com.igneko.aidirector.core.laststand;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LastStandScriptTest {

    /** Hombro derecho: 0,29 bloques a la derecha del centro del jugador. */
    private static double[] rightShoulder(LastStandScript.Spot s) {
        double[] f = LastStandScript.dir(s.yaw());
        double rx = -f[1], rz = f[0];
        return new double[]{s.x() + rx * 0.29, s.z() + rz * 0.29};
    }

    @Test
    void twoSurvivorsFaceEachOtherWithRightHandsOnTheSameLine() {
        LastStandScript.Plan plan = LastStandScript.plan(2, 0.5, 64, 0.5, 0, 1);
        assertTrue(plan.hasDap());
        LastStandScript.Spot a = plan.stage().get(0), b = plan.stage().get(1);
        // Se miran: cada uno apunta hacia el otro.
        double[] fa = LastStandScript.dir(a.yaw());
        double abx = b.x() - a.x(), abz = b.z() - a.z(), len = Math.hypot(abx, abz);
        // (desplazados de lado para que las manos derechas coincidan: casi de frente, no exactamente)
        assertTrue((fa[0] * abx + fa[1] * abz) / len > 0.85, "A debería mirar hacia B");
        assertEquals(180, Math.abs(((a.yaw() - b.yaw()) % 360 + 540) % 360 - 180) + 0.0, 0.01);
        // Los hombros derechos quedan alineados en el eje del saludo: los puños se encuentran en el centro.
        double[] la = rightShoulder(a), lb = rightShoulder(b);
        double mx = (a.x() + b.x()) / 2, mz = (a.z() + b.z()) / 2;
        double cross = (la[0] - mx) * (lb[1] - mz) - (la[1] - mz) * (lb[0] - mx);
        assertEquals(0, cross, 1e-6);
        // ...y sobre la línea que une los centros de los dos hombros, que pasa por el punto medio
        assertEquals(0, Math.hypot(la[0] + lb[0] - 2 * mx, la[1] + lb[1] - 2 * mz), 1e-6);
        double[] fb = LastStandScript.dir(b.yaw());
        double along = (la[0] - mx) * fa[0] + (la[1] - mz) * fa[1];
        assertEquals(-0.6, along, 1e-6);
        // Delante de la alarma, hacia la puerta (+z), y sin chocar entre ellos.
        assertTrue(mz > 3.5 && mz < 5.5, "saludo delante de la alarma: " + mz);
        assertTrue(len > 1.0 && len < 1.6, "separación " + len);
    }

    @Test
    void defenseLineFacesTheDoorSideBySide() {
        for (int n = 1; n <= 5; n++) {
            LastStandScript.Plan plan = LastStandScript.plan(n, 0.5, 64, 0.5, 1, 0);
            assertEquals(n, plan.defense().size());
            for (LastStandScript.Spot s : plan.defense()) {
                double[] f = LastStandScript.dir(s.yaw());
                assertEquals(1.0, f[0], 1e-6, "mira hacia la puerta (+x)");
                assertEquals(5.5, s.x(), 1e-6);
            }
            if (n != 2) assertFalse(plan.hasDap());
        }
    }

    @Test
    void yawAndDirectionAgree() {
        for (int deg = -180; deg < 180; deg += 15) {
            double[] d = LastStandScript.dir(deg);
            assertEquals(deg, LastStandScript.yaw(d[0], d[1]), 1e-3);
        }
    }
}
