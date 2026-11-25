package com.igneko.aidirector.world.structure;

import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Geometría de las líneas de metro. Una estructura de Minecraft no puede medir más de ~270 bloques, así
 * que cada línea son {@link #SEGMENTS} estructuras encadenadas: una por estación, separadas {@link #STEP}
 * chunks en línea recta. El "ancla" (la primera estación, Highfire) sale de una rejilla aleatoria muy
 * dispersa; las demás se deducen de ella, así que siempre aparecen juntas y alineadas.
 */
public final class MetroLayout {

    /** Rejilla del ancla: una línea por celda de 300 chunks (~4.800 bloques). */
    public static final int SPACING = 300, SEPARATION = 200, SALT = 61803398;
    /** Chunks entre estaciones (256 bloques) y número de estaciones por línea. */
    public static final int STEP = 16, SEGMENTS = 3;

    private static final RandomSpreadStructurePlacement GRID = new RandomSpreadStructurePlacement(Vec3i.ZERO,
            StructurePlacement.FrequencyReductionMethod.DEFAULT, 1f, SALT, Optional.empty(), SPACING, SEPARATION,
            RandomSpreadType.TRIANGULAR);

    private MetroLayout() {}

    /** Segmento de línea: índice de estación (0 = Highfire, 1 = Prometeus, 2 = Olympia), eje y ancla. */
    public record Segment(int index, boolean alongX, ChunkPos anchor) {}

    /** La línea va de oeste a este (eje X) o de norte a sur (eje Z) según el ancla. */
    public static boolean alongX(long seed, ChunkPos anchor) {
        return (Mth.getSeed(anchor.x, (int) (seed >>> 17), anchor.z) & 1L) == 0;
    }

    /** ¿Empieza en este chunk un segmento de alguna línea? */
    @Nullable
    public static Segment segmentAt(long seed, int cx, int cz) {
        for (int k = 0; k < SEGMENTS; k++) {
            for (boolean ax : new boolean[]{true, false}) {
                int axX = cx - (ax ? k * STEP : 0), axZ = cz - (ax ? 0 : k * STEP);
                ChunkPos p = GRID.getPotentialStructureChunk(seed, axX, axZ);
                if (p.x == axX && p.z == axZ && alongX(seed, p) == ax) return new Segment(k, ax, p);
            }
        }
        return null;
    }

    /** Ancla de la celda (cx, cz) de la rejilla (en celdas de {@link #SPACING} chunks). */
    public static ChunkPos anchorInCell(long seed, int cellX, int cellZ) {
        return GRID.getPotentialStructureChunk(seed, cellX * SPACING, cellZ * SPACING);
    }

    /** Chunk de la estación {@code k} de la línea con ancla {@code anchor}. */
    public static ChunkPos stationChunk(ChunkPos anchor, boolean alongX, int k) {
        return alongX ? new ChunkPos(anchor.x + k * STEP, anchor.z) : new ChunkPos(anchor.x, anchor.z + k * STEP);
    }
}
