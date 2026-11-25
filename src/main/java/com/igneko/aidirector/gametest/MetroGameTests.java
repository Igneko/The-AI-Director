package com.igneko.aidirector.gametest;

import com.igneko.aidirector.core.TheAIDirector;
import com.igneko.aidirector.world.structure.MetroLayout;
import com.igneko.aidirector.world.structure.MetroPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;

/**
 * Construye una línea de metro completa (Highfire, Prometeus y Olympia, una tras otra como en el mundo)
 * y vuelca cada estación a {@code aidirector_dump/metro_<n>.txt} con su recuento de botín. Es pesada,
 * así que solo corre con la variable de entorno {@code AIDIR_METRO}.
 */
@GameTestHolder(TheAIDirector.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MetroGameTests {

    private MetroGameTests() {}

    /** Superficie local de cada estación: el pasillo de salida sube 7, 0 y 15 bloques respectivamente. */
    private static final int[] SURFACE = {109, 102, 117};

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void buildMetro(GameTestHelper helper) {
        if (System.getenv("AIDIR_METRO") == null) {
            helper.succeed();
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(BlockPos.ZERO);
        // Lejos de las otras pruebas pesadas: el mundo de pruebas se conserva entre ejecuciones.
        int y0 = 0, x0 = base.getX() + 4000, z0 = base.getZ() + 4000;
        for (int k = 0; k < SURFACE.length; k++) {
            int surface = SURFACE[k];
            int height = MetroPiece.height(surface);
            int w = MetroPiece.WIDTH, d = MetroPiece.DEPTH;
            BoundingBox whole = new BoundingBox(x0 + k * w, y0, z0, x0 + k * w + w - 1, y0 + height - 1, z0 + d - 1);
            // El mundo de pruebas se conserva: se quitan los infectados de ejecuciones anteriores.
            level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, net.minecraft.world.phys.AABB.of(whole)).forEach(m -> m.discard());
            ground(level, whole, y0 + surface);
            BoundingBox all = new BoundingBox(whole.minX(), level.getMinBuildHeight(), whole.minZ(), whole.maxX(),
                    level.getMaxBuildHeight() - 1, whole.maxZ());
            for (MetroPiece piece : MetroPiece.tiles(k, surface, whole, Direction.NORTH, 777L + k)) {
                piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.random, all,
                        new ChunkPos(whole.getCenter()), whole.getCenter());
            }
            dump(level, "metro_" + k, whole);
            lootReport(level, "metro_" + k, whole, helper);
            // El paso del vestíbulo al primer rellano del pozo tiene que estar abierto.
            for (int lz = 97; lz <= 99; lz++) {
                BlockPos door = new BlockPos(whole.minX() + 117, whole.minY() + 8, whole.maxZ() - lz);
                if (!level.getBlockState(door).isAir()) {
                    helper.fail("Paso del vestíbulo al pozo cerrado en " + door.toShortString() + " (estación " + k + ")");
                    return;
                }
            }
            String guards = guardReport(level, whole);
            try {
                Files.writeString(FMLPaths.GAMEDIR.get().resolve("aidirector_dump").resolve("metro_" + k + "_loot.txt"), guards + System.lineSeparator(),
                        java.nio.file.StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            if (guards.startsWith("0 ")) helper.fail("La estación " + k + " no tiene guardianes");
        }
        // AIDIR_METRO=fresh busca desde un punto al azar: así la línea se genera de cero (el mundo se conserva).
        BlockPos origin = "fresh".equals(System.getenv("AIDIR_METRO"))
                ? base.offset(level.random.nextInt(400_000) - 200_000, 0, level.random.nextInt(400_000) - 200_000) : base;
        BlockPos found = level.findNearestMapStructure(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE,
                new ResourceLocation(TheAIDirector.MOD_ID, "metro")), origin, 3, false);
        // Genera de verdad (chunk a chunk, como en el juego) la estación encontrada: así se ejercita la
        // generación con WorldGenRegion, donde los bloques con entidad aún no tienen nivel.
        String real = "";
        if (found != null) {
            int signs = 0, containers = 0;
            for (int dx = -8; dx <= 8; dx++) {
                for (int dz = -8; dz <= 8; dz++) {
                    for (BlockEntity be : level.getChunk((found.getX() >> 4) + dx, (found.getZ() >> 4) + dz).getBlockEntities().values()) {
                        if (be instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign
                                && !sign.getFrontText().getMessage(1, false).getString().isEmpty()) signs++;
                        if (be instanceof RandomizableContainerBlockEntity) containers++;
                    }
                }
            }
            BoundingBox area = new BoundingBox(found.getX() - 136, -64, found.getZ() - 136, found.getX() + 136, 320, found.getZ() + 136);
            real = "Generada de verdad: " + signs + " carteles con texto, " + containers + " contenedores, " + guardReport(level, area)
                    + System.lineSeparator();
            if (signs == 0) helper.fail("La estación generada de verdad no tiene carteles con texto");
        }
        try {
            Files.writeString(FMLPaths.GAMEDIR.get().resolve("aidirector_dump").resolve("metro_locate.txt"),
                    "Línea de metro más cercana a " + origin.toShortString() + ": " + (found == null ? "ninguna en 3 celdas" : found.toShortString())
                            + System.lineSeparator() + real);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        helper.succeed();
    }

    /**
     * Comprueba la geometría de las líneas (rápido, siempre se ejecuta): cada ancla da tres estaciones
     * alineadas cada {@link MetroLayout#STEP} chunks que se reconocen a sí mismas, y nada más alrededor.
     */
    @GameTest(template = "empty")
    public static void metroLayout(GameTestHelper helper) {
        // Durante la generación real los carteles aún no tienen nivel: escribirlos no debe fallar.
        net.minecraft.world.level.block.entity.SignBlockEntity orphan = new net.minecraft.world.level.block.entity.SignBlockEntity(
                BlockPos.ZERO, Blocks.DARK_OAK_WALL_SIGN.defaultBlockState());
        com.igneko.aidirector.world.structure.Canvas.writeSign(orphan, net.minecraft.world.item.DyeColor.WHITE, "METRO", "HIGHFIRE", "1 / 3", "");
        if (!"HIGHFIRE".equals(orphan.getFrontText().getMessage(1, false).getString()) || !orphan.isWaxed()
                || !orphan.getFrontText().hasGlowingText()) {
            helper.fail("El cartel generado sin nivel perdió su texto");
            return;
        }
        long seed = 1234567890123L;
        int lines = 0;
        for (int cx = -10; cx < 10; cx++) {
            for (int cz = -10; cz < 10; cz++) {
                ChunkPos anchor = MetroLayout.anchorInCell(seed, cx, cz);
                boolean alongX = MetroLayout.alongX(seed, anchor);
                for (int k = 0; k < MetroLayout.SEGMENTS; k++) {
                    ChunkPos st = MetroLayout.stationChunk(anchor, alongX, k);
                    MetroLayout.Segment seg = MetroLayout.segmentAt(seed, st.x, st.z);
                    if (seg == null || seg.index() != k || seg.alongX() != alongX || !seg.anchor().equals(anchor)) {
                        helper.fail("Estación " + k + " de la línea " + anchor + " mal reconocida: " + seg);
                        return;
                    }
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        if (MetroLayout.segmentAt(seed, st.x + d[0], st.z + d[1]) != null) {
                            helper.fail("Segmento fantasma junto a " + st);
                            return;
                        }
                    }
                }
                lines++;
            }
        }
        if (lines != 400) helper.fail("Se esperaban 400 líneas, hay " + lines);
        helper.succeed();
    }

    /** Recuento de infectados del metro (por nivel) y especiales dentro de la caja. */
    private static String guardReport(ServerLevel level, BoundingBox box) {
        int[] tiers = new int[3];
        int specials = 0;
        for (net.minecraft.world.entity.Mob m : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, net.minecraft.world.phys.AABB.of(box))) {
            if (m.getPersistentData().contains(com.igneko.aidirector.world.structure.MetroInfested.TAG)) {
                tiers[Math.min(2, m.getPersistentData().getInt(com.igneko.aidirector.world.structure.MetroInfested.TAG))]++;
            } else if (m instanceof com.igneko.aidirector.entity.infected.SpecialInfectedEntity) {
                specials++;
            }
        }
        return (tiers[0] + tiers[1] + tiers[2]) + " guardianes (hierro " + tiers[0] + ", diamante " + tiers[1] + ", netherita " + tiers[2]
                + "), " + specials + " especiales";
    }

    /** Suelo de piedra con césped alrededor de la salida (para el montículo) y aire por encima. */
    private static void ground(ServerLevel level, BoundingBox whole, int surface) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState stone = Blocks.STONE.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
        for (int lx = 70; lx <= 186; lx++) {
            for (int lz = 70; lz < whole.getZSpan(); lz++) {
                int x = whole.minX() + lx, z = whole.maxZ() - lz;
                for (int y = surface - 3; y < surface; y++) level.setBlock(p.set(x, y, z), stone, 2);
                level.setBlock(p.set(x, surface, z), grass, 2);
            }
        }
    }

    private static void lootReport(ServerLevel level, String name, BoundingBox box, GameTestHelper helper) {
        Map<String, Integer> perTable = new TreeMap<>();
        int containers = 0, crates = 0, signs = 0;
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                for (BlockEntity be : new ArrayList<>(level.getChunk(cx, cz).getBlockEntities().values())) {
                    if (!box.isInside(be.getBlockPos())) continue;
                    if (be instanceof RandomizableContainerBlockEntity) {
                        CompoundTag tag = be.saveWithoutMetadata();
                        String table = tag.getString("LootTable");
                        containers++;
                        perTable.merge(table.isEmpty() ? "(sin tabla)" : table, 1, Integer::sum);
                        if (!table.isEmpty() && level.getServer().getLootData().getLootTable(new ResourceLocation(table)) == LootTable.EMPTY) {
                            helper.fail("La tabla de botín " + table + " no existe (" + name + ")");
                        }
                    } else if (be instanceof com.igneko.aidirector.world.saferoom.SupplyCrateBlockEntity) {
                        crates++;
                    } else if (be instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) {
                        signs++;
                        if (sign.getFrontText().getMessage(1, false).getString().isEmpty()) {
                            helper.fail("Cartel sin texto en " + be.getBlockPos() + " (" + name + ")");
                        }
                    }
                }
            }
        }
        Path dir = FMLPaths.GAMEDIR.get().resolve("aidirector_dump");
        try {
            Files.createDirectories(dir);
            StringBuilder out = new StringBuilder(name + ": " + containers + " contenedores, " + crates + " cajas, " + signs + " carteles\n");
            perTable.forEach((k, v) -> out.append("  ").append(v).append("  ").append(k).append('\n'));
            Files.writeString(dir.resolve(name + "_loot.txt"), out.toString());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Vuelca los bloques visibles (con aire o un bloque no opaco al lado o encima). */
    private static void dump(ServerLevel level, String name, BoundingBox box) {
        Path dir = FMLPaths.GAMEDIR.get().resolve("aidirector_dump");
        try {
            Files.createDirectories(dir);
            try (Writer w = Files.newBufferedWriter(dir.resolve(name + ".txt"), StandardCharsets.UTF_8)) {
                w.write(box.getXSpan() + " " + box.getYSpan() + " " + box.getZSpan() + "\n");
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), q = new BlockPos.MutableBlockPos();
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    for (int x = box.minX(); x <= box.maxX(); x++) {
                        for (int z = box.minZ(); z <= box.maxZ(); z++) {
                            BlockState s = level.getBlockState(p.set(x, y, z));
                            if (s.isAir()) continue;
                            boolean visible = false;
                            for (Direction d : Direction.values()) {
                                if (d == Direction.DOWN) continue;
                                BlockState n = level.getBlockState(q.setWithOffset(p, d));
                                if (n.isAir() || !n.canOcclude() && n.getBlock() != s.getBlock()) {
                                    visible = true;
                                    break;
                                }
                            }
                            if (!visible) continue;
                            w.write((x - box.minX()) + " " + (y - box.minY()) + " " + (box.maxZ() - z) + " "
                                    + BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath() + "\n");
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
