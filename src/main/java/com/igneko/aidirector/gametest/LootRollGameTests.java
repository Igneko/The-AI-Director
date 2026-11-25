package com.igneko.aidirector.gametest;

import com.igneko.aidirector.core.TheAIDirector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/**
 * Tira cada tabla de botín muchas veces sobre un cofre de 27 huecos (igual que al abrirlo en el juego)
 * y escribe en {@code aidirector_dump/loot_rolls.txt} qué sale de media. Solo se ejecuta con la
 * variable de entorno {@code AIDIR_LOOTROLL} (lista de tablas separadas por comas, sin "chests/").
 */
@GameTestHolder(TheAIDirector.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LootRollGameTests {

    private static final int ROLLS = 300;

    private LootRollGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void lootRolls(GameTestHelper helper) {
        String env = System.getenv("AIDIR_LOOTROLL");
        if (env == null || env.isBlank()) {
            helper.succeed();
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        StringBuilder out = new StringBuilder();
        for (String name : env.split(",")) {
            name = name.trim();
            ResourceLocation id = name.contains(":") ? new ResourceLocation(name) : new ResourceLocation(TheAIDirector.MOD_ID, "chests/" + name);
            LootTable table = level.getServer().getLootData().getLootTable(id);
            if (table == LootTable.EMPTY) {
                helper.fail("No existe la tabla " + id);
                return;
            }
            Map<String, long[]> agg = new TreeMap<>();
            long slots = 0, guns = 0;
            for (int i = 0; i < ROLLS; i++) {
                SimpleContainer chest = new SimpleContainer(27);
                LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                        .create(LootContextParamSets.CHEST);
                if (i < 5) {
                    LootParams raw = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                            .create(LootContextParamSets.CHEST);
                    StringBuilder line = new StringBuilder("   [crudo] ");
                    for (ItemStack st : table.getRandomItems(raw)) line.append(describe(st)).append(" x").append(st.getCount()).append("; ");
                    out.append(line).append(System.lineSeparator());
                }
                table.fill(chest, params, level.random.nextLong());
                for (int s = 0; s < chest.getContainerSize(); s++) {
                    ItemStack st = chest.getItem(s);
                    if (st.isEmpty()) continue;
                    slots++;
                    String key = describe(st);
                    if (key.startsWith("tacz:modern_kinetic_gun")) guns++;
                    long[] a = agg.computeIfAbsent(key, k -> new long[3]);
                    a[0]++;
                    a[1] += st.getCount();
                    a[2] = st.getMaxStackSize();
                }
            }
            out.append(String.format("== %s: %.1f huecos ocupados por cofre, arma en %.0f%% de los cofres%n", name,
                    slots / (double) ROLLS, 100.0 * guns / ROLLS));
            agg.entrySet().stream().sorted((x, y) -> Long.compare(y.getValue()[1], x.getValue()[1])).forEach(e ->
                    out.append(String.format("   %-46s pilas/cofre %.2f  unidades/cofre %.1f  (máx. pila %d)%n", e.getKey(),
                            e.getValue()[0] / (double) ROLLS, e.getValue()[1] / (double) ROLLS, e.getValue()[2])));
        }
        try {
            Path dir = FMLPaths.GAMEDIR.get().resolve("aidirector_dump");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("loot_rolls.txt"), out.toString());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        helper.succeed();
    }

    private static String describe(ItemStack st) {
        String key = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        CompoundTag tag = st.getTag();
        if (tag != null) {
            for (String k : new String[]{"GunId", "AmmoId", "AttachmentId"}) {
                if (tag.contains(k)) return key + " " + tag.getString(k);
            }
        }
        return key;
    }
}
