package com.igneko.aidirector.compat.tacz;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.igneko.aidirector.registry.ModLoot;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.builder.AttachmentItemBuilder;
import com.tacz.guns.resource.index.CommonAttachmentIndex;
import com.tacz.guns.resource.index.CommonGunIndex;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryType;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Entrada de botín {@code aidirector:gun_kit}: un arma de TaCZ ya cargada, entre {@code min_mags} y
 * {@code max_mags} cargadores de SU calibre y, con probabilidad {@code attachment_chance}, un accesorio
 * compatible con esa arma.
 * <pre>
 * {"type": "aidirector:gun_kit", "weight": 3, "gun": "tacz:ak47", "min_mags": 2, "max_mags": 4, "attachment_chance": 0.3}
 * {"type": "aidirector:gun_kit", "weight": 1, "gun_type": "sniper"}   ← cualquier francotirador de cualquier gunpack
 * </pre>
 * Con {@code gun_type} se elige un arma al azar de ese tipo entre todos los gunpacks cargados, así que
 * también salen armas de packs de terceros. Si el arma no existe no se genera nada.
 */
public class GunKitEntry extends LootPoolSingletonContainer {

    @Nullable private final ResourceLocation gun;
    @Nullable private final String gunType;
    private final int minMags, maxMags;
    private final float attachmentChance;

    protected GunKitEntry(@Nullable ResourceLocation gun, @Nullable String gunType, int minMags, int maxMags, float attachmentChance,
                          int weight, int quality, LootItemCondition[] conditions, LootItemFunction[] functions) {
        super(weight, quality, conditions, functions);
        this.gun = gun;
        this.gunType = gunType;
        this.minMags = Math.max(0, minMags);
        this.maxMags = Math.max(this.minMags, maxMags);
        this.attachmentChance = attachmentChance;
    }

    @Override
    public LootPoolEntryType getType() {
        return ModLoot.GUN_KIT.get();
    }

    @Override
    protected void createItemStack(Consumer<ItemStack> out, LootContext ctx) {
        RandomSource random = ctx.getRandom();
        ResourceLocation id = gun != null ? gun : randomGunOfType(random);
        if (id == null || !TaczGuns.gunExists(id)) return;
        ItemStack weapon = TaczGuns.buildGun(id);
        if (weapon.isEmpty()) return;

        // Munición del calibre exacto del arma: varios cargadores, partidos en pilas válidas.
        TaczGuns.ammoId(weapon).ifPresent(ammo -> {
            int mag = Math.max(6, TaczGuns.magazineSize(weapon));
            int rounds = mag * (minMags + random.nextInt(maxMags - minMags + 1));
            ItemStack probe = TaczGuns.ammoStack(ammo, 1);
            int max = Math.max(1, probe.getMaxStackSize());
            rounds = Math.min(rounds, max * 4);
            while (rounds > 0) {
                int n = Math.min(max, rounds);
                out.accept(TaczGuns.ammoStack(ammo, n));
                rounds -= n;
            }
        });

        if (attachmentChance > 0 && random.nextFloat() < attachmentChance) {
            ItemStack extra = randomCompatibleAttachment(weapon, random);
            if (!extra.isEmpty()) out.accept(extra);
        }
        out.accept(weapon);
    }

    @Nullable
    private ResourceLocation randomGunOfType(RandomSource random) {
        if (gunType == null) return null;
        List<ResourceLocation> matches = new ArrayList<>();
        for (Map.Entry<ResourceLocation, CommonGunIndex> e : TimelessAPI.getAllCommonGunIndex()) {
            if (gunType.equalsIgnoreCase(e.getValue().getType())) matches.add(e.getKey());
        }
        return matches.isEmpty() ? null : matches.get(random.nextInt(matches.size()));
    }

    /** Un accesorio al azar (mira, bocacha, empuñadura, culata, cargador...) que esa arma admite. */
    private static ItemStack randomCompatibleAttachment(ItemStack weapon, RandomSource random) {
        IGun igun = IGun.getIGunOrNull(weapon);
        if (igun == null) return ItemStack.EMPTY;
        List<ItemStack> options = new ArrayList<>();
        for (Map.Entry<ResourceLocation, CommonAttachmentIndex> e : TimelessAPI.getAllCommonAttachmentIndex()) {
            String path = e.getKey().getPath().toLowerCase(Locale.ROOT);
            if (path.contains("golden") || path.contains("deagle")) continue; // accesorios de armas concretas
            ItemStack candidate = AttachmentItemBuilder.create().setId(e.getKey()).build();
            if (igun.allowAttachment(weapon, candidate)) options.add(candidate);
        }
        return options.isEmpty() ? ItemStack.EMPTY : options.get(random.nextInt(options.size()));
    }

    public static class Serializer extends LootPoolSingletonContainer.Serializer<GunKitEntry> {

        @Override
        public void serializeCustom(JsonObject json, GunKitEntry entry, JsonSerializationContext ctx) {
            super.serializeCustom(json, entry, ctx);
            if (entry.gun != null) json.addProperty("gun", entry.gun.toString());
            if (entry.gunType != null) json.addProperty("gun_type", entry.gunType);
            json.addProperty("min_mags", entry.minMags);
            json.addProperty("max_mags", entry.maxMags);
            json.addProperty("attachment_chance", entry.attachmentChance);
        }

        @Override
        protected GunKitEntry deserialize(JsonObject json, JsonDeserializationContext ctx, int weight, int quality,
                                          LootItemCondition[] conditions, LootItemFunction[] functions) {
            ResourceLocation gun = json.has("gun") ? new ResourceLocation(GsonHelper.getAsString(json, "gun")) : null;
            String type = json.has("gun_type") ? GsonHelper.getAsString(json, "gun_type") : null;
            return new GunKitEntry(gun, type, GsonHelper.getAsInt(json, "min_mags", 2), GsonHelper.getAsInt(json, "max_mags", 3),
                    GsonHelper.getAsFloat(json, "attachment_chance", 0f), weight, quality, conditions, functions);
        }
    }
}
