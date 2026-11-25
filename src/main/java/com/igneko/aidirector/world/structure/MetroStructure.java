package com.igneko.aidirector.world.structure;

import com.igneko.aidirector.registry.ModStructures;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Arrays;
import java.util.Optional;

/**
 * Línea de metro subterránea: cada segmento es una estación (Highfire, Prometeus u Olympia) con su mitad
 * de túnel hacia las vecinas y un acceso desde la superficie. Solo se genera si la entrada principal
 * (Highfire) queda en tierra firme; así las tres estaciones aparecen siempre juntas.
 */
public class MetroStructure extends Structure {

    public static final Codec<MetroStructure> CODEC = simpleCodec(MetroStructure::new);

    public MetroStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        MetroLayout.Segment seg = MetroLayout.segmentAt(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z);
        if (seg == null) return Optional.empty();
        // Eje X: el x local avanza hacia el este. Eje Z: el x local avanza hacia el sur.
        Direction o = seg.alongX() ? Direction.NORTH : Direction.EAST;
        if (entranceSurface(ctx, seg.anchor(), o) < 0) return Optional.empty();

        int surfaceWorld = entranceSurface(ctx, ctx.chunkPos(), o);
        int surfaceLocal = surfaceWorld < 0 ? -1 : surfaceWorld - MetroBuilder.BASE_Y;
        int height = MetroBuilder.height(surfaceLocal);
        BoundingBox whole = wholeBox(ctx.chunkPos(), o, height);
        long seed = ctx.random().nextLong();
        BlockPos center = new BlockPos(LandmarkPiece.worldX(whole, o, MetroBuilder.W / 2, MetroBuilder.STATION_Z),
                MetroBuilder.BASE_Y + MetroBuilder.SF, LandmarkPiece.worldZ(whole, o, MetroBuilder.W / 2, MetroBuilder.STATION_Z));
        return Optional.of(new GenerationStub(center, builder -> {
            for (MetroPiece p : MetroPiece.tiles(seg.index(), surfaceLocal, whole, o, seed)) builder.addPiece(p);
        }));
    }

    /** Caja de un segmento centrada en su chunk (256 a lo largo de la línea, 176 de ancho). */
    static BoundingBox wholeBox(ChunkPos chunk, Direction o, int height) {
        boolean alongZ = o.getAxis() == Direction.Axis.Z;
        int sx = alongZ ? MetroBuilder.W : MetroBuilder.D;
        int sz = alongZ ? MetroBuilder.D : MetroBuilder.W;
        int x0 = chunk.getMiddleBlockX() - sx / 2, z0 = chunk.getMiddleBlockZ() - sz / 2;
        return new BoundingBox(x0, MetroBuilder.BASE_Y, z0, x0 + sx - 1, MetroBuilder.BASE_Y + height - 1, z0 + sz - 1);
    }

    /** Altura del suelo sobre la salida del segmento, o −1 si allí hay agua o el terreno es extremo. */
    private static int entranceSurface(GenerationContext ctx, ChunkPos chunk, Direction o) {
        BoundingBox probe = wholeBox(chunk, o, 64);
        int[] heights = new int[5];
        int i = 0, wet = 0;
        for (int[] p : new int[][]{{128, 125}, {116, 115}, {140, 115}, {116, 140}, {140, 140}}) {
            int x = LandmarkPiece.worldX(probe, o, p[0], p[1]), z = LandmarkPiece.worldZ(probe, o, p[0], p[1]);
            int surface = ctx.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState());
            int floor = ctx.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, ctx.heightAccessor(), ctx.randomState());
            if (surface > floor) wet++;
            heights[i++] = floor;
        }
        Arrays.sort(heights);
        int ground = heights[2];
        if (wet > 1 || ground < ctx.chunkGenerator().getSeaLevel() || ground > 200) return -1;
        return ground;
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.METRO.get();
    }
}
