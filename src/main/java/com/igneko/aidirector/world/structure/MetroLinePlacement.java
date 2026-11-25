package com.igneko.aidirector.world.structure;

import com.igneko.aidirector.registry.ModStructures;
import com.mojang.serialization.Codec;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Optional;

/**
 * Colocación {@code aidirector:metro_line}: acepta el chunk del ancla y los chunks de las otras dos
 * estaciones de su línea (ver {@link MetroLayout}). Hereda de la dispersión aleatoria, así que
 * {@code /locate} encuentra el ancla (Highfire, la estación de entrada).
 */
public class MetroLinePlacement extends RandomSpreadStructurePlacement {

    public static final Codec<MetroLinePlacement> CODEC = Codec.unit(MetroLinePlacement::new);

    public MetroLinePlacement() {
        super(Vec3i.ZERO, FrequencyReductionMethod.DEFAULT, 1f, MetroLayout.SALT, Optional.empty(),
                MetroLayout.SPACING, MetroLayout.SEPARATION, RandomSpreadType.TRIANGULAR);
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int x, int z) {
        return MetroLayout.segmentAt(state.getLevelSeed(), x, z) != null;
    }

    @Override
    public StructurePlacementType<?> type() {
        return ModStructures.METRO_PLACEMENT.get();
    }
}
