package com.igneko.aidirector.client.laststand;

import com.igneko.aidirector.core.laststand.LastStandScript;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Planos de la cinemática. Cada plano mueve la cámara de un punto a otro (o la hace girar en espiral
 * alrededor de un punto) con un suavizado, cambiando lo que mira, el ángulo de visión y el giro. Los
 * tiempos son segundos desde el fundido a negro.
 *
 * <ul>
 *   <li><b>Dos supervivientes:</b> espiral descendente alrededor de los dos, contrapicado bajo que gira
 *   mientras levantan el puño, primerísimo plano del choque (con impacto y congelado), plano cenital que
 *   gira, fundido a negro y, ya en la línea con las armas, retrato de frente de cada uno con su nombre, arco
 *   heroico por delante y plano por detrás mirando la puerta.</li>
 *   <li><b>Lobo solitario:</b> la figura pequeña en la sala enorme, órbita heroica con su nombre, primerísimo
 *   plano de la mirada (y saca el arma), contrapicado inclinado y, por detrás, la puerta.</li>
 *   <li><b>Tres o más:</b> plano general, un retrato de cada uno, contrapicado y la puerta.</li>
 * </ul>
 */
final class CinematicShots {

    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double EYE = 1.62;

    /** Posición, ángulos (grados de Minecraft) y campo de visión de la cámara. */
    record Pose(Vec3 pos, float yaw, float pitch, float roll, double fov) {}

    /**
     * Un plano: [t0, t1) de la cámara {@code from}→{@code to} mirando {@code lookFrom}→{@code lookTo}. Si
     * {@code orbit}, la cámara gira alrededor de {@code from} de {@code a0} a {@code a1} grados (0 = hacia la
     * puerta, 90 = al lado), con radio {@code r0}→{@code r1} y altura {@code h0}→{@code h1}.
     */
    record Shot(double t0, double t1, Vec3 from, Vec3 to, Vec3 lookFrom, Vec3 lookTo, double fov0, double fov1,
                float roll0, float roll1, boolean orbit, double a0, double a1, double r0, double r1, double h0, double h1,
                int card) {}

    private CinematicShots() {}

    static List<Shot> build(LastStandClient.Cinematic c) {
        List<Shot> shots = new ArrayList<>();
        Vec3 dir = c.dir, side = c.side;
        int n = c.members.size();
        Vec3 stageMid = Vec3.ZERO, defMid = Vec3.ZERO;
        for (LastStandClient.Member m : c.members) {
            stageMid = stageMid.add(m.stage().scale(1.0 / n));
            defMid = defMid.add(m.defense().scale(1.0 / n));
        }
        Vec3 door = c.door.add(UP.scale(1.4));

        if (n == 1) {
            // ------------------------------------------------ lobo solitario
            Vec3 d = c.members.get(0).defense(), eye = d.add(UP.scale(EYE));
            Vec3 far = d.subtract(dir.scale(11)).add(side.scale(7)).add(UP.scale(5.0));
            shots.add(shot(0, 4.2, far, far, d.add(UP), d.add(UP), 74, 74, 0, 0, -1));
            shots.add(shot(4.2, 7.0, far, d.subtract(dir.scale(9.5)).add(side.scale(5.8)).add(UP.scale(4.4)),
                    d.add(UP), d.add(UP.scale(1.1)), 74, 68, 0, 0, -1));
            shots.add(orbit(7.0, 9.2, d, eye.subtract(UP.scale(0.15)), eye.subtract(UP.scale(0.1)), 58, 54, 0, 0,
                    200, 320, 2.4, 2.4, 1.0, 1.0, 0));
            shots.add(shot(9.2, 10.6, eye.add(dir.scale(0.62)).add(UP.scale(0.02)), eye.add(dir.scale(0.5)).add(UP.scale(0.02)),
                    eye, eye, 30, 26, 0, 0, -1));
            shots.add(shot(10.6, 13.6, d.add(dir.scale(3.4)).add(side.scale(1.3)).add(UP.scale(0.3)),
                    d.add(dir.scale(2.5)).add(side.scale(0.4)).add(UP.scale(0.42)), d.add(UP.scale(1.3)), d.add(UP.scale(1.25)),
                    78, 64, -12, -3, -1));
            shots.add(shot(13.6, 99, d.subtract(dir.scale(1.9)).add(UP.scale(1.85)).add(side.scale(0.55)),
                    d.subtract(dir.scale(1.05)).add(UP.scale(1.75)).add(side.scale(0.4)), door, door, 66, 54, 0, 0, -1));
            return shots;
        }

        double portraitsFrom, portraitsTo;
        if (c.dap) {
            // ------------------------------------------------ dúo
            Vec3 a = c.members.get(0).stage(), b = c.members.get(1).stage();
            Vec3 mid = a.add(b).scale(0.5);
            Vec3 focus = mid.add(UP.scale(1.2));
            // 1. Espiral descendente alrededor de los dos, desde el fondo de la sala.
            shots.add(orbit(0, 4.2, mid, focus, focus, 70, 70, 0, 0, 205, 205, 7.0, 7.0, 4.0, 4.0, -1));
            shots.add(orbit(4.2, 6.0, mid, focus, focus, 70, 58, 0, 0, 205, 145, 7.0, 4.2, 4.0, 2.2, -1));
            // 2. Contrapicado bajo, de perfil (entre ellos y la puerta), que gira mientras levantan el puño.
            shots.add(orbit(6.0, 6.8, mid, mid.add(UP.scale(1.35)), mid.add(UP.scale(1.25)), 60, 50, 4, 0, -18, 12, 2.6, 2.1, 0.55, 0.8, -1));
            // 3. Primerísimo plano del choque (el impacto y el congelado van en el dibujado y en at()).
            Vec3 fists = mid.add(UP.scale(1.12));
            shots.add(shot(6.8, 7.4, fists.add(dir.scale(1.0)).add(UP.scale(0.08)), fists.add(dir.scale(0.82)).add(UP.scale(0.05)),
                    fists, fists, 34, 30, 0, 0, -1));
            // 4. Cenital que gira sobre los dos tras el saludo.
            shots.add(new Shot(7.4, LastStandScript.DIP_HOLD, mid.add(UP.scale(4.6)).add(dir.scale(0.35)),
                    mid.add(UP.scale(4.0)).add(dir.scale(0.3)), mid.add(UP.scale(0.9)), mid.add(UP.scale(0.9)), 64, 70, 0, 25,
                    false, 0, 0, 0, 0, 0, 0, -1));
            portraitsFrom = LastStandScript.DIP_HOLD;
            portraitsTo = 11.8;
        } else {
            // ------------------------------------------------ grupo
            Vec3 wideFrom = stageMid.subtract(dir.scale(8.5)).add(side.scale(6.5)).add(UP.scale(4.2));
            shots.add(shot(0, 4.2, wideFrom, wideFrom, stageMid.add(UP.scale(1.2)), stageMid.add(UP.scale(1.2)), 70, 70, 0, 0, -1));
            shots.add(shot(4.2, 6.6, wideFrom, stageMid.subtract(dir.scale(6.5)).add(side.scale(4.8)).add(UP.scale(3.4)),
                    stageMid.add(UP.scale(1.2)), stageMid.add(UP.scale(1.1)), 70, 64, 0, 0, -1));
            portraitsFrom = 6.6;
            portraitsTo = 11.9;
        }
        // 5. Retrato de frente de cada superviviente en la línea, ya con su arma, con su nombre.
        double each = (portraitsTo - portraitsFrom) / n;
        for (int i = 0; i < n; i++) {
            Vec3 d = c.members.get(i).defense();
            Vec3 eye = d.add(UP.scale(EYE));
            double sign = Math.signum(d.subtract(defMid).dot(side));
            if (sign == 0) sign = 1;
            double t0 = portraitsFrom + i * each;
            shots.add(shot(t0, t0 + each, eye.add(dir.scale(1.4)).add(side.scale(0.38 * sign)).add(UP.scale(0.04)),
                    eye.add(dir.scale(1.08)).add(side.scale(0.3 * sign)).add(UP.scale(0.02)),
                    eye.subtract(UP.scale(0.06)), eye.subtract(UP.scale(0.06)), 42, 38, 0, 0, i));
        }
        // 6. Arco heroico por delante, en contrapicado: el equipo en la línea, la puerta a la espalda de la cámara.
        shots.add(orbit(portraitsTo, 14.3, defMid, defMid.add(UP.scale(1.35)), defMid.add(UP.scale(1.25)), 76, 62, -7, 0,
                -28, 22, 3.4, 3.0, 0.32, 0.5, -1));
        // 7. Por detrás, mirando la puerta por la que va a entrar la horda.
        shots.add(shot(14.3, 99, defMid.subtract(dir.scale(2.4)).add(UP.scale(1.9)).add(side.scale(0.45)),
                defMid.subtract(dir.scale(1.5)).add(UP.scale(1.8)).add(side.scale(0.35)), door, door, 66, 56, 0, 0, -1));
        return shots;
    }

    private static Shot shot(double t0, double t1, Vec3 from, Vec3 to, Vec3 lookFrom, Vec3 lookTo, double fov0, double fov1,
                             float roll0, float roll1, int card) {
        return new Shot(t0, t1, from, to, lookFrom, lookTo, fov0, fov1, roll0, roll1, false, 0, 0, 0, 0, 0, 0, card);
    }

    private static Shot orbit(double t0, double t1, Vec3 center, Vec3 lookFrom, Vec3 lookTo, double fov0, double fov1,
                              float roll0, float roll1, double a0, double a1, double r0, double r1, double h0, double h1, int card) {
        return new Shot(t0, t1, center, center, lookFrom, lookTo, fov0, fov1, roll0, roll1, true, a0, a1, r0, r1, h0, h1, card);
    }

    /** Plano activo en el instante {@code t}. */
    static Shot shotAt(LastStandClient.Cinematic c, double t) {
        Shot current = c.shots.get(0);
        for (Shot s : c.shots) if (t >= s.t0()) current = s;
        return current;
    }

    /** Tiempo de cámara: durante el congelado del choque de puños, la cámara se queda en el instante del golpe. */
    static double cameraTime(LastStandClient.Cinematic c, double t) {
        if (!c.dap) return t;
        double impact = LastStandScript.DAP_IMPACT_SECONDS, stop = LastStandScript.HIT_STOP_SECONDS;
        if (t < impact) return t;
        if (t < impact + stop) return impact + (t - impact) * 0.08;
        return t;
    }

    static Pose at(LastStandClient.Cinematic c, double realT) {
        double t = cameraTime(c, realT);
        Shot s = shotAt(c, t);
        double end = Math.min(s.t1(), 16.8);
        double u = smooth(clamp((t - s.t0()) / Math.max(0.01, end - s.t0())));
        Vec3 look = lerp(s.lookFrom(), s.lookTo(), u);
        Vec3 pos;
        if (s.orbit()) {
            double a = Math.toRadians(s.a0() + (s.a1() - s.a0()) * u);
            double r = s.r0() + (s.r1() - s.r0()) * u, h = s.h0() + (s.h1() - s.h0()) * u;
            pos = s.from().add(c.dir.scale(Math.cos(a) * r)).add(c.side.scale(Math.sin(a) * r)).add(UP.scale(h));
        } else {
            pos = lerp(s.from(), s.to(), u);
        }
        double fov = s.fov0() + (s.fov1() - s.fov0()) * u;
        float roll = (float) (s.roll0() + (s.roll1() - s.roll0()) * u);
        // Sacudidas y golpe de zoom: el choque de puños (fuerte) y el texto final.
        double impact = c.dap ? pulse(realT, LastStandScript.DAP_IMPACT_SECONDS, 0.55) : 0;
        double shake = impact * impact * 0.09 + pulse(realT, LastStandClient.finalTextAt(c), 0.35) * 0.03;
        if (shake > 0) {
            pos = pos.add(Math.sin(realT * 97) * shake, Math.sin(realT * 79 + 1) * shake, Math.cos(realT * 89) * shake);
        }
        fov -= 9 * impact * impact;
        roll += (float) (Math.sin(realT * 61) * 4 * impact * impact);
        Vec3 d = look.subtract(pos);
        double h = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, h));
        return new Pose(pos, yaw, pitch, roll, fov);
    }

    /** Pulso que decae: 1 justo en {@code at}, 0 a los {@code len} segundos. */
    static double pulse(double t, double at, double len) {
        if (t < at || t > at + len) return 0;
        return 1 - (t - at) / len;
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, double u) {
        return a.add(b.subtract(a).scale(u));
    }

    private static double smooth(double u) {
        return u * u * (3 - 2 * u);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
