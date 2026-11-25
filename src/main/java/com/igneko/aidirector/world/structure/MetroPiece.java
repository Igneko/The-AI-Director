package com.igneko.aidirector.world.structure;

import com.igneko.aidirector.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Trozo de 64 × 64 de un segmento de metro (una estación con su mitad de túnel a cada lado). Como en las
 * grandes zonas, todas las piezas comparten coordenadas locales y cada una solo escribe dentro de su caja.
 */
public class MetroPiece extends StructurePiece implements CanvasHost {

    private static final int TILE = 64;
    /** Medidas de un segmento (a lo largo de la línea y de ancho), para las pruebas. */
    public static final int WIDTH = MetroBuilder.W, DEPTH = MetroBuilder.D;

    /** Altura del segmento para una superficie local dada (−1 = sin salida). */
    public static int height(int surfaceLocal) {
        return MetroBuilder.height(surfaceLocal);
    }

    private final int station;
    /** Altura local del suelo sobre la salida (−1 si arriba hay agua: entonces no hay salida). */
    private final int surface;
    private final long seed;
    private final int ox, oz;
    private final BoundingBox whole;

    public MetroPiece(int station, int surface, BoundingBox whole, Direction orientation, long seed, int ox, int oz, int x1, int z1) {
        super(ModStructures.METRO_PIECE.get(), 0, LandmarkPiece.tileBox(whole, orientation,
                new int[]{ox, 0, oz, x1, whole.getYSpan() - 1, z1}));
        this.station = station;
        this.surface = surface;
        this.seed = seed;
        this.ox = ox;
        this.oz = oz;
        this.whole = whole;
        setOrientation(orientation);
    }

    public MetroPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(ModStructures.METRO_PIECE.get(), tag);
        this.station = tag.getInt("Station");
        this.surface = tag.getInt("Surface");
        this.seed = tag.getLong("Seed");
        this.ox = tag.getInt("OX");
        this.oz = tag.getInt("OZ");
        int[] w = tag.getIntArray("Whole");
        this.whole = w.length == 6 ? new BoundingBox(w[0], w[1], w[2], w[3], w[4], w[5]) : getBoundingBox();
    }

    /** Estación del segmento: 0 Highfire, 1 Prometeus, 2 Olympia. */
    public int station() {
        return station;
    }

    /** Todas las piezas de un segmento. */
    public static List<MetroPiece> tiles(int station, int surface, BoundingBox whole, Direction orientation, long seed) {
        List<MetroPiece> out = new ArrayList<>();
        for (int x = 0; x < MetroBuilder.W; x += TILE) {
            for (int z = 0; z < MetroBuilder.D; z += TILE) {
                out.add(new MetroPiece(station, surface, whole, orientation, seed, x, z,
                        Math.min(MetroBuilder.W, x + TILE) - 1, Math.min(MetroBuilder.D, z + TILE) - 1));
            }
        }
        return out;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putInt("Station", station);
        tag.putInt("Surface", surface);
        tag.putLong("Seed", seed);
        tag.putInt("OX", ox);
        tag.putInt("OZ", oz);
        tag.putIntArray("Whole", new int[]{whole.minX(), whole.minY(), whole.minZ(), whole.maxX(), whole.maxY(), whole.maxZ()});
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                            BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        BoundingBox own = getBoundingBox();
        int minX = Math.max(box.minX(), own.minX()), maxX = Math.min(box.maxX(), own.maxX());
        int minZ = Math.max(box.minZ(), own.minZ()), maxZ = Math.min(box.maxZ(), own.maxZ());
        int minY = Math.max(box.minY(), own.minY()), maxY = Math.min(box.maxY(), own.maxY());
        if (minX > maxX || minZ > maxZ || minY > maxY) return;
        Canvas canvas = new Canvas(this, level, generator, new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ), seed, random);
        MetroBuilder.build(canvas, station, surface, whole.getYSpan());
    }

    @Override
    public void put(WorldGenLevel level, BlockState state, int x, int y, int z, BoundingBox box) {
        placeBlock(level, state, x - ox, y, z - oz, box);
    }

    @Override
    public BlockState read(WorldGenLevel level, int x, int y, int z, BoundingBox box) {
        return getBlock(level, x - ox, y, z - oz, box);
    }

    @Override
    public BlockPos worldPos(int x, int y, int z) {
        return getWorldPos(x - ox, y, z - oz).immutable();
    }

    @Override
    public Rotation rotationValue() {
        return getRotation();
    }

    @Override
    public Mirror mirrorValue() {
        return getMirror();
    }

    @Override
    public BoundingBox structureBounds() {
        return whole;
    }
}
