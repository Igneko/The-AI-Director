package com.igneko.aidirector.core.achievement;

import com.google.gson.JsonObject;
import com.igneko.aidirector.core.TheAIDirector;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/**
 * Criterio de logro genérico: {@code {"trigger": "aidirector:achievement", "conditions": {"id": "..."}}}.
 * El código del mod decide cuándo se cumple cada logro y lo dispara con {@link #trigger(ServerPlayer, String)}.
 */
public final class AchievementTrigger extends SimpleCriterionTrigger<AchievementTrigger.Instance> {

    static final ResourceLocation ID = new ResourceLocation(TheAIDirector.MOD_ID, "achievement");
    public static final AchievementTrigger INSTANCE = new AchievementTrigger();

    private AchievementTrigger() {}

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    protected Instance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        return new Instance(player, GsonHelper.getAsString(json, "id"));
    }

    public void trigger(ServerPlayer player, String id) {
        trigger(player, instance -> instance.id.equals(id));
    }

    public static final class Instance extends AbstractCriterionTriggerInstance {
        private final String id;

        Instance(ContextAwarePredicate player, String id) {
            super(ID, player);
            this.id = id;
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            json.addProperty("id", id);
            return json;
        }
    }
}
