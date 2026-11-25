package com.igneko.aidirector.core.survivor;

/**
 * Estado vital de un superviviente. PINNED se añadirá en la Fase 5 como estado ortogonal
 * (un superviviente puede estar vivo y atrapado a la vez).
 */
public enum SurvivorState {
    ALIVE,
    INCAPACITATED,
    DEAD,
    /**
     * Muerte aparente: cayó en Blanco y Negro y espera a que un compañero lo reviva con el desfibrilador.
     * Pantalla en negro, sin poder moverse ni ver; si se agotan los segundos de espera, muere de verdad.
     * (Va al final para no cambiar los ordinales ya guardados.)
     */
    LIMBO;

    public static SurvivorState byOrdinal(int ordinal) {
        SurvivorState[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : ALIVE;
    }
}
