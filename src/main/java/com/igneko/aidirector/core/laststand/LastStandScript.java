package com.igneko.aidirector.core.laststand;

import java.util.ArrayList;
import java.util.List;

/**
 * Guion compartido (servidor y cliente) de la "última resistencia": tiempos de la cinemática y las
 * posiciones en las que se coloca a los supervivientes. Solo matemáticas, sin clases de Minecraft, para
 * que ambos lados calculen exactamente lo mismo y se pueda probar sin arrancar el juego.
 */
public final class LastStandScript {

    /** Radio (horizontal) del círculo alrededor de la alarma donde hay que reunirse: un círculo de 5 × 5. */
    public static final double CIRCLE_RADIUS = 2.5;
    /** Segundos que hay que aguantar todos dentro del círculo antes de la cinemática. */
    public static final int GATHER_SECONDS = 10;
    /** Duración de la cinemática. */
    public static final double CINEMATIC_SECONDS = 17.0;
    public static final int CINEMATIC_TICKS = (int) Math.round(CINEMATIC_SECONDS * 20);
    /** Con dos supervivientes: momento (oculto por un fundido a negro) en que pasan del saludo a la línea de defensa. */
    public static final double DEFENSE_SWITCH_SECONDS = 8.1;
    /** Con dos supervivientes: empieza el saludo de puños (el choque llega 0,75 s después). */
    public static final double DAP_START_SECONDS = 6.2;
    /** Instante del choque de puños y "congelado" del golpe (hit-stop) que lo sigue. */
    public static final double DAP_IMPACT_SECONDS = DAP_START_SECONDS + 0.75, HIT_STOP_SECONDS = 0.32;
    /** Fundido a negro del cambio de posición (con dos supervivientes). */
    public static final double DIP_IN = 7.75, DIP_HOLD = 7.95, DIP_OUT = 8.25, DIP_END = 8.5;
    /** Nada ni nadie puede acercarse a menos de esto de los supervivientes durante la cinemática. */
    public static final double BUBBLE_RADIUS = 10.0;
    /** Duración de la horda final: lo que dura la canción. */
    public static final int FIGHT_SECONDS = 175;

    /** Distancia del saludo y desplazamiento lateral para que las manos derechas se encuentren en el centro. */
    static final double DAP_HALF_GAP = 0.6, DAP_SHIFT = 0.29;
    /** A qué distancia de la alarma (hacia la puerta) se colocan el saludo y la línea de defensa. */
    static final double DAP_FORWARD = 4.0, DEFENSE_FORWARD = 5.0, DEFENSE_SPACING = 1.3;

    private LastStandScript() {}

    /** Posición y orientación (grados de Minecraft) de un superviviente. */
    public record Spot(double x, double y, double z, float yaw) {}

    /** Guion para {@code n} supervivientes: dónde están durante el saludo y en la línea de defensa. */
    public record Plan(List<Spot> stage, List<Spot> defense) {
        public boolean hasDap() {
            return stage.size() == 2 && !stage.equals(defense);
        }
    }

    /**
     * @param cx,cz  centro de la alarma
     * @param y      altura del suelo donde pisan
     * @param dx,dz  dirección (horizontal, normalizada) de la alarma hacia la puerta
     */
    public static Plan plan(int n, double cx, double y, double cz, double dx, double dz) {
        List<Spot> defense = new ArrayList<>();
        double sx = -dz, sz = dx; // lateral
        double lx = cx + dx * DEFENSE_FORWARD, lz = cz + dz * DEFENSE_FORWARD;
        float toDoor = yaw(dx, dz);
        for (int i = 0; i < n; i++) {
            double off = (i - (n - 1) / 2.0) * DEFENSE_SPACING;
            defense.add(new Spot(lx + sx * off, y, lz + sz * off, toDoor));
        }
        if (n != 2) return new Plan(defense, defense);

        // Saludo: cara a cara a lo largo del eje lateral, desplazados para que las manos derechas se encuentren.
        double mx = cx + dx * DAP_FORWARD, mz = cz + dz * DAP_FORWARD;
        double fx = sx, fz = sz;                // A mira hacia B
        double leftX = fz, leftZ = -fx;          // izquierda de A
        Spot a = new Spot(mx - fx * DAP_HALF_GAP + leftX * DAP_SHIFT, y, mz - fz * DAP_HALF_GAP + leftZ * DAP_SHIFT, yaw(fx, fz));
        Spot b = new Spot(mx + fx * DAP_HALF_GAP - leftX * DAP_SHIFT, y, mz + fz * DAP_HALF_GAP - leftZ * DAP_SHIFT, yaw(-fx, -fz));
        return new Plan(List.of(a, b), defense);
    }

    /**
     * Momento (s) en que cada superviviente saca su arma (hasta entonces, manos vacías): con dos, al pasar a la
     * línea tras el saludo; en solitario, tras el primerísimo plano de la mirada; en grupo, con el primer retrato.
     */
    public static double drawSeconds(int n) {
        return n == 2 ? DEFENSE_SWITCH_SECONDS : n == 1 ? 10.0 : 6.6;
    }

    /** Ángulo de Minecraft (grados) para mirar en la dirección (x, z). */
    public static float yaw(double x, double z) {
        return (float) Math.toDegrees(Math.atan2(-x, z));
    }

    /** Dirección horizontal de un ángulo de Minecraft. */
    public static double[] dir(float yaw) {
        double r = Math.toRadians(yaw);
        return new double[]{-Math.sin(r), Math.cos(r)};
    }
}
