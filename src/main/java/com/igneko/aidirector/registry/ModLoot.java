package com.igneko.aidirector.registry;

import com.igneko.aidirector.compat.tacz.GunKitEntry;
import com.igneko.aidirector.core.TheAIDirector;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** Tipos de entrada de botín propios (usables en cualquier tabla de botín, también desde datapacks). */
public final class ModLoot {

    private static final DeferredRegister<LootPoolEntryType> ENTRIES = DeferredRegister.create(Registries.LOOT_POOL_ENTRY_TYPE, TheAIDirector.MOD_ID);

    /** Arma de TaCZ cargada + cargadores de su calibre + accesorio compatible opcional. */
    public static final RegistryObject<LootPoolEntryType> GUN_KIT = ENTRIES.register("gun_kit",
            () -> new LootPoolEntryType(new GunKitEntry.Serializer()));

    private ModLoot() {}

    public static void register(IEventBus modBus) {
        ENTRIES.register(modBus);
    }
}
