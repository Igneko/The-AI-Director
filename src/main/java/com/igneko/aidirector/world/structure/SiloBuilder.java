package com.igneko.aidirector.world.structure;

import com.igneko.aidirector.registry.ModBlocks;
import com.igneko.aidirector.world.saferoom.SupplyCrateBlock;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import static com.igneko.aidirector.world.structure.Canvas.*;

/**
 * Variante 5 — Búnker silo: una loma de hierba que esconde un cilindro de hormigón de tres plantas
 * (referencia: los silos de misiles reconvertidos en refugios). Se entra por una rampa de hormigón con
 * muros que suben hasta una fachada de portones con un emblema circular.
 *
 * <pre>
 *  z=0..10   rampa entre muros de contención (x 7-16)
 *  z=11..12  fachada de hormigón con la compuerta (puertas de refugio)  ┐
 *  z=13..14  túnel de entrada                                           │ zona segura
 *  z=13..32  cilindro (centro x 12, z 23; radio interior 8)             ┘
 *
 *  planta 1 (a ras de suelo): puesto de mando, radio, armería        y 16-20
 *  planta 2: dormitorios, cocina y enfermería                        y  9-14
 *  planta 3: generadores, depósitos y almacén                        y  2-7
 * </pre>
 * Las plantas se unen con dos tramos de escalera (uno al este y otro al oeste) con barandilla.
 */
final class SiloBuilder {

    private static final int W = SafeRoomVariant.SILO.width(), D = SafeRoomVariant.SILO.depth(), H = SafeRoomVariant.SILO.height();
    private static final int G = SafeRoomVariant.SILO.groundLevel();
    /** Filas de suelo de cada planta (la 1 queda a ras del terreno) y techo del cilindro. */
    private static final int F1 = G - 1, F2 = F1 - 7, F3 = F2 - 7, ROOF = G + 5;
    private static final double CX = 12.0, CZ = 23.0, RI = 8.0, RO = 10.2;
    private static final int FACADE_Z0 = 11, FACADE_Z1 = 12;

    private static final Palette CONCRETE = Palette.weighted(Blocks.LIGHT_GRAY_CONCRETE, 6, Blocks.GRAY_CONCRETE, 2,
            Blocks.CRACKED_STONE_BRICKS, 1, Blocks.STONE_BRICKS, 1);
    private static final Palette WALL_IN = Palette.weighted(Blocks.LIGHT_GRAY_CONCRETE, 6, Blocks.WHITE_CONCRETE, 1, Blocks.STONE_BRICKS, 1);
    private static final Palette FLOOR_P = Palette.weighted(Blocks.SMOOTH_STONE, 4, Blocks.POLISHED_ANDESITE, 3, Blocks.STONE, 1);
    private static final Palette RAMP = Palette.weighted(Blocks.LIGHT_GRAY_CONCRETE, 5, Blocks.SMOOTH_STONE, 2, Blocks.CRACKED_STONE_BRICKS, 1);
    private static final Palette EARTH = Palette.weighted(Blocks.DIRT, 6, Blocks.COARSE_DIRT, 1, Blocks.ROOTED_DIRT, 1);
    private static final Palette TAN = Palette.weighted(Blocks.SMOOTH_SANDSTONE, 4, Blocks.CUT_SANDSTONE, 2, Blocks.SANDSTONE, 1);

    private static final ResourceLocation RATIONS = BunkerBuilder.loot("rations");
    private static final ResourceLocation AMMO = BunkerBuilder.loot("ammo");
    private static final ResourceLocation SUPPLIES = BunkerBuilder.loot("supplies");
    private static final ResourceLocation PARTS = BunkerBuilder.loot("parts");

    private SiloBuilder() {}

    static void build(Canvas c) {
        hill(c);
        cylinder(c);
        stairways(c);
        ramp(c);
        facade(c);
        level1(c);
        level2(c);
        level3(c);
        roof(c);
    }

    // ------------------------------------------------------------------ geometría

    private static double radius(int x, int z) {
        return Math.hypot(x + 0.5 - CX, z + 0.5 - CZ);
    }

    private static boolean hollow(int x, int z) {
        return radius(x, z) <= RI;
    }

    /** Dentro del cilindro y con margen para muebles (no pegado al muro). */
    private static boolean roomy(int x, int z) {
        return radius(x, z) <= RI - 0.2;
    }

    /** Altura de la loma sobre el suelo: un lomo largo hacia la rampa y una cúpula sobre el cilindro. */
    private static int earthTop(int x, int z) {
        double dx = x + 0.5 - CX;
        double a = 1 - (Math.pow(dx / 13.0, 2) + Math.pow((z + 0.5 - 17.0) / 9.0, 2));
        // Cúpula alargada sobre el cilindro: más alta que su techo y sin acantilados en los bordes de la huella.
        double b = 1 - (Math.pow(dx / 13.0, 2) + Math.pow((z + 0.5 - CZ) / 16.0, 2));
        double h = Math.max(a > 0 ? 8.0 * a : 0, b > 0 ? 12.0 * b : 0);
        return h < 1 ? 0 : (int) Math.round(h);
    }

    // ------------------------------------------------------------------ exterior

    private static void hill(Canvas c) {
        c.columns(0, 0, W - 1, D - 1, (x, z) -> {
            int h = earthTop(x, z);
            if (h < 1) return;
            int top = G - 1 + h;
            c.foundation(x, F1 - 1, z, Blocks.DIRT.defaultBlockState());
            for (int y = F1; y < top; y++) c.set(x, y, z, EARTH.pick(c.noise(x, y, z)));
            c.set(x, top, z, cap(c, x, top, z));
            c.air(x, top + 1, z, x, H - 1, z);
            float r = c.noise(x, top, z);
            BlockState plant = r < 0.16f ? Blocks.GRASS.defaultBlockState()
                    : r < 0.28f ? Blocks.FERN.defaultBlockState()
                    : r < 0.33f ? Blocks.AZALEA.defaultBlockState()
                    : r < 0.40f ? Blocks.MOSS_CARPET.defaultBlockState()
                    : r < 0.42f ? Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 2)
                    : null;
            if (plant != null && top + 1 < H) c.set(x, top + 1, z, plant);
        });
    }

    private static BlockState cap(Canvas c, int x, int y, int z) {
        float r = c.noise(x, y + 9, z);
        return r < 0.72f ? Blocks.GRASS_BLOCK.defaultBlockState() : r < 0.86f ? Blocks.MOSS_BLOCK.defaultBlockState()
                : r < 0.94f ? Blocks.PODZOL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
    }

    /** Rampa de acceso: suelo de hormigón entre dos muros de contención que suben hacia la fachada. */
    private static void ramp(Canvas c) {
        c.columns(6, 0, 17, FACADE_Z0 - 1, (x, z) -> {
            boolean wall = x == 6 || x == 17;
            c.foundation(x, F1 - 1, z, Blocks.DIRT.defaultBlockState());
            if (wall) {
                int h = Math.max(1, Math.round(6f * z / (FACADE_Z0 - 1)));
                c.fill(x, F1, z, x, G + h - 1, z, CONCRETE);
                c.set(x, G + h, z, slab(Blocks.SMOOTH_STONE_SLAB, false));
                c.air(x, G + h + 1, z, x, H - 1, z);
            } else {
                c.set(x, F1, z, RAMP);
                c.air(x, G, z, x, H - 1, z);
                if (c.chance(x, F1, z, 0.06f)) c.set(x, G, z, Blocks.MOSS_CARPET.defaultBlockState());
            }
        });
        // Franja amarilla de aviso en el borde de la rampa y una barrera de obra.
        for (int z = 1; z <= 9; z += 2) {
            c.set(7, F1, z, Blocks.YELLOW_CONCRETE.defaultBlockState());
            c.set(16, F1, z, Blocks.YELLOW_CONCRETE.defaultBlockState());
        }
        Props.jersey(c, 10, G, 1, true, 4);
    }

    /** Fachada con la compuerta, placas color arena a los lados y el emblema circular. */
    private static void facade(Canvas c) {
        int top = G + 7;
        for (int z = FACADE_Z0; z <= FACADE_Z1; z++) {
            c.fill(6, F1, z, 17, top, z, CONCRETE);
        }
        // Hueco de la entrada (4 × 3) y túnel por el casco del cilindro hasta el interior.
        c.air(10, G, FACADE_Z0, 13, G + 2, FACADE_Z1 + 2);
        c.fill(10, F1, FACADE_Z0, 13, F1, FACADE_Z1 + 3, FLOOR_P);
        c.fill(9, G, FACADE_Z0, 9, G + 3, FACADE_Z1 + 2, FRAME);
        c.fill(14, G, FACADE_Z0, 14, G + 3, FACADE_Z1 + 2, FRAME);
        c.fill(10, G + 3, FACADE_Z0, 13, G + 3, FACADE_Z1 + 2, FRAME);
        c.doubleDoor(11, G, FACADE_Z1, ModBlocks.SAFE_ROOM_DOOR.get());
        c.fill(10, G, FACADE_Z1, 10, G + 1, FACADE_Z1, Blocks.IRON_BARS.defaultBlockState());
        c.fill(13, G, FACADE_Z1, 13, G + 1, FACADE_Z1, Blocks.IRON_BARS.defaultBlockState());
        c.fill(10, G + 2, FACADE_Z1, 13, G + 2, FACADE_Z1, Blocks.IRON_BARS.defaultBlockState());
        // Placas de los portones abiertos, de color arena, a los lados de la entrada.
        for (int[] plate : new int[][]{{7, 8}, {15, 16}}) c.fill(plate[0], G, FACADE_Z0, plate[1], G + 3, FACADE_Z0, TAN);
        // Emblema circular: anillos amarillo y negro con el centro claro.
        for (int x = 8; x <= 15; x++) {
            for (int y = G + 3; y <= top; y++) {
                double d = Math.hypot(x + 0.5 - CX, y + 0.5 - (G + 5.2));
                if (d > 2.6) continue;
                BlockState s = d <= 0.9 ? Blocks.WHITE_CONCRETE.defaultBlockState()
                        : d <= 1.8 ? Blocks.YELLOW_CONCRETE.defaultBlockState() : Blocks.BLACK_CONCRETE.defaultBlockState();
                c.set(x, y, FACADE_Z0, s);
            }
        }
        // Musgo, grietas y enredaderas.
        for (int x = 6; x <= 17; x++) {
            if (c.chance(x, top, FACADE_Z0, 0.4f) && c.get(x, top + 1, FACADE_Z0).isAir()) {
                c.set(x, top + 1, FACADE_Z0, Blocks.MOSS_CARPET.defaultBlockState());
            }
            if ((x < 10 || x > 13) && c.chance(x, 3, FACADE_Z0, 0.18f) && c.get(x, G + 4, FACADE_Z0 - 1).isAir() && c.get(x, G + 4, FACADE_Z0).canOcclude()) {
                for (int i = 0; i < 2 + x % 3; i++) {
                    c.set(x, G + 4 - i, FACADE_Z0 - 1, Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.NORTH, true));
                }
            }
        }
    }

    private static final Palette FRAME = Palette.weighted(Blocks.POLISHED_ANDESITE, 3, Blocks.STONE_BRICKS, 2, Blocks.CRACKED_STONE_BRICKS, 1);

    // ------------------------------------------------------------------ cilindro

    /** Casco, suelos y techo del cilindro y vaciado de las tres plantas. */
    private static void cylinder(Canvas c) {
        c.columns(0, FACADE_Z1 + 1, W - 1, D - 1, (x, z) -> {
            double r = radius(x, z);
            if (r > RO) return;
            boolean in = r <= RI;
            c.set(x, F3 - 1, z, CONCRETE);
            for (int y = F3; y <= ROOF; y++) {
                if (in) {
                    boolean floor = y == F3 || y == F2 || y == F1;
                    c.set(x, y, z, y == ROOF ? CONCRETE.pick(c.noise(x, y, z)) : floor ? FLOOR_P.pick(c.noise(x, y, z)) : AIR_STATE);
                } else {
                    // Franja amarilla de seguridad a media altura de cada planta, en la cara interior del muro.
                    boolean band = r <= RI + 1.0 && ((y - F3 - 3) % 7 == 0) && y < ROOF;
                    c.set(x, y, z, band ? Blocks.YELLOW_CONCRETE.defaultBlockState() : (r <= RI + 1.0 ? WALL_IN : CONCRETE).pick(c.noise(x, y, z)));
                }
            }
        });
    }

    private static final BlockState AIR_STATE = Blocks.AIR.defaultBlockState();

    /**
     * Dos tramos de escalera de 7 peldaños y 4 de ancho que suben hacia el norte: planta 1↔2 al este (x 14-17)
     * y planta 2↔3 al oeste (x 6-9), con barandilla alrededor de los huecos del suelo.
     */
    private static void stairways(Canvas c) {
        for (int x = 14; x <= 17; x++) {
            for (int k = 0; k < 7; k++) {
                int z = 17 + k, y = F2 + 1 + k;
                c.set(x, y, z, stairs(Blocks.POLISHED_ANDESITE_STAIRS, Direction.NORTH));
                if (k < 6) c.air(x, y + 1, z, x, F1, z);
            }
        }
        for (int x = 6; x <= 9; x++) {
            for (int k = 0; k < 7; k++) {
                int z = 17 + k, y = F3 + 1 + k;
                c.set(x, y, z, stairs(Blocks.POLISHED_ANDESITE_STAIRS, Direction.NORTH));
                if (k < 6) c.air(x, y + 1, z, x, F2, z);
            }
        }
        // Barandillas: hueco este en la planta 1 (alrededor de x 14-17, z 17-22) y hueco oeste en la planta 2 (x 6-9).
        for (int z = 17; z <= 22; z++) {
            block(c, 13, F1 + 1, z, Blocks.IRON_BARS.defaultBlockState());
            block(c, 18, F1 + 1, z, Blocks.IRON_BARS.defaultBlockState());
            block(c, 10, F2 + 1, z, Blocks.IRON_BARS.defaultBlockState());
            block(c, 5, F2 + 1, z, Blocks.IRON_BARS.defaultBlockState());
        }
        for (int x = 14; x <= 17; x++) block(c, x, F1 + 1, 16, Blocks.IRON_BARS.defaultBlockState());
        for (int x = 6; x <= 9; x++) block(c, x, F2 + 1, 16, Blocks.IRON_BARS.defaultBlockState());
    }

    // ------------------------------------------------------------------ muebles (con guarda: solo dentro del cilindro)

    private static void chest(Canvas c, int x, int y, int z, Direction face, ResourceLocation loot) {
        if (roomy(x, z)) c.container(x, y, z, facing(Blocks.CHEST, face), loot);
    }

    private static void barrel(Canvas c, int x, int y, int z, ResourceLocation loot) {
        if (roomy(x, z)) c.container(x, y, z, facing(Blocks.BARREL, Direction.UP), loot);
    }

    private static void block(Canvas c, int x, int y, int z, BlockState state) {
        if (roomy(x, z)) c.set(x, y, z, state);
    }

    private static void crate(Canvas c, int x, int y, int z, Direction face, SupplyCrateBlock.Kind kind) {
        if (roomy(x, z)) c.crate(x, y, z, face, kind, false);
    }

    /** Cama este-oeste (los pies en x, la cabecera hacia {@code toward}); solo si cabe entera. */
    private static void bed(Canvas c, int x, int y, int z, Direction toward, net.minecraft.world.level.block.Block color) {
        if (roomy(x, z) && roomy(x + toward.getStepX(), z)) c.bed(x, y, z, color, toward);
    }

    private static void lantern(Canvas c, int x, int y, int z, net.minecraft.world.level.block.Block lantern) {
        if (roomy(x, z)) c.set(x, y, z, hangingLantern(lantern));
    }

    /** Planta 1: puesto de mando junto a la entrada: radio, mapa, armería y sacos terreros. */
    private static void level1(Canvas c) {
        int y = F1 + 1;
        // Sacos terreros y armero junto a la boca del túnel.
        for (int x : new int[]{8, 9, 14, 15}) block(c, x, y, 16, Blocks.SMOOTH_SANDSTONE.defaultBlockState());
        for (int x : new int[]{8, 15}) block(c, x, y + 1, 16, slab(Blocks.SMOOTH_SANDSTONE_SLAB, false));
        if (roomy(8, 17)) c.armorStand(8, y, 17, Direction.NORTH, new ItemStack(Items.IRON_HELMET), new ItemStack(Items.CHAINMAIL_CHESTPLATE),
                new ItemStack(Items.LEATHER_LEGGINGS), new ItemStack(Items.LEATHER_BOOTS));
        barrel(c, 8, y, 18, RATIONS);
        // Mesa de mando con la radio contra la pared norte.
        block(c, 10, y, 30, Blocks.CRAFTING_TABLE.defaultBlockState());
        block(c, 11, y, 30, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        block(c, 12, y, 30, Blocks.SMITHING_TABLE.defaultBlockState());
        block(c, 13, y, 30, Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        c.radio(11, y + 1, 30, Direction.SOUTH, 2, F3 - 1, FACADE_Z0, W - 3, ROOF, D - 1, 11, y, 19, "silo");
        block(c, 12, y + 1, 30, Blocks.LANTERN.defaultBlockState());
        // Mesa redonda de reuniones.
        for (int x = 11; x <= 12; x++) {
            block(c, x, y, 26, Blocks.OAK_FENCE.defaultBlockState());
            block(c, x, y + 1, 26, slab(Blocks.SPRUCE_SLAB, true));
        }
        block(c, 10, y, 26, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
        block(c, 13, y, 26, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
        block(c, 11, y, 25, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
        block(c, 12, y, 27, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        block(c, 11, y + 2, 26, Blocks.LANTERN.defaultBlockState());
        // Armería al nordeste y al oeste.
        crate(c, 16, y, 28, Direction.WEST, SupplyCrateBlock.Kind.ARMORY);
        crate(c, 17, y, 27, Direction.WEST, SupplyCrateBlock.Kind.THROWABLES);
        chest(c, 17, y, 28, Direction.SOUTH, AMMO);
        if (roomy(18, 25)) c.ammoPile(18, y, 25);
        chest(c, 5, y, 25, Direction.EAST, AMMO);
        barrel(c, 5, y, 26, RATIONS);
        chest(c, 6, y, 28, Direction.SOUTH, SUPPLIES);
        if (roomy(6, 22)) c.armorStand(6, y, 22, Direction.EAST, new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE));
        lantern(c, 12, F1 + 5, 19, Blocks.LANTERN);
        lantern(c, 9, F1 + 5, 25, Blocks.LANTERN);
        lantern(c, 15, F1 + 5, 25, Blocks.LANTERN);
        lantern(c, 12, F1 + 5, 28, Blocks.SOUL_LANTERN);
        lantern(c, 12, F1 + 5, 15, Blocks.SOUL_LANTERN);
        decay(c, F1 + 1, 3);
    }

    /** Planta 2: dormitorios, cocina y enfermería. */
    private static void level2(Canvas c) {
        int y = F2 + 1;
        // Camas (solo este-oeste) contra el muro, con baúl a los pies.
        bed(c, 6, y, 19, Direction.WEST, Blocks.GRAY_BED);
        bed(c, 6, y, 26, Direction.WEST, Blocks.GRAY_BED);
        bed(c, 17, y, 26, Direction.EAST, Blocks.GRAY_BED);
        bed(c, 8, y, 28, Direction.EAST, Blocks.GRAY_BED);
        bed(c, 12, y, 28, Direction.EAST, Blocks.GRAY_BED);
        barrel(c, 7, y, 19, RATIONS);
        barrel(c, 7, y, 26, SUPPLIES);
        barrel(c, 16, y, 26, RATIONS);
        // Cocina al sur: hornillos, fregadero y despensa.
        block(c, 9, y, 17, facing(Blocks.SMOKER, Direction.NORTH));
        block(c, 10, y, 17, facing(Blocks.FURNACE, Direction.NORTH));
        block(c, 11, y, 17, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
        barrel(c, 12, y, 17, RATIONS);
        chest(c, 13, y, 17, Direction.NORTH, RATIONS);
        // Enfermería al norte.
        crate(c, 10, y, 29, Direction.SOUTH, SupplyCrateBlock.Kind.MEDICAL);
        crate(c, 11, y, 29, Direction.SOUTH, SupplyCrateBlock.Kind.MEDICAL);
        block(c, 14, y, 28, Blocks.BREWING_STAND.defaultBlockState());
        // Mesa común entre los dos huecos de escalera.
        for (int x : new int[]{11, 12}) {
            block(c, x, y, 21, Blocks.OAK_FENCE.defaultBlockState());
            block(c, x, y + 1, 21, slab(Blocks.SPRUCE_SLAB, true));
        }
        block(c, 11, y, 20, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
        block(c, 12, y, 22, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        block(c, 11, y + 2, 21, Blocks.LANTERN.defaultBlockState());
        lantern(c, 9, F2 + 6, 19, Blocks.LANTERN);
        lantern(c, 12, F2 + 6, 18, Blocks.SOUL_LANTERN);
        lantern(c, 12, F2 + 6, 26, Blocks.LANTERN);
        lantern(c, 12, F2 + 6, 28, Blocks.SOUL_LANTERN);
        decay(c, F2 + 1, 2);
    }

    /** Planta 3: generadores, depósitos de combustible y almacén. */
    private static void level3(Canvas c) {
        int y = F3 + 1;
        // Dos depósitos cilíndricos de hormigón blanco con tubos y válvulas.
        for (int[] t : new int[][]{{16, 19}, {16, 27}}) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (!roomy(t[0] + dx, t[1] + dz)) continue;
                    c.fill(t[0] + dx, y, t[1] + dz, t[0] + dx, y + 4, t[1] + dz, Blocks.WHITE_CONCRETE.defaultBlockState());
                }
            }
            block(c, t[0], y + 5, t[1], slab(Blocks.SMOOTH_STONE_SLAB, false));
            block(c, t[0] - 2, y, t[1], Blocks.IRON_BARS.defaultBlockState());
            block(c, t[0] - 2, y + 1, t[1], Blocks.IRON_BARS.defaultBlockState());
            c.fill(t[0] - 3, y + 3, t[1], t[0] - 2, y + 3, t[1], Blocks.IRON_BARS.defaultBlockState());
        }
        // Grupo electrógeno al oeste: hornos de fundición con chimenea y pararrayos.
        for (int z : new int[]{26, 28}) {
            block(c, 6, y, z, facing(Blocks.BLAST_FURNACE, Direction.EAST));
            block(c, 7, y, z, facing(Blocks.BLAST_FURNACE, Direction.EAST));
            block(c, 6, y + 1, z, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            block(c, 7, y + 1, z, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            block(c, 6, y + 2, z, Blocks.LIGHTNING_ROD.defaultBlockState());
            block(c, 7, y + 2, z, Blocks.CHAIN.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        }
        // Almacén: cajas, munición, cofres de piezas y de suministros.
        crate(c, 11, y, 30, Direction.SOUTH, SupplyCrateBlock.Kind.MEDICAL);
        crate(c, 12, y, 30, Direction.SOUTH, SupplyCrateBlock.Kind.ARMORY);
        crate(c, 13, y, 30, Direction.SOUTH, SupplyCrateBlock.Kind.THROWABLES);
        chest(c, 10, y, 30, Direction.SOUTH, PARTS);
        chest(c, 14, y, 29, Direction.SOUTH, SUPPLIES);
        chest(c, 12, y, 16, Direction.NORTH, AMMO);
        chest(c, 11, y, 16, Direction.NORTH, PARTS);
        barrel(c, 13, y, 16, RATIONS);
        if (roomy(14, 17)) c.ammoPile(14, y, 17);
        lantern(c, 12, F3 + 6, 20, Blocks.LANTERN);
        lantern(c, 9, F3 + 6, 27, Blocks.SOUL_LANTERN);
        lantern(c, 15, F3 + 6, 24, Blocks.LANTERN);
        lantern(c, 12, F3 + 6, 28, Blocks.SOUL_LANTERN);
        decay(c, F3 + 1, 3);
    }

    /** Telarañas, musgo y goteras en una planta. */
    private static void decay(Canvas c, int y, int strength) {
        c.columns(2, FACADE_Z1 + 2, W - 3, D - 2, (x, z) -> {
            if (!roomy(x, z) || !c.get(x, y, z).isAir() || !c.get(x, y - 1, z).canOcclude()) return;
            float r = c.noise(x, y + 70, z);
            if (r < 0.015f * strength) c.set(x, y, z, Blocks.MOSS_CARPET.defaultBlockState());
            else if (r < 0.03f * strength) c.set(x, y, z, Blocks.COBWEB.defaultBlockState());
        });
    }

    /** Chimenea de ventilación y antena sobre la cima de la loma. */
    private static void roof(Canvas c) {
        int top = G - 1 + earthTop(12, 26);
        for (int x : new int[]{11, 12}) {
            for (int z : new int[]{26, 27}) {
                c.fill(x, top + 1, z, x, top + 2, z, Blocks.GRAY_CONCRETE.defaultBlockState());
            }
        }
        c.fill(11, top + 3, 26, 12, top + 3, 27, Blocks.IRON_BARS.defaultBlockState());
        c.fill(12, top + 4, 27, 12, Math.min(H - 1, top + 6), 27, Blocks.LIGHTNING_ROD.defaultBlockState());
    }
}
