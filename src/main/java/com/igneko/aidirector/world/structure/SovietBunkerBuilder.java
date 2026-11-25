package com.igneko.aidirector.world.structure;

import com.igneko.aidirector.core.TheAIDirector;
import com.igneko.aidirector.registry.ModBlocks;
import com.igneko.aidirector.world.saferoom.SupplyCrateBlock;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import static com.igneko.aidirector.world.structure.Canvas.*;

/**
 * Variante 4 — Búnker de bóveda semienterrado, de hormigón envejecido (referencia: los refugios de la
 * era soviética en mitad del bosque). Un túnel de cañón con arco, cubierto de tierra y vegetación salvo la
 * cresta de hormigón; fachada con portones, troneras redondas y enredaderas.
 *
 * <pre>
 *  z=0..4    explanada de hormigón con dientes de dragón
 *  z=5..6    fachada de arco con la compuerta (puertas de refugio)   ┐
 *  z=7..28   nave abovedada x 5-14: vestíbulo, literas, mesas,        │ zona segura
 *            cocina, radio y almacén                                  │
 *  z=29..31  muro trasero                                             ┘
 * </pre>
 * Sección: muros rectos hasta y = 4 y semicírculo encima (radio interior 4,9, exterior 6,6).
 */
final class SovietBunkerBuilder {

    private static final int W = SafeRoomVariant.SOVIET.width(), D = SafeRoomVariant.SOVIET.depth(), H = SafeRoomVariant.SOVIET.height();
    private static final int G = SafeRoomVariant.SOVIET.groundLevel();
    /** El suelo del refugio queda a ras del terreno: la entrada es a nivel, sin trinchera. */
    private static final int FLOOR = G - 1;
    private static final double CX = 10.0, CY = 3.0, RI = 4.9, RO = 6.6;
    private static final int FRONT = 5, BACK = 29;

    private static final Palette CONCRETE = Palette.weighted(Blocks.LIGHT_GRAY_CONCRETE, 5, Blocks.GRAY_CONCRETE, 2,
            Blocks.CRACKED_STONE_BRICKS, 1, Blocks.MOSSY_STONE_BRICKS, 1, Blocks.STONE_BRICKS, 1);
    private static final Palette FLOOR_P = Palette.weighted(Blocks.SMOOTH_STONE, 4, Blocks.POLISHED_ANDESITE, 3, Blocks.STONE, 1,
            Blocks.CRACKED_STONE_BRICKS, 1);
    private static final Palette FRAME = Palette.weighted(Blocks.STONE_BRICKS, 3, Blocks.CRACKED_STONE_BRICKS, 1, Blocks.POLISHED_ANDESITE, 1);
    private static final Palette APRON = Palette.weighted(Blocks.LIGHT_GRAY_CONCRETE, 3, Blocks.GRAVEL, 2, Blocks.CRACKED_STONE_BRICKS, 2,
            Blocks.MOSSY_COBBLESTONE, 1);
    private static final Palette EARTH = Palette.weighted(Blocks.DIRT, 6, Blocks.COARSE_DIRT, 1, Blocks.ROOTED_DIRT, 1);

    private static final ResourceLocation RATIONS = BunkerBuilder.loot("rations");
    private static final ResourceLocation AMMO = BunkerBuilder.loot("ammo");
    private static final ResourceLocation SUPPLIES = BunkerBuilder.loot("supplies");
    private static final ResourceLocation PARTS = BunkerBuilder.loot("parts");

    private SovietBunkerBuilder() {}

    static void build(Canvas c) {
        mound(c);
        shell(c);
        interior(c);
        apron(c);
        facade(c);
        furnishing(c);
        roofDetails(c);
    }

    // ------------------------------------------------------------------ geometría de la sección

    /** Distancia del centro de la celda (x, y) al eje del arco (en los muros rectos solo cuenta la x). */
    private static double radius(int x, int y) {
        double dx = x + 0.5 - CX, yc = y + 0.5;
        return yc < CY ? Math.abs(dx) : Math.hypot(dx, yc - CY);
    }

    private static boolean hollow(int x, int y) {
        return y >= G && radius(x, y) <= RI;
    }

    private static boolean solid(int x, int y) {
        return radius(x, y) <= RO;
    }

    // ------------------------------------------------------------------ exterior

    /** Altura de la tierra sobre el suelo en la columna (x, z): un lomo que cubre casi todo el arco. */
    private static int earthTop(int x, int z) {
        double tx = Math.abs(x + 0.5 - CX) / 10.5;
        if (tx >= 1) return 0;
        // La tierra baja delante (para que se vea la cara del arco) y detrás (el lomo se aplana).
        double front = Math.min(1.0, Math.max(0.0, (z - FRONT + 1) / 5.0));
        double back = z <= 26 ? 1.0 : Math.max(0.25, 1.0 - (z - 26) / 6.0);
        return (int) Math.round(10.5 * (1 - tx * tx) * front * back);
    }

    private static void mound(Canvas c) {
        c.columns(0, FRONT, W - 1, D - 1, (x, z) -> {
            int top = earthTop(x, z);
            if (top < G) return;
            c.foundation(x, FLOOR - 1, z, Blocks.DIRT.defaultBlockState());
            for (int y = FLOOR; y <= top; y++) {
                if (solid(x, y)) continue;
                c.set(x, y, z, y == top ? cap(c, x, y, z) : EARTH.pick(c.noise(x, y, z)));
            }
            // Vegetación sobre la tierra (no sobre la cresta de hormigón).
            if (!solid(x, top)) plant(c, x, top + 1, z);
            c.air(x, top + 2, z, x, H - 1, z);
        });
    }

    private static BlockState cap(Canvas c, int x, int y, int z) {
        float r = c.noise(x, y + 9, z);
        return r < 0.60f ? Blocks.GRASS_BLOCK.defaultBlockState() : r < 0.78f ? Blocks.MOSS_BLOCK.defaultBlockState()
                : r < 0.90f ? Blocks.PODZOL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
    }

    private static void plant(Canvas c, int x, int y, int z) {
        float r = c.noise(x, y, z);
        BlockState plant = r < 0.16f ? Blocks.FERN.defaultBlockState()
                : r < 0.34f ? Blocks.GRASS.defaultBlockState()
                : r < 0.40f ? Blocks.AZALEA.defaultBlockState()
                : r < 0.50f ? Blocks.MOSS_CARPET.defaultBlockState()
                : r < 0.53f ? Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 2)
                : null;
        if (plant != null) c.set(x, y, z, plant);
    }

    /** Hormigón del arco, el suelo y los muros de testa. */
    private static void shell(Canvas c) {
        c.columns(0, FRONT, W - 1, D - 1, (x, z) -> {
            if (solid(x, FLOOR)) c.set(x, FLOOR, z, FLOOR_P);
            for (int y = FLOOR + 1; y <= G + 9; y++) {
                if (!solid(x, y)) continue;
                boolean cap = z < FRONT + 2 || z >= BACK;
                if (cap || !hollow(x, y)) c.set(x, y, z, CONCRETE);
            }
        });
        // Costillas de refuerzo cada 6 bloques: bandas más oscuras en la cara interior del arco.
        for (int z = FRONT + 5; z < BACK; z += 6) {
            c.columns(0, z, W - 1, z, (x, zz) -> {
                for (int y = G; y <= G + 9; y++) {
                    if (hollow(x, y) || !solid(x, y) || radius(x, y) > RI + 1.1) continue;
                    c.set(x, y, zz, Blocks.GRAY_CONCRETE.defaultBlockState());
                }
            });
        }
    }

    /** Vacía la nave (el aire va al final para que las costillas no la cierren). */
    private static void interior(Canvas c) {
        c.columns(0, FRONT + 2, W - 1, BACK - 1, (x, z) -> {
            for (int y = G; y <= G + 8; y++) if (hollow(x, y)) c.set(x, y, z, Blocks.AIR.defaultBlockState());
        });
    }

    /** Fachada: marco de ladrillo, compuerta con reja, troneras redondas y enredaderas. */
    private static void facade(Canvas c) {
        // Hueco de 4 de ancho y 3 de alto atravesando los dos bloques de grosor.
        c.air(8, G, FRONT, 11, G + 2, FRONT + 1);
        for (int z = FRONT; z <= FRONT + 1; z++) {
            for (int y = G; y <= G + 3; y++) {
                c.set(7, y, z, FRAME);
                c.set(12, y, z, FRAME);
            }
            c.fill(7, G + 3, z, 12, G + 3, z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        }
        // Puertas del refugio al fondo del hueco (la entrada queda remetida un bloque) y rejas a los lados.
        c.doubleDoor(9, G, FRONT + 1, ModBlocks.SAFE_ROOM_DOOR.get());
        c.fill(8, G, FRONT + 1, 8, G + 1, FRONT + 1, Blocks.IRON_BARS.defaultBlockState());
        c.fill(11, G, FRONT + 1, 11, G + 1, FRONT + 1, Blocks.IRON_BARS.defaultBlockState());
        c.fill(8, G + 2, FRONT + 1, 11, G + 2, FRONT + 1, Blocks.IRON_BARS.defaultBlockState());
        // Troneras redondas (ojos de buey) a los lados, con marco más claro.
        for (int x : new int[]{5, 13}) {
            c.fill(x, G + 2, FRONT, x + 1, G + 3, FRONT, Blocks.TINTED_GLASS.defaultBlockState());
            c.fill(x - 1, G + 4, FRONT, x + 2, G + 4, FRONT, Blocks.STONE_BRICKS.defaultBlockState());
            c.fill(x - 1, G + 1, FRONT, x + 2, G + 1, FRONT, Blocks.STONE_BRICKS.defaultBlockState());
            c.fill(x - 1, G + 2, FRONT, x - 1, G + 3, FRONT, Blocks.STONE_BRICKS.defaultBlockState());
            c.fill(x + 2, G + 2, FRONT, x + 2, G + 3, FRONT, Blocks.STONE_BRICKS.defaultBlockState());
        }
        // Enredaderas que cuelgan sobre la fachada y musgo en las juntas.
        for (int x = 4; x <= 15; x++) {
            if (!c.chance(x, 7, FRONT, 0.55f)) continue;
            int top = G + 5 + (x % 3);
            int len = 2 + (int) (c.noise(x, 1, FRONT) * 4);
            for (int i = 0; i < len; i++) {
                int y = top - i;
                if (c.get(x, y, FRONT - 1).isAir() && solid(x, y)) {
                    c.set(x, y, FRONT - 1, Blocks.VINE.defaultBlockState().setValue(VineBlock.NORTH, true));
                }
            }
        }
    }

    /** Explanada de hormigón agrietado con dientes de dragón y postes oxidados. */
    private static void apron(Canvas c) {
        c.columns(3, 0, 16, FRONT - 1, (x, z) -> {
            c.foundation(x, FLOOR - 1, z, Blocks.DIRT.defaultBlockState());
            boolean inside = x >= 5 && x <= 14;
            c.set(x, FLOOR, z, inside ? APRON.pick(c.noise(x, FLOOR, z)) : Blocks.COARSE_DIRT.defaultBlockState());
            c.air(x, G, z, x, G + 6, z);
            if (inside && c.chance(x, G, z, 0.05f)) c.set(x, G, z, Blocks.MOSS_CARPET.defaultBlockState());
        });
        // Dientes de dragón: bloques de hormigón a lo largo de los lados de la explanada.
        for (int z : new int[]{1, 3}) {
            for (int x : new int[]{3, 16}) {
                c.set(x, G, z, Blocks.GRAY_CONCRETE.defaultBlockState());
                if (c.chance(x, G, z, 0.5f)) c.set(x, G + 1, z, Blocks.GRAY_CONCRETE.defaultBlockState());
            }
        }
        for (int z : new int[]{0, 2, 4}) {
            c.set(4, G, z, Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState());
            c.set(15, G, z, Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState());
        }
        c.set(7, G, 1, Blocks.COBWEB.defaultBlockState());
        c.set(12, G, 3, facing(Blocks.BARREL, Direction.UP));
    }

    // ------------------------------------------------------------------ interior

    private static void furnishing(Canvas c) {
        // Vestíbulo: sacos terreros a los lados del pasillo, armero y cajas.
        for (int x : new int[]{7, 8, 11, 12}) c.set(x, G, 8, Blocks.SMOOTH_SANDSTONE.defaultBlockState());
        for (int x : new int[]{7, 12}) c.set(x, G + 1, 8, slab(Blocks.SMOOTH_SANDSTONE_SLAB, false));
        c.armorStand(6, G, 9, Direction.EAST, new ItemStack(Items.IRON_HELMET), new ItemStack(Items.CHAINMAIL_CHESTPLATE),
                new ItemStack(Items.LEATHER_LEGGINGS), new ItemStack(Items.LEATHER_BOOTS));
        c.container(5, G, 8, facing(Blocks.CHEST, Direction.EAST), AMMO);
        c.container(14, G, 8, facing(Blocks.BARREL, Direction.UP), RATIONS);
        c.container(14, G, 9, facing(Blocks.BARREL, Direction.UP), RATIONS);
        c.set(10, G + 5, 8, hangingLantern(Blocks.SOUL_LANTERN));

        // Literas a ambos lados (cama, losa y cama), con baúles a los pies.
        for (int z = 11; z <= 19; z += 2) {
            c.bed(6, G, z, Blocks.GRAY_BED, Direction.WEST);
            c.fill(5, G + 1, z, 6, G + 1, z, slab(Blocks.SPRUCE_SLAB, true));
            c.bed(6, G + 2, z, Blocks.GREEN_BED, Direction.WEST);
            c.bed(13, G, z, Blocks.GRAY_BED, Direction.EAST);
            c.fill(13, G + 1, z, 14, G + 1, z, slab(Blocks.SPRUCE_SLAB, true));
            c.bed(13, G + 2, z, Blocks.GREEN_BED, Direction.EAST);
            if (z % 4 == 3) {
                c.container(6, G, z + 1, facing(Blocks.BARREL, Direction.UP), RATIONS);
                c.container(13, G, z + 1, facing(Blocks.BARREL, Direction.UP), SUPPLIES);
            }
        }
        // Mesas con bancos y una lámpara.
        for (int z : new int[]{14, 18}) {
            c.fill(9, G, z, 10, G, z, Blocks.OAK_FENCE.defaultBlockState());
            c.fill(9, G + 1, z, 10, G + 1, z, slab(Blocks.SPRUCE_SLAB, true));
            c.set(8, G, z, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
            c.set(11, G, z, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
            c.set(9, G + 2, z, Blocks.LANTERN.defaultBlockState());
        }

        // Fondo: cocina al oeste, radio y mesas de trabajo al centro, almacén al este.
        c.set(5, G, 27, facing(Blocks.SMOKER, Direction.EAST));
        c.set(5, G, 26, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
        c.container(5, G, 25, facing(Blocks.BARREL, Direction.UP), RATIONS);
        c.container(6, G, 28, facing(Blocks.BARREL, Direction.SOUTH), RATIONS);
        c.set(7, G, 28, Blocks.CRAFTING_TABLE.defaultBlockState());
        c.set(8, G, 28, Blocks.SMITHING_TABLE.defaultBlockState());
        c.set(9, G, 28, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        c.radio(9, G + 1, 28, Direction.SOUTH, 3, FLOOR, FRONT, 16, G + 9, D - 1, 12, G, 22, "soviet");
        c.set(10, G + 1, 28, Blocks.LANTERN.defaultBlockState());
        c.set(10, G, 28, Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        c.container(11, G, 28, facing(Blocks.CHEST, Direction.SOUTH), PARTS);
        c.crate(12, G, 28, Direction.SOUTH, SupplyCrateBlock.Kind.MEDICAL, false);
        c.crate(13, G, 28, Direction.SOUTH, SupplyCrateBlock.Kind.MEDICAL, false);
        c.crate(14, G, 27, Direction.WEST, SupplyCrateBlock.Kind.ARMORY, false);
        c.crate(14, G, 26, Direction.WEST, SupplyCrateBlock.Kind.THROWABLES, false);
        c.container(14, G, 25, facing(Blocks.CHEST, Direction.WEST), AMMO);
        c.container(14, G, 24, facing(Blocks.CHEST, Direction.WEST), SUPPLIES);
        c.ammoPile(14, G, 23);
        c.armorStand(13, G, 21, Direction.WEST, new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE));

        // Luz de emergencia colgada del arco: casi todas apagadas.
        for (int z : new int[]{12, 17, 22, 26}) {
            c.set(z % 2 == 0 ? 9 : 10, G + 5, z, hangingLantern(z == 22 ? Blocks.SOUL_LANTERN : Blocks.LANTERN));
        }
        // Humedad: liquen, telarañas y musgo.
        BunkerBuilder.lichen(c, 5, FRONT + 2, 14, BACK - 1, G, G + 3);
        c.columns(5, FRONT + 2, 14, BACK - 1, (x, z) -> {
            float r = c.noise(x, 40, z);
            if (c.get(x, G, z).isAir() && c.get(x, FLOOR, z).canOcclude()) {
                if (r < 0.04f) c.set(x, G, z, Blocks.MOSS_CARPET.defaultBlockState());
                else if (r < 0.055f) c.set(x, G, z, Blocks.COBWEB.defaultBlockState());
            }
        });
    }

    /** Chimeneas de ventilación que asoman del lomo: tubos de hormigón con rejilla. */
    private static void roofDetails(Canvas c) {
        for (int z : new int[]{12, 22}) {
            int base = earthTop(9, z) + 1;
            for (int x : new int[]{9, 10}) {
                for (int dz = 0; dz <= 1; dz++) {
                    c.fill(x, base, z + dz, x, base + 1, z + dz, Blocks.GRAY_CONCRETE.defaultBlockState());
                }
            }
            c.fill(9, base + 2, z, 10, base + 2, z + 1, Blocks.IRON_BARS.defaultBlockState());
        }
    }
}
