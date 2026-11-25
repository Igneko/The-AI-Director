package com.igneko.aidirector.world.structure;

import com.igneko.aidirector.registry.ModEntities;
import com.igneko.aidirector.world.saferoom.SupplyCrateBlock;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

import static com.igneko.aidirector.world.structure.Canvas.facing;
import static com.igneko.aidirector.world.structure.Canvas.hangingLantern;
import static com.igneko.aidirector.world.structure.Canvas.log;
import static com.igneko.aidirector.world.structure.Canvas.slab;
import static com.igneko.aidirector.world.structure.Canvas.stairs;
import static com.igneko.aidirector.world.structure.Props.AIR;
import static com.igneko.aidirector.world.structure.Props.loot;
import static com.igneko.aidirector.world.structure.Props.s;

/**
 * Segmento de una línea de metro: estación + mitad de túnel a cada lado + acceso desde la superficie.
 *
 * <pre>
 *  x →  (a lo largo de la línea, 256)            z ↑ (ancho, 176)
 *  z 133-148  escaleras hasta el suelo            · portal en un montículo de tierra y roca
 *  z 110-132  pasillo de entrada                   ·
 *  z  98-109  pozo de escaleras en zigzag (x 113-144), salas de servicio en los rellanos
 *  z  81- 97  vestíbulo con tornos (x 112-143) · tiendas / salas a los lados
 *  z  67- 78  andén B
 *  z  53- 66  dos vías anchas (traviesas y carriles)  ← el túnel sigue hasta los bordes x 0 / 255
 *  z  41- 52  andén A
 *  z  22- 38  salas del personal (oficina, seguridad, almacén, cámara de Olympia)
 * </pre>
 * La estación queda en la zona de pizarra profunda (y = −42); arriba del todo, el acceso.
 */
final class MetroBuilder {

    private MetroBuilder() {}

    static final int W = 256, D = 176;
    /** Altura del mundo de la y local 0, suelo de los andenes y centro de la estación. */
    static final int BASE_Y = -48, SF = 6, STATION_Z = 60;
    static final int SX0 = 68, SX1 = 187;
    static final int ZW0 = 40, ZW1 = 79, PA0 = 41, PA1 = 52, TR0 = 53, TR1 = 66, PB0 = 67, PB1 = 78;
    private static final int[] RAILS = {54, 57, 62, 65};
    // Pozo de escaleras: carriles A y B, rellanos oeste y este, tramos de 16.
    private static final int SH_X0 = 113, SH_X1 = 144, LW0 = 115, LW1 = 120, LE0 = 137, LE1 = 142, FL0 = 121, FL1 = 136;
    private static final int LANE_A0 = 100, LANE_A1 = 102, LANE_B0 = 105, LANE_B1 = 107, FLIGHT = 16;

    /** Altura total del segmento según la altura local de la superficie (−1 = sin salida). */
    static int height(int surfaceLocal) {
        return surfaceLocal < 0 ? top(surfaceLocal) + 8 : Math.max(top(surfaceLocal), surfaceLocal) + 22;
    }

    /** Altura local del último rellano: el tramo de escaleras más alto que no asoma del suelo. */
    static int top(int surfaceLocal) {
        int n = surfaceLocal < 0 ? 3 : Math.max(2, (surfaceLocal - SF) / FLIGHT);
        return SF + n * FLIGHT;
    }

    // ================================================================== temática de cada estación

    enum Station {
        HIGHFIRE("HIGHFIRE", "1 / 3",
                Palette.weighted(Blocks.WHITE_TERRACOTTA, 4, Blocks.SMOOTH_STONE, 2, Blocks.LIGHT_GRAY_CONCRETE, 2, Blocks.CRACKED_STONE_BRICKS, 1),
                Palette.weighted(Blocks.SMOOTH_STONE, 3, Blocks.POLISHED_ANDESITE, 2, Blocks.CRACKED_STONE_BRICKS, 1, Blocks.STONE_BRICKS, 1),
                s(Blocks.YELLOW_TERRACOTTA), s(Blocks.STONE_BRICKS), Blocks.STONE_BRICK_STAIRS, Props.Color.BLUE),
        PROMETEUS("PROMETEUS", "2 / 3",
                Palette.weighted(Blocks.QUARTZ_BRICKS, 4, Blocks.SMOOTH_QUARTZ, 3, Blocks.WHITE_CONCRETE, 1, Blocks.CHISELED_QUARTZ_BLOCK, 1),
                Palette.weighted(Blocks.POLISHED_DIORITE, 3, Blocks.SMOOTH_QUARTZ, 2, Blocks.WHITE_GLAZED_TERRACOTTA, 1),
                s(Blocks.YELLOW_GLAZED_TERRACOTTA), s(Blocks.QUARTZ_PILLAR), Blocks.QUARTZ_STAIRS, Props.Color.RED),
        OLYMPIA("OLYMPIA", "3 / 3",
                Palette.weighted(Blocks.DEEPSLATE_TILES, 4, Blocks.POLISHED_DEEPSLATE, 2, Blocks.POLISHED_BLACKSTONE_BRICKS, 2,
                        Blocks.CRACKED_DEEPSLATE_TILES, 1),
                Palette.weighted(Blocks.POLISHED_BLACKSTONE, 3, Blocks.DEEPSLATE_BRICKS, 2, Blocks.CRACKED_DEEPSLATE_BRICKS, 1),
                s(Blocks.GILDED_BLACKSTONE), s(Blocks.POLISHED_BASALT), Blocks.POLISHED_BLACKSTONE_STAIRS, Props.Color.GRAY);

        final String name, index;
        final Palette walls, floor;
        final BlockState accent, pillar;
        final Block stairs;
        final Props.Color train;

        Station(String name, String index, Palette walls, Palette floor, BlockState accent, BlockState pillar, Block stairs, Props.Color train) {
            this.name = name;
            this.index = index;
            this.walls = walls;
            this.floor = floor;
            this.accent = accent;
            this.pillar = pillar;
            this.stairs = stairs;
            this.train = train;
        }
    }

    /** Muros de túneles y servicios: nada que los manantiales de agua o lava puedan atravesar. */
    private static final Palette SHELL = Palette.weighted(Blocks.STONE_BRICKS, 4, Blocks.CRACKED_STONE_BRICKS, 2, Blocks.MOSSY_STONE_BRICKS, 2,
            Blocks.DEEPSLATE_BRICKS, 2, Blocks.CRACKED_DEEPSLATE_BRICKS, 1, Blocks.GRAY_CONCRETE, 1);
    private static final Palette SERVICE_FLOOR = Palette.weighted(Blocks.SMOOTH_STONE, 3, Blocks.POLISHED_ANDESITE, 2, Blocks.GRAVEL, 1,
            Blocks.CRACKED_STONE_BRICKS, 1);
    private static final Palette BALLAST = Palette.weighted(Blocks.GRAVEL, 3, Blocks.COBBLED_DEEPSLATE, 1, Blocks.POLISHED_ANDESITE, 1);
    private static final Palette RUBBLE = Palette.weighted(Blocks.COBBLED_DEEPSLATE, 3, Blocks.GRAVEL, 2, Blocks.COBBLESTONE, 2,
            Blocks.DEEPSLATE_BRICKS, 1);
    private static final Palette MOUND = Palette.weighted(Blocks.DIRT, 4, Blocks.COARSE_DIRT, 2, Blocks.STONE, 3, Blocks.COBBLESTONE, 1,
            Blocks.MOSSY_COBBLESTONE, 1);
    /** Techo claro de la cámara de Olympia: piedra blanca, sin metales que se puedan desmontar a stacks. */
    private static final Palette VAULT_CEILING = Palette.weighted(Blocks.POLISHED_DIORITE, 4, Blocks.CALCITE, 3, Blocks.DIORITE, 1);
    private static final Palette SAND_MOUND = Palette.weighted(Blocks.SAND, 4, Blocks.SANDSTONE, 3, Blocks.SMOOTH_SANDSTONE, 1,
            Blocks.COBBLESTONE, 1);
    private static final Palette PORTAL = Palette.weighted(Blocks.LIGHT_GRAY_CONCRETE, 3, Blocks.GRAY_CONCRETE, 2,
            Blocks.CRACKED_STONE_BRICKS, 2, Blocks.STONE_BRICKS, 1);
    private static final Palette APRON = Palette.weighted(Blocks.GRAVEL, 3, Blocks.CRACKED_STONE_BRICKS, 2, Blocks.COARSE_DIRT, 2,
            Blocks.LIGHT_GRAY_CONCRETE, 1, Blocks.MOSSY_COBBLESTONE, 1);

    static void build(Canvas c, int index, int surfaceLocal, int height) {
        Station st = Station.values()[Math.min(index, Station.values().length - 1)];
        boolean first = index == 0, last = index == MetroLayout.SEGMENTS - 1;
        tunnel(c, first ? 24 : 0, SX0 - 3, index * 2, index);
        tunnel(c, SX1 + 3, last ? 231 : W - 1, index * 2 + 1, index);
        if (last) deadEnd(c, 231, false);
        if (first) deadEnd(c, 24, true);
        station(c, st);
        train(c, st);
        footbridge(c, st);
        staffRooms(c, st);
        northRooms(c, st);
        ticketHall(c, st);
        shaft(c, st, surfaceLocal);
        switch (st) {
            case HIGHFIRE -> soldierCamp(c);
            case PROMETEUS -> luxury(c, st);
            case OLYMPIA -> vault(c);
        }
        guards(c, st);
    }

    // ================================================================== guardianes

    /**
     * Infectados blindados repartidos por andenes, tren, vestíbulo y salas, y los especiales que guardan
     * cada estación. Cuanto más al fondo de la línea, mejor equipados (ver {@link MetroInfested}).
     */
    private static void guards(Canvas c, Station st) {
        int t = st.ordinal();
        int[][] spots = switch (st) {
            case HIGHFIRE -> new int[][]{{90, 69}, {98, 69}, {106, 70}, {112, 74}, {116, 70}, {121, 69}, {80, 44}, {110, 49},
                    {150, 47}, {170, 44}, {128, 86}, {136, 93}, {95, 55}, {108, 55}};
            case PROMETEUS -> new int[][]{{80, 44}, {100, 48}, {120, 44}, {160, 49}, {176, 45}, {85, 70}, {110, 75}, {150, 70},
                    {170, 75}, {120, 92}, {135, 85}, {78, 88}, {157, 88}, {130, 55}};
            case OLYMPIA -> new int[][]{{80, 45}, {100, 49}, {115, 44}, {150, 48}, {170, 45}, {85, 72}, {105, 76}, {125, 70},
                    {155, 75}, {175, 70}, {113, 33}, {142, 33}, {120, 16}, {135, 16}, {124, 86}, {150, 55}};
        };
        for (int[] p : spots) c.infected(p[0], SF + 1, p[1], t);
        switch (st) {
            case HIGHFIRE -> c.special(124, SF + 1, 49, ModEntities.STRANGLER.get());
            case PROMETEUS -> c.special(128, SF + 1, 72, ModEntities.RAMMER.get());
            case OLYMPIA -> {
                c.special(128, SF + 1, 48, ModEntities.BEHEMOTH.get());
                c.special(118, SF + 1, 92, ModEntities.CORRODER.get());
            }
        }
    }

    // ================================================================== estación

    private static int ceiling(int z) {
        double dz = (z - 59.5) / 19.5;
        return SF + 10 + (int) Math.round(6 * Math.sqrt(Math.max(0, 1 - dz * dz)));
    }

    private static void station(Canvas c, Station st) {
        if (!c.touches(SX0 - 3, ZW0 - 3, SX1 + 3, ZW1 + 3)) return;
        c.fill(SX0 - 2, SF - 3, ZW0 - 2, SX1 + 2, SF + 18, ZW1 + 2, st.walls);
        c.columns(SX0, ZW0 + 1, SX1, ZW1 - 1, (x, z) -> {
            int top = ceiling(z);
            c.fill(x, SF + 1, z, x, top - 1, z, AIR);
            if (z >= TR0 && z <= TR1) {
                trackColumn(c, x, z);
            } else {
                boolean edge = z == PA1 || z == PB0;
                c.set(x, SF, z, edge ? s(Blocks.YELLOW_CONCRETE) : st.floor.pick(c.noise(x, SF, z)));
            }
            // Luminarias rotas en la bóveda: casi todas apagadas.
            if (z == 59 && (x - SX0) % 10 == 5) c.set(x, top, z, c.chance(x, top, z, 0.25f) ? s(Blocks.SHROOMLIGHT) : s(Blocks.REDSTONE_LAMP));
        });
        // Franja de color a lo largo de las paredes de fondo y portales de los túneles.
        c.fill(SX0, SF + 3, ZW0, SX1, SF + 3, ZW0, st.accent);
        c.fill(SX0, SF + 3, ZW1, SX1, SF + 3, ZW1, st.accent);
        for (int x : new int[]{SX0 - 2, SX0 - 1, SX1 + 1, SX1 + 2}) {
            for (int z = TR0; z <= TR1; z++) {
                c.fill(x, SF + 1, z, x, tunnelCeiling(z) - 1, z, AIR);
                trackColumn(c, x, z);
            }
        }
        // Pilares, bancos, papeleras, máquinas de billetes, carteles con el nombre y relojes.
        for (int x = SX0 + 6; x <= SX1 - 6; x += 12) {
            for (int z : new int[]{46, 72}) {
                c.fill(x, SF + 1, z, x + 1, Math.max(ceiling(z), ceiling(z + 1)) - 1, z + 1, st.pillar);
            }
            c.set(x + 5, SF + 1, PA0, stairs(st.stairs, Direction.SOUTH));
            c.set(x + 6, SF + 1, PA0, stairs(st.stairs, Direction.SOUTH));
            c.set(x + 5, SF + 1, PB1, stairs(st.stairs, Direction.NORTH));
            c.set(x + 6, SF + 1, PB1, stairs(st.stairs, Direction.NORTH));
            c.set(x + 8, SF + 1, PA0, s(Blocks.CAULDRON));
        }
        for (int x = SX0 + 12; x <= SX1 - 12; x += 30) {
            c.sign(x, SF + 4, PA0, Direction.NORTH, DyeColor.WHITE, "", st.name, st.index, "");
            c.sign(x, SF + 4, PB1, Direction.SOUTH, DyeColor.WHITE, "", st.name, st.index, "");
            c.set(x + 4, SF + 1, PA0, s(Blocks.POLISHED_ANDESITE));
            c.set(x + 4, SF + 2, PA0, s(Blocks.LIGHT_BLUE_STAINED_GLASS));
            c.set(x + 4, SF + 1, PB1, s(Blocks.POLISHED_ANDESITE));
            c.set(x + 4, SF + 2, PB1, s(Blocks.LIGHT_BLUE_STAINED_GLASS));
        }
        c.itemFrame(128, SF + 6, PA0, Direction.NORTH, new ItemStack(Items.CLOCK));
        c.itemFrame(128, SF + 6, PB1, Direction.SOUTH, new ItemStack(Items.MAP));
        // Unas pocas luces de emergencia colgadas: la estación está casi a oscuras.
        for (int x = SX0 + 18; x <= SX1 - 18; x += 30) {
            int z = (x / 30) % 2 == 0 ? 49 : 70;
            c.fill(x, ceiling(z) - 3, z, x, ceiling(z) - 1, z, s(Blocks.CHAIN));
            c.set(x, ceiling(z) - 4, z, hangingLantern(Blocks.SOUL_LANTERN));
        }
        // Quioscos en los andenes con botín.
        kiosk(c, SX0 + 22, PA0 + 4, st);
        kiosk(c, SX1 - 26, PB0 + 4, st);
        decay(c, SX0, ZW0 + 1, SX1, ZW1 - 1, ZW0 + 1, ZW1 - 1);
    }

    /** Lecho de vías: balasto, traviesas cada dos bloques y carriles (placas de hierro) a cuatro de ancho. */
    private static void trackColumn(Canvas c, int x, int z) {
        boolean sleeper = x % 2 == 0 && (z >= 54 && z <= 57 || z >= 62 && z <= 65);
        c.set(x, SF - 1, z, sleeper ? log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z) : BALLAST.pick(c.noise(x, SF - 1, z)));
        c.set(x, SF - 2, z, s(Blocks.DEEPSLATE_BRICKS));
        boolean rail = z == RAILS[0] || z == RAILS[1] || z == RAILS[2] || z == RAILS[3];
        if (rail) c.set(x, SF, z, s(Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE));
        else if (z == 59 || z == 60) c.set(x, SF, z, slab(Blocks.SMOOTH_STONE_SLAB, false));
        else c.set(x, SF, z, AIR);
    }

    private static void kiosk(Canvas c, int x, int z, Station st) {
        if (!c.touches(x - 1, z - 1, x + 4, z + 3)) return;
        c.fill(x, SF + 1, z, x + 3, SF + 3, z + 2, st.walls);
        c.air(x + 1, SF + 1, z + 1, x + 2, SF + 2, z + 1);
        c.fill(x, SF + 2, z, x + 3, SF + 2, z, s(Blocks.GLASS_PANE));
        c.fill(x, SF + 4, z - 1, x + 3, SF + 4, z + 3, slab(Blocks.SMOOTH_STONE_SLAB, false));
        c.container(x + 1, SF + 1, z + 1, facing(Blocks.CHEST, Direction.SOUTH), loot(st == Station.PROMETEUS ? "metro_luxury" : "metro_supply"));
        c.container(x + 2, SF + 1, z + 1, facing(Blocks.BARREL, Direction.UP), loot("metro_rations"));
        c.set(x + 1, SF + 1, z, AIR);
        c.set(x + 1, SF + 2, z, AIR);
    }

    /** Tren abandonado en la vía A: cuatro coches con puertas abiertas al andén A y botín dentro. */
    private static void train(Canvas c, Station st) {
        if (!c.touches(80, TR0, 170, TR1)) return;
        BlockState body = st.train.main, stripe = st.train.rib;
        for (int car = 0; car < 4; car++) {
            int x0 = 84 + car * 19, x1 = x0 + 17;
            c.fill(x0, SF, 54, x1, SF + 4, 57, body);
            c.fill(x0, SF + 3, 54, x1, SF + 3, 54, stripe);
            c.fill(x0, SF + 3, 57, x1, SF + 3, 57, stripe);
            c.air(x0 + 1, SF + 1, 55, x1 - 1, SF + 3, 56);
            for (int x = x0 + 1; x < x1; x++) {
                if ((x - x0) % 3 != 0) {
                    c.set(x, SF + 2, 54, s(Blocks.GLASS_PANE));
                    c.set(x, SF + 2, 57, s(Blocks.GLASS_PANE));
                }
                if ((x - x0) % 2 == 1) c.set(x, SF + 1, 56, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
            }
            for (int d : new int[]{4, 12}) c.air(x0 + d, SF + 1, 54, x0 + d + 1, SF + 2, 54);
            c.fill(x0, SF + 2, 55, x0, SF + 3, 56, s(Blocks.GRAY_STAINED_GLASS));
            c.fill(x1, SF + 2, 55, x1, SF + 3, 56, s(Blocks.GRAY_STAINED_GLASS));
            for (int b : new int[]{x0 + 2, x1 - 2}) {
                c.set(b, SF, 54, s(Blocks.BLACK_CONCRETE));
                c.set(b, SF, 57, s(Blocks.BLACK_CONCRETE));
            }
            if (car == 1) c.container(x1 - 1, SF + 1, 55, facing(Blocks.CHEST, Direction.WEST), loot("metro_supply"));
            if (car == 2) c.container(x0 + 1, SF + 1, 55, facing(Blocks.BARREL, Direction.UP), loot("metro_armory"));
            if (car == 3) c.set(x0 + 6, SF + 1, 55, s(Blocks.COBWEB));
        }
    }

    /** Pasarela peatonal sobre las vías con escaleras a ambos andenes. */
    private static void footbridge(Canvas c, Station st) {
        int xa = 140, xb = 143, deck = SF + 6;
        if (!c.touches(xa - 1, PA0, xb + 1, PB1)) return;
        for (int i = 0; i <= 5; i++) {
            int za = PA0 + 1 + i, zb = PB1 - 1 - i;
            c.fill(xa, SF + 1, za, xb, SF + i, za, st.walls);
            c.fill(xa, SF + 1 + i, za, xb, SF + 1 + i, za, stairs(st.stairs, Direction.NORTH));
            c.fill(xa, SF + 1, zb, xb, SF + i, zb, st.walls);
            c.fill(xa, SF + 1 + i, zb, xb, SF + 1 + i, zb, stairs(st.stairs, Direction.SOUTH));
            for (int x : new int[]{xa - 1, xb + 1}) {
                c.set(x, SF + 2 + i, za, s(Blocks.IRON_BARS));
                c.set(x, SF + 2 + i, zb, s(Blocks.IRON_BARS));
            }
        }
        c.fill(xa, deck, PA0 + 7, xb, deck, PB1 - 7, st.floor);
        for (int z = PA0 + 7; z <= PB1 - 7; z++) {
            c.set(xa - 1, deck + 1, z, s(Blocks.IRON_BARS));
            c.set(xb + 1, deck + 1, z, s(Blocks.IRON_BARS));
        }
    }

    // ================================================================== salas detrás de los andenes

    /** Salas del personal detrás del andén A: oficina del jefe de estación, seguridad, descanso y almacén. */
    private static void staffRooms(Canvas c, Station st) {
        int[][] rooms = {{76, 89}, {92, 105}, {150, 163}, {166, 179}};
        String[] kinds = {"office", "security", "lounge", "storage"};
        for (int i = 0; i < rooms.length; i++) {
            int x0 = rooms[i][0], x1 = rooms[i][1], z0 = 24, z1 = 38;
            if (!c.touches(x0 - 1, z0 - 1, x1 + 1, ZW0)) continue;
            room(c, x0, z0, x1, z1, SF, 6, st.walls, st.floor);
            int door = (x0 + x1) / 2;
            c.air(door, SF + 1, z1, door + 1, SF + 3, ZW0);
            furnish(c, kinds[i], x0 + 1, z0 + 1, x1 - 1, z1 - 1, SF + 1);
        }
    }

    /** Lado norte: tiendas (Prometeus) o salas (las demás) a ambos lados del vestíbulo. */
    private static void northRooms(Canvas c, Station st) {
        int[][] rooms = {{70, 86}, {89, 108}, {148, 166}, {169, 186}};
        String[] kinds = st == Station.PROMETEUS
                ? new String[]{"jewelry", "pharmacy", "electronics", "cafe"}
                : st == Station.HIGHFIRE ? new String[]{"barracks", "armory", "infirmary", "mess"}
                : new String[]{"armory", "infirmary", "generator", "barracks"};
        for (int i = 0; i < rooms.length; i++) {
            int x0 = rooms[i][0], x1 = rooms[i][1], z0 = ZW1 + 2, z1 = 95;
            if (!c.touches(x0 - 1, ZW1, x1 + 1, z1 + 1)) continue;
            room(c, x0, z0, x1, z1, SF, 6, st.walls, st.floor);
            int door = (x0 + x1) / 2;
            c.air(door - 1, SF + 1, ZW1, door + 1, SF + 3, z0);
            if (st == Station.PROMETEUS) {
                for (int x = x0 + 1; x < x1; x++) {
                    if (x < door - 1 || x > door + 1) c.fill(x, SF + 1, ZW1, x, SF + 3, ZW1, s(Blocks.GLASS));
                }
            }
            furnish(c, kinds[i], x0 + 1, z0 + 1, x1 - 1, z1 - 1, SF + 1);
        }
    }

    /** Caja con muros y suelo, hueca por dentro (y0 = cota del suelo, h = altura libre). */
    private static void room(Canvas c, int x0, int z0, int x1, int z1, int y0, int h, Palette walls, Palette floor) {
        c.fill(x0, y0 - 1, z0, x1, y0 + h + 1, z1, walls);
        c.fill(x0 + 1, y0, z0 + 1, x1 - 1, y0, z1 - 1, floor);
        c.air(x0 + 1, y0 + 1, z0 + 1, x1 - 1, y0 + h, z1 - 1);
    }

    /** Amueblado y botín de cada tipo de sala; (x0..x1, z0..z1) es el interior, y la cota de pisada. */
    private static void furnish(Canvas c, String kind, int x0, int z0, int x1, int z1, int y) {
        int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        switch (kind) {
            case "office" -> {
                c.fill(x0, y, z1, x0 + 3, y + 2, z1, s(Blocks.BOOKSHELF));
                c.fill(cx - 1, y, cz, cx + 1, y, cz, slab(Blocks.DARK_OAK_SLAB, true));
                c.set(cx, y, cz - 1, stairs(Blocks.DARK_OAK_STAIRS, Direction.NORTH));
                c.set(cx - 1, y + 1, cz, s(Blocks.LANTERN));
                c.container(x1, y, z1, facing(Blocks.CHEST, Direction.WEST), loot("metro_supply"));
                c.container(x1, y, z0, facing(Blocks.BARREL, Direction.UP), loot("metro_minerals"));
                c.itemFrame(cx, y + 2, z1, Direction.SOUTH, new ItemStack(Items.MAP));
            }
            case "security" -> {
                for (int z = z0 + 1; z < z1; z += 3) c.armorStand(x0, y, z, Direction.EAST, new ItemStack(Items.IRON_HELMET));
                c.container(x1, y, cz - 1, facing(Blocks.CHEST, Direction.WEST), loot("metro_armory"));
                c.container(x1, y, cz + 1, facing(Blocks.CHEST, Direction.WEST), loot("metro_supply"));
                c.crate(cx, y, z1, Direction.SOUTH, SupplyCrateBlock.Kind.ARMORY, false);
                c.fill(cx - 2, y, z0, cx + 2, y, z0, s(Blocks.POLISHED_BLACKSTONE));
                c.set(cx, y + 1, z0, Props.LEVER);
            }
            case "lounge" -> {
                c.bed(x0, y, z0 + 1, Blocks.GRAY_BED, Direction.EAST);
                c.bed(x0, y, z0 + 4, Blocks.GRAY_BED, Direction.EAST);
                c.container(x1, y, z0, facing(Blocks.BARREL, Direction.UP), loot("metro_rations"));
                c.container(x1, y, z1, facing(Blocks.CHEST, Direction.WEST), loot("metro_medical"));
                c.set(cx, y, cz, s(Blocks.CAULDRON));
                c.set(cx + 1, y, cz, facing(Blocks.SMOKER, Direction.SOUTH));
            }
            case "storage" -> {
                for (int x = x0; x <= x1; x++) {
                    boolean lootable = x % 3 == 0;
                    if (lootable) c.container(x, y, z1, facing(Blocks.BARREL, Direction.SOUTH), loot(x % 2 == 0 ? "metro_minerals" : "metro_supply"));
                    else c.set(x, y, z1, facing(Blocks.BARREL, Direction.SOUTH));
                    c.set(x, y + 1, z1, facing(Blocks.BARREL, Direction.SOUTH));
                }
                c.crate(x0, y, z0, Direction.NORTH, SupplyCrateBlock.Kind.MEDICAL, false);
                c.container(x1, y, z0, facing(Blocks.CHEST, Direction.WEST), loot("metro_rations"));
            }
            case "barracks" -> {
                for (int z = z0; z <= z1 - 1; z += 3) {
                    c.bed(x0, y, z, Blocks.GREEN_BED, Direction.EAST);
                    c.bed(x1 - 1, y, z, Blocks.GREEN_BED, Direction.EAST);
                }
                c.container(cx, y, z1, facing(Blocks.CHEST, Direction.SOUTH), loot("metro_military"));
                c.container(cx + 1, y, z1, facing(Blocks.BARREL, Direction.SOUTH), loot("metro_rations"));
            }
            case "armory" -> {
                for (int x = x0 + 1; x < x1; x += 3) {
                    c.armorStand(x, y, z1, Direction.SOUTH, new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE));
                }
                c.container(x0, y, cz, facing(Blocks.CHEST, Direction.EAST), loot("metro_armory"));
                c.container(x1, y, cz, facing(Blocks.CHEST, Direction.WEST), loot("metro_military"));
                c.crate(cx, y, z0, Direction.NORTH, SupplyCrateBlock.Kind.ARMORY, false);
                c.crate(cx + 1, y, z0, Direction.NORTH, SupplyCrateBlock.Kind.THROWABLES, false);
            }
            case "infirmary" -> {
                for (int z = z0; z <= z1 - 1; z += 3) c.bed(x0, y, z, Blocks.WHITE_BED, Direction.EAST);
                c.set(cx, y, z1, s(Blocks.BREWING_STAND));
                c.container(x1, y, z0, facing(Blocks.CHEST, Direction.WEST), loot("metro_medical"));
                c.container(x1, y, z1, facing(Blocks.CHEST, Direction.WEST), loot("metro_medical"));
                c.crate(cx + 2, y, z1, Direction.SOUTH, SupplyCrateBlock.Kind.MEDICAL, false);
            }
            case "mess" -> {
                c.fill(cx - 3, y, cz, cx + 3, y, cz, slab(Blocks.SPRUCE_SLAB, true));
                for (int x = cx - 3; x <= cx + 3; x += 2) {
                    c.set(x, y, cz - 1, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
                    c.set(x, y, cz + 1, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
                }
                c.set(x0, y, z1, facing(Blocks.SMOKER, Direction.SOUTH));
                c.set(x0 + 1, y, z1, s(Blocks.CAULDRON));
                c.container(x0 + 2, y, z1, facing(Blocks.BARREL, Direction.SOUTH), loot("metro_rations"));
                c.container(x1, y, z1, facing(Blocks.CHEST, Direction.WEST), loot("metro_rations"));
            }
            case "generator" -> {
                for (int x = x0 + 1; x <= x1 - 1; x += 3) {
                    c.set(x, y, z1, facing(Blocks.BLAST_FURNACE, Direction.SOUTH));
                    c.set(x + 1, y, z1, s(Blocks.POLISHED_ANDESITE));
                    c.set(x + 1, y + 1, z1, s(Blocks.LIGHTNING_ROD));
                }
                c.fill(x0, y + 3, cz, x1, y + 3, cz, s(Blocks.CHAIN).setValue(ChainBlock.AXIS, Direction.Axis.X));
                c.container(x0, y, z0, facing(Blocks.CHEST, Direction.EAST), loot("metro_minerals"));
                c.container(x1, y, z0, facing(Blocks.BARREL, Direction.UP), loot("metro_supply"));
            }
            case "jewelry" -> {
                for (int x = x0 + 1; x < x1; x += 3) {
                    c.set(x, y, z1, s(Blocks.SMOOTH_QUARTZ));
                    c.set(x, y + 1, z1, s(Blocks.GLASS));
                }
                c.container(cx, y, z0 + 2, facing(Blocks.CHEST, Direction.NORTH), loot("metro_luxury"));
                c.container(cx + 2, y, z0 + 2, facing(Blocks.CHEST, Direction.NORTH), loot("metro_luxury"));
                c.set(x0, y, z1, s(Blocks.GOLD_BLOCK));
            }
            case "pharmacy" -> {
                for (int x = x0; x <= x1; x += 2) c.set(x, y, z1, facing(Blocks.BARREL, Direction.SOUTH));
                c.container(cx, y, z1, facing(Blocks.BARREL, Direction.SOUTH), loot("metro_medical"));
                c.container(cx + 2, y, z1, facing(Blocks.BARREL, Direction.SOUTH), loot("metro_medical"));
                c.set(cx, y, z0 + 2, s(Blocks.BREWING_STAND));
                c.crate(x1, y, z0, Direction.WEST, SupplyCrateBlock.Kind.MEDICAL, false);
            }
            case "electronics" -> {
                for (int x = x0; x <= x1; x += 2) {
                    c.set(x, y, z1, s(Blocks.OBSERVER));
                    c.set(x, y + 1, z1, s(Blocks.REDSTONE_LAMP));
                }
                c.container(cx, y, z0 + 2, facing(Blocks.CHEST, Direction.NORTH), loot("metro_minerals"));
                c.container(x1, y, cz, facing(Blocks.CHEST, Direction.WEST), loot("metro_supply"));
            }
            case "cafe" -> {
                for (int x = x0 + 1; x < x1; x += 4) {
                    c.set(x, y, cz, slab(Blocks.SPRUCE_SLAB, true));
                    c.set(x - 1, y, cz, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
                    c.set(x + 1, y, cz, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
                }
                c.fill(x0, y, z1, x1, y, z1, slab(Blocks.SMOOTH_QUARTZ_SLAB, true));
                c.container(cx, y, z1, facing(Blocks.BARREL, Direction.SOUTH), loot("metro_rations"));
                c.container(x0, y, z0, facing(Blocks.CHEST, Direction.EAST), loot("metro_luxury"));
            }
            default -> {
            }
        }
        // Desgaste: telarañas, musgo y escombros.
        c.columns(x0, z0, x1, z1, (x, z) -> {
            if (!c.get(x, y, z).isAir()) return;
            float r = c.noise(x, y + 40, z);
            if (r < 0.05f) c.set(x, y, z, s(Blocks.MOSS_CARPET));
            else if (r < 0.08f) c.set(x, y, z, RUBBLE.pick(c.noise(z, x, y)));
            else if (r > 0.93f) c.set(x, y + 3, z, s(Blocks.COBWEB));
        });
    }

    // ================================================================== túneles

    private static int tunnelCeiling(int z) {
        double dz = (z - 59.5) / 7.0;
        return SF + 6 + (int) Math.round(3 * Math.sqrt(Math.max(0, 1 - dz * dz)));
    }

    /** Túnel de doble vía entre xa y xb con salas de servicio cada 34 bloques, alternando lados. */
    private static void tunnel(Canvas c, int xa, int xb, int variant, int tier) {
        if (xa > xb || !c.touches(xa, 40, xb, 80)) return;
        c.fill(xa, SF - 3, TR0 - 3, xb, SF + 11, TR1 + 3, SHELL);
        c.columns(xa, TR0, xb, TR1, (x, z) -> {
            c.fill(x, SF + 1, z, x, tunnelCeiling(z) - 1, z, AIR);
            trackColumn(c, x, z);
            // Tuberías y canaletas de cable en las paredes.
            if (z == TR0 || z == TR1) c.set(x, SF + 5, z, log(Blocks.POLISHED_BASALT, Direction.Axis.X));
            if ((z == TR0 || z == TR1) && x % 7 == 0) c.set(x, SF + 4, z, Canvas.trapdoor(Blocks.DARK_OAK_TRAPDOOR,
                    z == TR0 ? Direction.NORTH : Direction.SOUTH, true, true));
            // Luces de emergencia, casi todas fundidas.
            if (z == 59 && x % 24 == 0) {
                int top = tunnelCeiling(z);
                c.set(x, top - 1, z, s(Blocks.CHAIN));
                c.set(x, top - 2, z, c.chance(x, top, z, 0.4f) ? hangingLantern(Blocks.SOUL_LANTERN) : s(Blocks.CHAIN));
            }
        });
        int i = 0;
        for (int x = xa + 10; x <= xb - 10; x += 34, i++) {
            alcove(c, x, (variant + i) % 2 == 0, (variant + i) % 4, tier);
        }
        decay(c, xa, TR0, xb, TR1, TR0, TR1);
    }

    /** Sala de servicio junto al túnel (mantenimiento, cuadro eléctrico, refugio improvisado o alijo). */
    private static void alcove(Canvas c, int x, boolean north, int kind, int tier) {
        int z0 = north ? TR1 + 4 : TR0 - 12, z1 = north ? TR1 + 12 : TR0 - 4;
        if (!c.touches(x - 1, z0 - 1, x + 9, z1 + 1)) return;
        room(c, x, z0, x + 8, z1, SF, 4, SHELL, SERVICE_FLOOR);
        int doorZa = north ? TR1 + 1 : z1, doorZb = north ? z0 : TR0 - 1;
        c.air(x + 3, SF + 1, Math.min(doorZa, doorZb), x + 4, SF + 2, Math.max(doorZa, doorZb));
        int ix0 = x + 1, ix1 = x + 7, iz0 = z0 + 1, iz1 = z1 - 1;
        int back = north ? iz1 : iz0;
        Direction face = north ? Direction.SOUTH : Direction.NORTH;
        switch (kind) {
            case 0 -> { // mantenimiento
                c.set(ix0, SF + 1, back, s(Blocks.SMITHING_TABLE));
                c.set(ix0 + 1, SF + 1, back, s(Blocks.ANVIL));
                c.container(ix1, SF + 1, back, facing(Blocks.BARREL, Direction.UP), loot("metro_supply"));
                c.container(ix1 - 1, SF + 1, back, facing(Blocks.CHEST, face), loot("metro_minerals"));
            }
            case 1 -> { // cuadro eléctrico
                for (int xx = ix0; xx <= ix1; xx += 2) {
                    c.set(xx, SF + 1, back, s(Blocks.POLISHED_ANDESITE));
                    c.set(xx, SF + 2, back, s(Blocks.REDSTONE_LAMP));
                }
                c.container(ix0 + 1, SF + 1, back, facing(Blocks.CHEST, face), loot("metro_minerals"));
            }
            case 2 -> { // refugio improvisado
                c.bed(ix0, SF + 1, back, Blocks.BROWN_BED, Direction.EAST);
                c.set(ix1, SF + 1, back, Canvas.unlitCampfire());
                c.container(ix1 - 2, SF + 1, back, facing(Blocks.CHEST, face), loot("metro_rations"));
                c.container(ix0 + 3, SF + 1, back, facing(Blocks.BARREL, Direction.UP), loot("metro_medical"));
            }
            default -> { // alijo de armas
                c.container(ix0, SF + 1, back, facing(Blocks.CHEST, face), loot("metro_armory"));
                c.crate(ix0 + 2, SF + 1, back, face, SupplyCrateBlock.Kind.ARMORY, false);
                c.crate(ix0 + 3, SF + 1, back, face, SupplyCrateBlock.Kind.THROWABLES, false);
            }
        }
        c.set(x + 4, SF + 4, (iz0 + iz1) / 2, c.chance(x, SF, z0, 0.5f) ? hangingLantern(Blocks.LANTERN) : s(Blocks.COBWEB));
        c.infected(x + 4, SF + 1, (iz0 + iz1) / 2, tier);
        c.infected(x + 4, SF, north ? TR1 - 2 : TR0 + 2, tier);
    }

    /** Final de línea: derrumbe que cierra el túnel y un tope de vía delante. */
    private static void deadEnd(Canvas c, int x, boolean west) {
        if (!c.touches(x - 10, TR0 - 3, x + 10, TR1 + 3)) return;
        int dir = west ? 1 : -1;
        c.columns(Math.min(x, x + 8 * dir), TR0, Math.max(x, x + 8 * dir), TR1, (xx, z) -> {
            int depth = Math.abs(xx - x);
            int h = tunnelCeiling(z) - 1 - Math.max(0, depth - 3);
            c.fill(xx, SF, z, xx, Math.max(SF, h), z, RUBBLE);
        });
        int stop = x + 10 * dir;
        for (int z : new int[]{55, 56, 63, 64}) {
            c.set(stop, SF + 1, z, s(Blocks.POLISHED_BLACKSTONE));
            c.set(stop, SF + 2, z, s(Blocks.RED_CONCRETE));
        }
        c.set(stop, SF + 3, 59, s(Blocks.REDSTONE_LAMP));
    }

    // ================================================================== acceso a la superficie

    /** Vestíbulo con tornos, taquilla y mapa, entre el andén B y el pozo de escaleras. */
    private static void ticketHall(Canvas c, Station st) {
        int x0 = 112, x1 = 143, z0 = ZW1 + 2, z1 = 97;
        if (!c.touches(x0 - 1, ZW1, x1 + 1, z1 + 2)) return;
        room(c, x0, z0, x1, z1, SF, 6, st.walls, st.floor);
        c.air(124, SF + 1, ZW1, 131, SF + 4, z0);
        // Línea de tornos: postes, barras y pasos libres.
        for (int x = x0 + 2; x <= x1 - 2; x++) {
            int m = x % 3;
            c.set(x, SF + 1, 89, m == 0 ? s(Blocks.ANDESITE_WALL) : m == 1 ? AIR : s(Blocks.IRON_BARS));
        }
        // Taquilla acristalada con su caja.
        c.fill(x0 + 1, SF + 1, z0 + 1, x0 + 5, SF + 3, z0 + 5, s(Blocks.GLASS));
        c.air(x0 + 2, SF + 1, z0 + 2, x0 + 4, SF + 2, z0 + 4);
        c.fill(x0 + 1, SF + 4, z0 + 1, x0 + 5, SF + 4, z0 + 5, st.walls);
        c.set(x0 + 5, SF + 1, z0 + 3, AIR);
        c.set(x0 + 5, SF + 2, z0 + 3, AIR);
        c.container(x0 + 2, SF + 1, z0 + 2, facing(Blocks.CHEST, Direction.EAST), loot(st == Station.PROMETEUS ? "metro_luxury" : "metro_supply"));
        c.sign(127, SF + 5, z1 - 1, Direction.SOUTH, DyeColor.YELLOW, "", st.name, "SALIDA", "^ ^ ^");
        c.itemFrame(x1 - 1, SF + 3, z0 + 4, Direction.WEST, new ItemStack(Items.MAP));
        for (int x = x1 - 6; x <= x1 - 2; x++) c.set(x, SF + 1, z1 - 1, stairs(st.stairs, Direction.NORTH));
        c.set(128, SF + 6, 90, hangingLantern(Blocks.SOUL_LANTERN));
        decay(c, x0 + 1, z0 + 1, x1 - 1, z1 - 1, -1, -1);
    }

    /**
     * Pozo de escaleras en zigzag desde el vestíbulo hasta la superficie: tramos de 16 escalones que
     * alternan carril, rellanos a cada extremo con salas de servicio, y arriba el pasillo hasta el portal.
     */
    private static void shaft(Canvas c, Station st, int surfaceLocal) {
        int top = top(surfaceLocal), n = (top - SF) / FLIGHT;
        boolean exit = surfaceLocal >= 0, westTop = n % 2 == 0;
        if (!c.touches(88, 90, 168, 150)) return;
        if (exit) mound(c, top, surfaceLocal);
        c.fill(SH_X0, SF - 1, LANE_A0 - 2, SH_X1, top + 6, LANE_B1 + 2, SHELL);
        // Rellanos (j = 0 abajo, al oeste; impares al este).
        for (int j = 0; j <= n; j++) {
            int y = SF + j * FLIGHT;
            boolean west = j % 2 == 0;
            int la = west ? LW0 : LE0, lb = west ? LW1 : LE1;
            c.fill(la, y, LANE_A0, lb, y, LANE_B1, SERVICE_FLOOR);
            c.air(la, y + 1, LANE_A0, lb, y + 5, LANE_B1);
            if (j > 0 && j < n && (!exit || y + 7 < surfaceLocal)) serviceRoom(c, west, y, j, st.ordinal());
            if (c.chance(la, y, j, 0.6f)) c.set((la + lb) / 2, y + 5, (LANE_A0 + LANE_B1) / 2, hangingLantern(Blocks.LANTERN));
        }
        // Tramos: el j sube del rellano j al j+1 por el carril A (pares, hacia el este) o B (impares, al oeste).
        for (int j = 0; j < n; j++) {
            boolean east = j % 2 == 0;
            int za = east ? LANE_A0 : LANE_B0, zb = za + 2;
            for (int i = 0; i < FLIGHT; i++) {
                int x = east ? FL0 + i : FL1 - i;
                int y = SF + j * FLIGHT + 1 + i;
                c.fill(x, y, za, x, y, zb, stairs(st.stairs, east ? Direction.EAST : Direction.WEST));
                c.air(x, y + 1, za, x, y + 4, zb);
                if (i % 5 == 2 && c.chance(x, y, j, 0.6f)) c.set(x, y + 1, east ? za : zb, s(Blocks.COBWEB));
            }
        }
        // Paso del vestíbulo al primer rellano: se abre DESPUÉS del muro del pozo, que si no lo taparía.
        c.air(LW0, SF + 1, 97, LW1, SF + 4, LANE_A0 - 1);
        c.fill(LW0, SF, 97, LW1, SF, LANE_A0 - 1, SERVICE_FLOOR);
        c.sign(LW0 + 2, SF + 5, 96, Direction.SOUTH, DyeColor.YELLOW, "", "SALIDA", "^ ^ ^", "");
        if (!exit) {
            // Sin salida (arriba hay agua): la boca está derrumbada.
            int la = westTop ? LW0 : LE0, lb = westTop ? LW1 : LE1;
            c.fill(la, top + 1, LANE_A0, lb, top + 5, LANE_B1, RUBBLE);
            c.air(la, top + 1, LANE_A0, lb, top + 2, LANE_A0 + 1);
            c.container(la, top + 1, LANE_A0, facing(Blocks.CHEST, Direction.EAST), loot("metro_supply"));
            return;
        }
        entrance(c, st, westTop, top, surfaceLocal);
    }

    /** Sala de servicio en un rellano (los "recovecos" del camino de bajada). */
    private static void serviceRoom(Canvas c, boolean west, int y, int j, int tier) {
        int x0 = west ? SH_X0 - 12 : SH_X1 + 1, x1 = west ? SH_X0 - 1 : SH_X1 + 12;
        int z0 = LANE_A0 - 3, z1 = LANE_B1 + 3;
        room(c, x0, z0, x1, z1, y, 4, SHELL, SERVICE_FLOOR);
        if (west) c.air(SH_X0 - 1, y + 1, 103, LW0 - 1, y + 2, 104);
        else c.air(LE1 + 1, y + 1, 103, SH_X1 + 1, y + 2, 104);
        String[] kinds = {"storage", "security", "lounge", "generator", "infirmary", "mess"};
        furnish(c, kinds[j % kinds.length], x0 + 1, z0 + 1, x1 - 1, z1 - 1, y + 1);
        c.infected((x0 + x1) / 2, y + 1, (z0 + z1) / 2, tier);
        if (c.chance(x0, y, j, 0.5f)) c.set((x0 + x1) / 2, y + 4, (z0 + z1) / 2, hangingLantern(Blocks.LANTERN));
    }

    /** Fila del pasillo de entrada donde empiezan los escalones y fila del portal. */
    private static int stairStart() {
        return LANE_B1 + 5;
    }

    private static int portalZ(int top, int surface) {
        return stairStart() + (surface - top) + 4;
    }

    /** Loma de tierra y roca sobre la boca del pozo: tapa lo que asome y da cara al portal. */
    private static void mound(Canvas c, int top, int surface) {
        int zPortal = portalZ(top, surface);
        double rx = 36, rz = 22, zc = zPortal - 14;
        c.columns(128 - 36, (int) (zc - rz), 128 + 36, (int) (zc + rz), (x, z) -> {
            double dx = (x - 128) / rx, dz = (z - zc) / rz, d = dx * dx + dz * dz;
            if (d >= 1) return;
            int h = (int) Math.round(10 * Math.sqrt(1 - d) + 3 * (smooth(c, x, z, 6, 5) - 0.5));
            if (h <= 0) return;
            boolean sandy = c.get(x, surface, z).is(BlockTags.SAND);
            c.fill(x, surface - 2, z, x, surface + h - 1, z, sandy ? SAND_MOUND : MOUND);
            BlockState cap;
            if (c.noise(x, 6, z) > 0.965f) cap = c.chance(x, 7, z, 0.5f) ? s(Blocks.MOSSY_COBBLESTONE) : s(Blocks.STONE);
            else if (sandy) cap = s(Blocks.SAND);
            else cap = smooth(c, x, z, 3, 8) > 0.72f ? s(Blocks.COARSE_DIRT) : s(Blocks.GRASS_BLOCK);
            c.set(x, surface + h, z, cap);
            c.foundation(x, surface - 3, z, s(Blocks.DIRT));
        });
    }

    /** Ruido suave (interpolado entre los nudos de una rejilla de {@code cell} bloques), en [0, 1). */
    private static float smooth(Canvas c, int x, int z, int cell, int salt) {
        int gx = Math.floorDiv(x, cell), gz = Math.floorDiv(z, cell);
        float fx = (x - gx * cell) / (float) cell, fz = (z - gz * cell) / (float) cell;
        float a = c.noise(gx, salt, gz), b = c.noise(gx + 1, salt, gz);
        float d = c.noise(gx, salt, gz + 1), e = c.noise(gx + 1, salt, gz + 1);
        float near = a + (b - a) * fx, far = d + (e - d) * fx;
        return near + (far - near) * fz;
    }

    /** Pasillo de subida desde el último rellano, portal de hormigón desgastado y la trinchera de salida. */
    private static void entrance(Canvas c, Station st, boolean west, int top, int surface) {
        int la = west ? LW0 : LE0, lb = west ? LW1 : LE1, cx = (la + lb) / 2;
        int r = surface - top, zStair = stairStart(), zPortal = portalZ(top, surface);
        if (!c.touches(la - 6, LANE_B1, lb + 6, zPortal + 10)) return;
        // Pasillo: tramo llano, escalones hasta la cota del suelo y otro tramo llano.
        for (int z = LANE_B1 + 1; z < zPortal; z++) {
            int i = z - zStair;
            boolean step = i >= 0 && i < r;
            int y = i < 0 ? top : step ? top + 1 + i : surface;
            c.fill(la - 1, top - 1, z, lb + 1, y + 6, z, PORTAL);
            c.air(la, y + 1, z, lb, y + 5, z);
            if (step) c.fill(la, y, z, lb, y, z, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
            else c.fill(la, y, z, lb, y, z, SERVICE_FLOOR);
            if ((z - LANE_B1) % 6 == 0) {
                c.fill(la - 1, y + 1, z, la - 1, y + 5, z, s(Blocks.STONE_BRICK_WALL));
                c.fill(lb + 1, y + 1, z, lb + 1, y + 5, z, s(Blocks.STONE_BRICK_WALL));
                if (c.chance(la, y, z, 0.35f)) c.set(cx, y + 5, z, hangingLantern(Blocks.LANTERN));
            }
        }
        c.container(la, surface + 1, zPortal - 2, facing(Blocks.CHEST, Direction.EAST), loot("metro_supply"));
        c.set(lb, surface + 1, zPortal - 2, s(Blocks.COBWEB));
        // Portal: frente grueso de hormigón agrietado, con alas que sujetan la tierra de la loma.
        c.fill(la - 5, surface - 1, zPortal, lb + 5, surface + 8, zPortal + 1, PORTAL);
        c.air(la, surface + 1, zPortal, lb, surface + 5, zPortal + 1);
        c.fill(la, surface, zPortal, lb, surface, zPortal + 1, SERVICE_FLOOR);
        for (int x = la - 5; x <= lb + 5; x++) {
            boolean side = x < la - 1 || x > lb + 1;
            for (int y = surface + 1; y <= surface + 8; y++) {
                if ((side || y == surface + 8) && c.chance(x, y, zPortal, 0.12f)) c.set(x, y, zPortal + 1, AIR);
            }
        }
        // Trinchera de salida a través de la loma: muros de contención que bajan hacia fuera y suelo de grava.
        for (int z = zPortal + 2; z <= zPortal + 9; z++) {
            int wall = Math.max(1, 8 - (z - zPortal - 2));
            c.air(la - 4, surface + 1, z, lb + 4, surface + 14, z);
            c.fill(la - 4, surface, z, lb + 4, surface, z, APRON);
            c.fill(la - 5, surface - 1, z, la - 5, surface + wall, z, PORTAL);
            c.fill(lb + 5, surface - 1, z, lb + 5, surface + wall, z, PORTAL);
        }
        c.columns(la - 5, zPortal + 2, lb + 5, zPortal + 9, (x, z) -> c.foundation(x, surface - 1, z, s(Blocks.COBBLESTONE)));
        // Franja de color, cartel con el nombre, rejas forzadas, musgo y enredaderas.
        c.fill(la - 5, surface + 7, zPortal + 1, lb + 5, surface + 7, zPortal + 1, st.accent);
        c.set(cx, surface + 6, zPortal + 1, st.walls.pick(0.1f));
        c.sign(cx, surface + 6, zPortal + 2, Direction.NORTH, DyeColor.WHITE, "METRO", st.name, st.index, "");
        c.set(la, surface + 5, zPortal + 1, s(Blocks.IRON_BARS));
        c.set(lb, surface + 4, zPortal + 1, s(Blocks.IRON_BARS));
        c.set(lb, surface + 5, zPortal + 1, s(Blocks.IRON_BARS));
        c.set(lb - 1, surface + 1, zPortal + 3, s(Blocks.IRON_BARS));
        for (int x = la - 5; x <= lb + 5; x++) {
            if (c.chance(x, surface + 8, zPortal, 0.45f) && c.get(x, surface + 9, zPortal + 1).isAir() && !c.get(x, surface + 8, zPortal + 1).isAir()) {
                c.set(x, surface + 9, zPortal + 1, s(Blocks.MOSS_CARPET));
            }
            boolean frame = x < la || x > lb;
            if (frame && c.chance(x, surface + 3, zPortal, 0.35f) && c.get(x, surface + 4, zPortal + 1).isSolid()) {
                int len = 1 + (int) (c.noise(x, 9, zPortal) * 4);
                for (int y = surface + 4; y > surface + 4 - len; y--) c.set(x, y, zPortal + 2, vine(Direction.SOUTH));
            }
        }
    }

    private static BlockState vine(Direction wallSide) {
        BooleanProperty p = switch (wallSide) {
            case NORTH -> BlockStateProperties.NORTH;
            case SOUTH -> BlockStateProperties.SOUTH;
            case EAST -> BlockStateProperties.EAST;
            default -> BlockStateProperties.WEST;
        };
        return s(Blocks.VINE).setValue(p, true);
    }

    /** Desgaste del suelo y las paredes: musgo, enredaderas, telarañas y escombros. */
    private static void decay(Canvas c, int x0, int z0, int x1, int z1, int wallSouth, int wallNorth) {
        c.columns(x0, z0, x1, z1, (x, z) -> {
            // En las vías el suelo es el balasto (SF − 1); en andenes y salas, el pavimento (SF).
            int y = c.get(x, SF, z).isAir() ? SF : SF + 1;
            if (c.get(x, y, z).isAir() && c.get(x, y - 1, z).isCollisionShapeFullBlock(c.level(), c.world(x, y - 1, z))) {
                float r = c.noise(x, 77, z);
                if (r < 0.04f) c.set(x, y, z, s(Blocks.MOSS_CARPET));
                else if (r < 0.06f) c.set(x, y, z, RUBBLE.pick(c.noise(z, 3, x)));
                else if (r < 0.065f) c.set(x, y, z, s(Blocks.COBWEB));
            }
            if (z == wallSouth && c.chance(x, 79, z, 0.12f)) hangVines(c, x, z, Direction.SOUTH);
            if (z == wallNorth && c.chance(x, 81, z, 0.12f)) hangVines(c, x, z, Direction.NORTH);
        });
    }

    /** Enredaderas colgando de la pared que queda hacia {@code wallSide}, solo en huecos de aire. */
    private static void hangVines(Canvas c, int x, int z, Direction wallSide) {
        int len = 2 + (int) (c.noise(x, 80, z) * 4);
        for (int y = SF + 7; y > SF + 7 - len; y--) {
            if (c.get(x, y, z).isAir()) c.set(x, y, z, vine(wallSide));
        }
    }

    // ================================================================== temática

    /** Highfire: el campamento que dejó un equipo de combate en el andén B, con sus reservas. */
    private static void soldierCamp(Canvas c) {
        if (!c.touches(88, PB0, 124, PB1)) return;
        // Barricada de sacos terreros y barreras.
        for (int z = PB0 + 1; z <= PB1 - 1; z++) {
            c.set(88, SF + 1, z, s(Blocks.SMOOTH_SANDSTONE));
            if (z % 2 == 0) c.set(88, SF + 2, z, slab(Blocks.SMOOTH_SANDSTONE_SLAB, false));
        }
        Props.jersey(c, 150, SF + 1, PB0 + 1, false, 6);
        // Tiendas verdes de campaña con catres.
        for (int x : new int[]{92, 100}) {
            for (int dz = 0; dz < 5; dz++) {
                int z = PB0 + 4 + dz;
                c.set(x, SF + 1, z, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
                c.set(x + 1, SF + 2, z, s(Blocks.GREEN_WOOL));
                c.set(x + 2, SF + 3, z, s(Blocks.GREEN_WOOL));
                c.set(x + 3, SF + 2, z, s(Blocks.GREEN_WOOL));
                c.set(x + 4, SF + 1, z, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
            }
            c.bed(x + 1, SF + 1, PB0 + 6, Blocks.GREEN_BED, Direction.EAST);
            c.container(x + 2, SF + 1, PB0 + 8, facing(Blocks.CHEST, Direction.SOUTH), loot("metro_military"));
        }
        // Reservas: pilas de cajas de munición y armamento, un armero y la radio.
        for (int i = 0; i < 4; i++) {
            c.crate(108 + i, SF + 1, PB1 - 1, Direction.SOUTH, i % 2 == 0 ? SupplyCrateBlock.Kind.ARMORY : SupplyCrateBlock.Kind.THROWABLES, false);
            c.set(108 + i, SF + 2, PB1 - 1, s(Blocks.GREEN_CONCRETE));
        }
        c.container(113, SF + 1, PB1 - 1, facing(Blocks.CHEST, Direction.SOUTH), loot("metro_military"));
        c.container(114, SF + 1, PB1 - 1, facing(Blocks.CHEST, Direction.SOUTH), loot("metro_armory"));
        c.container(115, SF + 1, PB1 - 1, facing(Blocks.BARREL, Direction.SOUTH), loot("metro_military"));
        c.armorStand(118, SF + 1, PB1 - 2, Direction.SOUTH, new ItemStack(Items.NETHERITE_HELMET),
                new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_BOOTS));
        c.armorStand(120, SF + 1, PB1 - 2, Direction.SOUTH, new ItemStack(Items.IRON_HELMET), new ItemStack(Items.NETHERITE_CHESTPLATE));
        c.set(110, SF + 1, PB0 + 5, s(Blocks.JUKEBOX));
        c.set(110, SF + 2, PB0 + 5, s(Blocks.LIGHTNING_ROD));
        c.set(112, SF + 1, PB0 + 5, Canvas.unlitCampfire());
        c.fill(116, SF + 1, PB0 + 4, 118, SF + 1, PB0 + 5, slab(Blocks.SPRUCE_SLAB, true));
        c.itemFrame(117, SF + 2, PB0 + 4, Direction.UP, new ItemStack(Items.MAP));
        c.set(104, SF + 6, PB0 + 6, hangingLantern(Blocks.LANTERN));
    }

    /** Prometeus: lámparas de araña, medallones en el suelo y una fuente en el vestíbulo. */
    private static void luxury(Canvas c, Station st) {
        if (c.touches(SX0, ZW0, SX1, ZW1)) {
            for (int x = SX0 + 12; x <= SX1 - 12; x += 24) {
                for (int z : new int[]{49, 70}) {
                    int top = ceiling(z);
                    c.fill(x, top - 4, z, x, top - 1, z, s(Blocks.CHAIN));
                    c.set(x, top - 5, z, s(Blocks.GLOWSTONE));
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        int lx = x + d.getStepX(), lz = z + d.getStepZ();
                        c.set(lx, top - 5, lz, slab(Blocks.SMOOTH_QUARTZ_SLAB, true));
                        c.set(lx, top - 6, lz, hangingLantern(Blocks.LANTERN));
                    }
                    c.set(x, top - 6, z, s(Blocks.CHAIN));
                    c.set(x, top - 7, z, hangingLantern(Blocks.LANTERN));
                }
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (Math.abs(dx) + Math.abs(dz) > 3) continue;
                        c.set(x + dx, SF, 46 + dz, s(Blocks.YELLOW_GLAZED_TERRACOTTA));
                        c.set(x + dx, SF, 73 + dz, s(Blocks.YELLOW_GLAZED_TERRACOTTA));
                    }
                }
            }
        }
        if (c.touches(114, 82, 141, 96)) {
            c.fill(125, SF + 1, 91, 130, SF + 1, 95, s(Blocks.QUARTZ_BRICKS));
            c.fill(126, SF + 1, 92, 129, SF + 1, 94, s(Blocks.WATER));
            c.fill(127, SF + 1, 93, 128, SF + 3, 93, s(Blocks.QUARTZ_PILLAR));
            c.fill(127, SF + 4, 93, 128, SF + 4, 93, s(Blocks.GOLD_BLOCK));
            for (int x : new int[]{120, 139}) c.set(x, SF + 1, 84, s(Blocks.POTTED_FERN));
        }
    }

    /** Techo blanco de la cámara (sin diorita ni calcita, que el sculk de las profundidades se come). */
    private static final Palette VAULT_ROOF = Palette.weighted(Blocks.SMOOTH_QUARTZ, 3, Blocks.POLISHED_DIORITE, 2, Blocks.QUARTZ_BRICKS, 1);
    /** Centro de la alarma de la última resistencia y radio del círculo donde debe reunirse el equipo. */
    static final int VAULT_ALARM_X = 127, VAULT_ALARM_Z = 25;

    /**
     * Olympia: la cámara blindada del final de la línea y escenario de la "última resistencia". Todo es
     * simétrico respecto al pasillo de la puerta: el círculo de peligro con la alarma en el centro, la línea
     * de defensa pintada en el suelo, coberturas bajas, las dos cajas de armamento pesado (minigun) al fondo,
     * cuatro cajas selladas en los laterales y las taquillas con botín contra los muros. Los materiales del
     * suelo y del techo no los puede cubrir el sculk de las profundidades, y la sala está bien iluminada para
     * que la cinemática se vea.
     */
    private static void vault(Canvas c) {
        int x0 = 108, x1 = 147, z0 = 12, z1 = 38, y = SF + 1;
        if (!c.touches(x0 - 1, z0 - 1, x1 + 1, ZW0)) return;
        room(c, x0, z0, x1, z1, SF, 7, Palette.single(s(Blocks.POLISHED_BLACKSTONE_BRICKS)), Palette.single(s(Blocks.GRAY_CONCRETE)));
        c.fill(x0 + 1, SF + 7, z0 + 1, x1 - 1, SF + 7, z1 - 1, VAULT_ROOF);
        // Baldosas grandes: juntas de blackstone pulido cada 4 bloques.
        for (int x = x0 + 1; x < x1; x++) {
            for (int z = z0 + 1; z < z1; z++) {
                if ((x - x0) % 4 == 0 || (z - z0) % 4 == 0) c.set(x, SF, z, s(Blocks.POLISHED_BLACKSTONE));
            }
        }
        // Pilastras de basalto con un foco empotrado; luces en el techo en cuadrícula.
        for (int z = z0 + 5; z < z1 - 1; z += 4) {
            pilaster(c, x0 + 1, z);
            pilaster(c, x1 - 1, z);
        }
        for (int x = x0 + 3; x < x1 - 1; x += 5) {
            pilaster(c, x, z0 + 1);
            if (x < 124 || x > 131) pilaster(c, x, z1 - 1);
        }
        for (int x = x0 + 4; x < x1; x += 6) {
            for (int z = z0 + 4; z < z1; z += 6) c.set(x, SF + 7, z, s(Blocks.SEA_LANTERN));
        }

        // Puerta blindada desde el andén A y pasillo de entrada marcado.
        c.air(126, SF + 1, z1, 129, SF + 4, ZW0);
        c.fill(125, SF + 1, z1, 125, SF + 5, z1, s(Blocks.POLISHED_DIORITE));
        c.fill(130, SF + 1, z1, 130, SF + 5, z1, s(Blocks.POLISHED_DIORITE));
        c.fill(126, SF + 5, z1, 129, SF + 5, z1, s(Blocks.GILDED_BLACKSTONE));
        c.fill(125, SF, 33, 125, SF, z1 - 1, s(Blocks.YELLOW_CONCRETE));
        c.fill(130, SF, 33, 130, SF, z1 - 1, s(Blocks.YELLOW_CONCRETE));
        // Línea de defensa: aquí se planta el equipo; por delante, coberturas bajas a los lados del pasillo.
        for (int x = 116; x <= 139; x++) c.set(x, SF, 32, s((x & 1) == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE));
        for (int x : new int[]{117, 118, 119, 120, 121, 134, 135, 136, 137, 138}) c.set(x, y, 34, s(Blocks.POLISHED_BLACKSTONE_BRICK_WALL));
        c.set(122, y, 34, s(Blocks.POLISHED_BLACKSTONE_BRICKS));
        c.set(133, y, 34, s(Blocks.POLISHED_BLACKSTONE_BRICKS));

        // Círculo de la última resistencia: disco oscuro (radio 2,5) y anillo de peligro amarillo y negro.
        int ax = VAULT_ALARM_X, az = VAULT_ALARM_Z;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d <= 2.5) {
                    c.set(ax + dx, SF, az + dz, s(Blocks.POLISHED_BLACKSTONE));
                } else if (d <= 3.6) {
                    int sector = (int) Math.floor((Math.atan2(dz, dx) + Math.PI) / (Math.PI / 6));
                    c.set(ax + dx, SF, az + dz, s(sector % 2 == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE));
                }
            }
        }
        for (int[] o : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) c.set(ax + o[0], SF, az + o[1], s(Blocks.SEA_LANTERN));
        c.set(ax, SF, az, s(Blocks.GILDED_BLACKSTONE));
        for (int[] o : new int[][]{{-2, 0}, {2, 0}, {0, -2}, {0, 2}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            c.set(ax + o[0], SF + 7, az + o[1], s(Blocks.SEA_LANTERN));
        }
        c.set(ax, SF + 7, az, s(Blocks.OCHRE_FROGLIGHT));
        c.lastStandAlarm(ax, y, az, Direction.NORTH, 127, y, z1);

        // Fondo: armaduras de netherite en vitrinas y, en el centro, las dos cajas de armamento pesado.
        for (int i = 0; i < 4; i++) {
            int x = x0 + 6 + i * 9;
            c.armorStand(x, y, z0 + 2, Direction.NORTH, new ItemStack(Items.NETHERITE_HELMET), new ItemStack(Items.NETHERITE_CHESTPLATE),
                    new ItemStack(Items.NETHERITE_LEGGINGS), new ItemStack(Items.NETHERITE_BOOTS));
            c.set(x, SF, z0 + 2, s(Blocks.GILDED_BLACKSTONE));
            c.fill(x - 1, y, z0 + 1, x - 1, y + 2, z0 + 3, s(Blocks.GLASS));
            c.fill(x + 1, y, z0 + 1, x + 1, y + 2, z0 + 3, s(Blocks.GLASS));
            c.set(x, SF + 7, z0 + 2, s(Blocks.OCHRE_FROGLIGHT));
        }
        for (int x : new int[]{126, 129}) {
            c.set(x, SF, 16, s(Blocks.GILDED_BLACKSTONE));
            c.heavyCrate(x, y, 16, Direction.NORTH);
            c.set(x, SF + 7, 16, s(Blocks.OCHRE_FROGLIGHT));
        }
        c.fill(125, SF, 15, 130, SF, 15, s(Blocks.RED_CONCRETE));
        c.fill(125, SF, 17, 130, SF, 17, s(Blocks.RED_CONCRETE));

        // Laterales: cuatro cajas selladas sobre tarimas, que se abren al superar la última resistencia.
        c.fill(113, SF, 19, 115, SF, 27, s(Blocks.POLISHED_BLACKSTONE_BRICKS));
        c.fill(140, SF, 19, 142, SF, 27, s(Blocks.POLISHED_BLACKSTONE_BRICKS));
        c.crate(114, y, 20, Direction.EAST, SupplyCrateBlock.Kind.ARMORY, true);
        c.crate(114, y, 26, Direction.EAST, SupplyCrateBlock.Kind.MEDICAL, true);
        c.crate(141, y, 20, Direction.WEST, SupplyCrateBlock.Kind.ARMORY, true);
        c.crate(141, y, 26, Direction.WEST, SupplyCrateBlock.Kind.THROWABLES, true);

        // Taquillas con botín contra los muros, entre las pilastras.
        for (int i = 0; i < 5; i++) {
            int z = z0 + 3 + i * 4;
            c.container(x1 - 1, y, z, facing(Blocks.CHEST, Direction.WEST), loot("metro_vault"));
            c.container(x0 + 1, y, z, facing(Blocks.CHEST, Direction.EAST), loot(i % 2 == 0 ? "metro_vault" : "metro_military"));
        }
        // Despeja el andén delante de la puerta y anuncia la cámara.
        c.air(126, SF + 1, PA0, 129, SF + 3, PA0);
        c.sign(127, SF + 5, PA0, Direction.NORTH, DyeColor.RED, "", "OLYMPIA", "CAMARA", "SELLADA");
    }

    /** Pilastra de basalto pulido del suelo al techo con un foco a media altura. */
    private static void pilaster(Canvas c, int x, int z) {
        c.fill(x, SF + 1, z, x, SF + 6, z, s(Blocks.POLISHED_BASALT));
        c.set(x, SF + 4, z, s(Blocks.SEA_LANTERN));
    }
}
