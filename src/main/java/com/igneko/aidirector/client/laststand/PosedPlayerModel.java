package com.igneko.aidirector.client.laststand;

import com.igneko.aidirector.core.TheAIDirector;
import com.mojang.logging.LogUtils;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;

/**
 * Modelo del jugador que, después de la animación normal (y la de TaCZ), aplica las poses de la
 * cinemática de la última resistencia: el saludo de puños y apuntar hacia la puerta. Sustituye al
 * modelo de los renderizadores de jugador al arrancar; fuera de la cinemática se comporta igual que el original.
 */
@OnlyIn(Dist.CLIENT)
public class PosedPlayerModel extends PlayerModel<AbstractClientPlayer> {

    public PosedPlayerModel(ModelPart root, boolean slim) {
        super(root, slim);
    }

    @Override
    public void setupAnim(AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        super.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        if (LastStandClient.applyPose(player, this)) {
            leftSleeve.copyFrom(leftArm);
            rightSleeve.copyFrom(rightArm);
            hat.copyFrom(head);
        }
    }

    @Mod.EventBusSubscriber(modid = TheAIDirector.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Installer {
        private Installer() {}

        @SubscribeEvent
        public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
            Field modelField = null;
            for (Field f : LivingEntityRenderer.class.getDeclaredFields()) {
                if (f.getType() == EntityModel.class) modelField = f;
            }
            if (modelField == null) {
                LogUtils.getLogger().warn("[AI Director] No se encontró el modelo del renderizador de jugador: la cinemática irá sin poses");
                return;
            }
            modelField.setAccessible(true);
            for (String skin : event.getSkins()) {
                LivingEntityRenderer<?, ?> renderer = event.getSkin(skin);
                if (renderer == null) continue;
                boolean slim = "slim".equals(skin);
                try {
                    modelField.set(renderer, new PosedPlayerModel(event.getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim));
                } catch (ReflectiveOperationException | RuntimeException e) {
                    LogUtils.getLogger().warn("[AI Director] No se pudo instalar el modelo con poses para '{}': {}", skin, e.toString());
                }
            }
        }
    }
}
