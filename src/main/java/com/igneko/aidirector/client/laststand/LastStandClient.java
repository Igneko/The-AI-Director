package com.igneko.aidirector.client.laststand;

import com.igneko.aidirector.core.TheAIDirector;
import com.igneko.aidirector.core.laststand.LastStandScript;
import com.igneko.aidirector.network.LastStandCinematicPacket;
import com.igneko.aidirector.registry.ModSounds;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Cliente de la última resistencia: aviso de reunión, la cinemática (cámara, poses, sonidos y bloqueo
 * total del control) y la música de la horda final.
 *
 * <p>La cámara va en tercera persona (para que se vea el propio jugador) y su posición y ángulos se
 * sustituyen fotograma a fotograma según el guion de {@link CinematicShots}. Todo se mide en ticks de
 * cliente sin pausa, así que si el juego se pausa la cinemática espera.
 */
@Mod.EventBusSubscriber(modid = TheAIDirector.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class LastStandClient {

    /** Un superviviente de la cinemática. */
    record Member(int entityId, String name, Vec3 stage, float stageYaw, Vec3 defense, float defenseYaw) {
        Vec3 spot(boolean defensePhase) {
            return defensePhase ? defense : stage;
        }

        float yaw(boolean defensePhase) {
            return defensePhase ? defenseYaw : stageYaw;
        }
    }

    /** Datos de la cinemática en curso. */
    static final class Cinematic {
        final Vec3 center, door, dir, side;
        final int fightSeconds;
        final List<Member> members;
        final boolean dap;
        final List<CinematicShots.Shot> shots;
        long start;
        final Set<String> fired = new HashSet<>();
        @Nullable CameraType previousCamera;

        Cinematic(LastStandCinematicPacket p) {
            center = new Vec3(p.cx(), p.cy(), p.cz());
            door = new Vec3(p.doorX(), p.doorY(), p.doorZ());
            dir = new Vec3(p.dirX(), 0, p.dirZ());
            side = new Vec3(-p.dirZ(), 0, p.dirX());
            fightSeconds = p.fightSeconds();
            List<Member> list = new ArrayList<>();
            for (LastStandCinematicPacket.Member m : p.members()) {
                list.add(new Member(m.entityId(), m.name(), new Vec3(m.sx(), m.sy(), m.sz()), m.syaw(),
                        new Vec3(m.dx(), m.dy(), m.dz()), m.dyaw()));
            }
            members = List.copyOf(list);
            dap = members.size() == 2 && members.get(0).stage().distanceToSqr(members.get(0).defense()) > 0.01;
            shots = CinematicShots.build(this);
        }

        /** Momento (s) en que los supervivientes pasan a la línea de defensa. */
        double defenseAt() {
            return dap ? LastStandScript.DEFENSE_SWITCH_SECONDS : 0;
        }

        boolean solo() {
            return members.size() == 1;
        }
    }

    @Nullable static Cinematic active;
    static long ticks;
    // Aviso de reunión (antes de la cinemática).
    static int gatherInside, gatherNeeded = -1, gatherTicksLeft = -1, gatherSolo = -1;
    static long gatherStamp;
    @Nullable private static SimpleSoundInstance music;
    @Nullable private static Method cameraSetPosition;

    private LastStandClient() {}

    // ------------------------------------------------------------------ red

    public static void onStatus(int inside, int needed, int ticksLeft, int soloPresses) {
        gatherSolo = soloPresses;
        gatherInside = inside;
        gatherNeeded = needed;
        gatherTicksLeft = ticksLeft;
        gatherStamp = ticks;
    }

    public static void start(LastStandCinematicPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        Cinematic c = new Cinematic(packet);
        c.start = ticks;
        c.previousCamera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        gatherNeeded = -1;
        if (mc.screen != null && !(mc.screen instanceof PauseScreen)) mc.setScreen(null);
        mc.getSoundManager().stop();
        mc.getMusicManager().stopPlaying();
        active = c;
    }

    public static void music(boolean play) {
        Minecraft mc = Minecraft.getInstance();
        stopMusic();
        if (!play) return;
        mc.getMusicManager().stopPlaying();
        music = new SimpleSoundInstance(ModSounds.LAST_STAND_MUSIC.get().getLocation(), SoundSource.RECORDS, 1f, 1f,
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        mc.getSoundManager().play(music);
    }

    private static void finish() {
        Minecraft mc = Minecraft.getInstance();
        Cinematic c = active;
        active = null;
        if (c != null && c.previousCamera != null) mc.options.setCameraType(c.previousCamera);
    }

    public static boolean inCinematic() {
        return active != null;
    }

    /** Cuándo aparece el texto final ("Mantened la línea" / "No hay retirada"). */
    static double finalTextAt(Cinematic c) {
        return c.solo() ? 14.3 : 14.8;
    }

    private static void stopMusic() {
        if (music != null) Minecraft.getInstance().getSoundManager().stop(music);
        music = null;
    }

    /** Segundos de cinemática transcurridos (con la fracción del fotograma). */
    static double time(float partialTick) {
        Cinematic c = active;
        if (c == null) return -1;
        boolean paused = Minecraft.getInstance().isPaused();
        return (ticks - c.start + (paused ? 0 : partialTick)) / 20.0;
    }

    // ------------------------------------------------------------------ ciclo

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START) {
            if (active != null) {
                // Sin control: se tragan todas las teclas (inventario, chat, cámara, soltar, recargar...).
                for (KeyMapping key : mc.options.keyMappings) {
                    while (key.consumeClick()) { }
                    key.setDown(false);
                }
                if (mc.screen != null && !(mc.screen instanceof PauseScreen)) mc.setScreen(null);
                if (mc.player != null) mc.player.setSprinting(false);
            }
            return;
        }
        if (mc.level == null) {
            if (active != null) finish();
            music = null;
            gatherNeeded = -1;
            return;
        }
        if (music != null && (mc.player == null || mc.player.isDeadOrDying())) stopMusic();
        if (mc.isPaused()) return;
        ticks++;
        if (gatherNeeded >= 0 && ticks - gatherStamp > 40) gatherNeeded = -1;
        Cinematic c = active;
        if (c == null) return;
        double t = (ticks - c.start) / 20.0;
        cues(c, t);
        if (t >= LastStandScript.CINEMATIC_SECONDS) finish();
    }

    /** Sonidos del guion, cada uno una sola vez. */
    private static void cues(Cinematic c, double t) {
        cue(c, t, "gate", 0.0, ModSounds.LAST_STAND_GATE.get(), 1f, c.solo() ? 0.85f : 1f);
        cue(c, t, "drone", 0.0, ModSounds.LAST_STAND_DRONE.get(), 1f, c.solo() ? 0.9f : 1f);
        cue(c, t, "gate2", 0.42, ModSounds.LAST_STAND_GATE.get(), 0.9f, c.solo() ? 0.72f : 0.86f);
        cue(c, t, "title", 0.5, ModSounds.LAST_STAND_BOOM.get(), 1f, c.solo() ? 0.8f : 1f);
        cue(c, t, "in", 4.2, ModSounds.LAST_STAND_WHOOSH.get(), 0.8f, 1f);
        if (c.dap) {
            double impact = LastStandScript.DAP_IMPACT_SECONDS;
            cue(c, t, "cutDap", 6.0, ModSounds.LAST_STAND_WHOOSH.get(), 0.4f, 1.3f);
            cue(c, t, "rise", 6.45, ModSounds.LAST_STAND_WHOOSH.get(), 0.6f, 0.7f);
            cue(c, t, "dap", impact, ModSounds.LAST_STAND_IMPACT.get(), 1f, 1f);
            cue(c, t, "dapBoom", impact, ModSounds.LAST_STAND_BOOM.get(), 0.9f, 1.25f);
            cue(c, t, "dapBass", impact, ModSounds.LAST_STAND_BOOM.get(), 1f, 0.55f);
            cue(c, t, "dapRing", impact, ModSounds.LAST_STAND_GATE.get(), 0.35f, 1.9f);
            cue(c, t, "overhead", 7.4, ModSounds.LAST_STAND_WHOOSH.get(), 0.4f, 1.1f);
            cue(c, t, "dip", LastStandScript.DIP_IN, ModSounds.LAST_STAND_WHOOSH.get(), 0.7f, 0.8f);
        }
        for (int i = 0; i < c.shots.size(); i++) {
            CinematicShots.Shot s = c.shots.get(i);
            if (s.t0() > 4.3 && s.t0() < 14 && (!c.dap || s.t0() > LastStandScript.DIP_END)) {
                cue(c, t, "cut" + i, s.t0(), ModSounds.LAST_STAND_WHOOSH.get(), 0.45f, 1.15f);
            }
        }
        // Al sacar el arma, un golpe seco.
        cue(c, t, "draw", LastStandScript.drawSeconds(c.members.size()) + (c.dap ? 0.45 : 0), ModSounds.LAST_STAND_IMPACT.get(), 0.8f, 0.6f);
        cue(c, t, "hold", finalTextAt(c), ModSounds.LAST_STAND_BOOM.get(), 1f, 0.9f);
        cue(c, t, "door1", 15.0, ModSounds.LAST_STAND_DOOR.get(), 1f, 0.7f);
        cue(c, t, "door2", 15.55, ModSounds.LAST_STAND_DOOR.get(), 1f, 0.62f);
        cue(c, t, "door3", 16.05, ModSounds.LAST_STAND_DOOR.get(), 1f, 0.75f);
        cue(c, t, "end", 16.7, ModSounds.LAST_STAND_BOOM.get(), 1f, 0.8f);
    }

    private static void cue(Cinematic c, double t, String id, double at, SoundEvent sound, float volume, float pitch) {
        if (t < at || !c.fired.add(id)) return;
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), SoundSource.MASTER, volume, pitch,
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (active != null) finish();
        stopMusic();
        gatherNeeded = -1;
    }

    /** Cada fotograma: los supervivientes en su sitio y mirando donde dice el guion. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || active == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Cinematic c = active;
        double t = time(event.renderTickTime);
        boolean defense = t >= c.defenseAt();
        for (Member m : c.members) {
            Entity e = mc.level.getEntity(m.entityId());
            if (!(e instanceof Player p)) continue;
            Vec3 pos = m.spot(defense);
            float yaw = m.yaw(defense);
            p.setPos(pos.x, pos.y, pos.z);
            p.xo = p.xOld = pos.x;
            p.yo = p.yOld = pos.y;
            p.zo = p.zOld = pos.z;
            p.setYRot(yaw);
            p.yRotO = yaw;
            p.setYHeadRot(yaw);
            p.yHeadRotO = yaw;
            p.setYBodyRot(yaw);
            p.yBodyRotO = yaw;
            p.setXRot(0);
            p.xRotO = 0;
            p.setDeltaMovement(Vec3.ZERO);
        }
    }

    // ------------------------------------------------------------------ cámara

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Cinematic c = active;
        if (c == null) return;
        CinematicShots.Pose pose = CinematicShots.at(c, time((float) event.getPartialTick()));
        setCameraPosition(event.getCamera(), pose.pos());
        event.setYaw(pose.yaw());
        event.setPitch(pose.pitch());
        event.setRoll(pose.roll());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Cinematic c = active;
        if (c == null || !event.usedConfiguredFov()) return;
        event.setFOV(CinematicShots.at(c, time((float) event.getPartialTick())).fov());
    }

    /** {@code Camera.setPosition(Vec3)} es protegido: se busca por firma (vale con y sin ofuscar). */
    private static void setCameraPosition(Camera camera, Vec3 pos) {
        try {
            if (cameraSetPosition == null) {
                for (Method m : Camera.class.getDeclaredMethods()) {
                    if (m.getReturnType() == void.class && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Vec3.class) {
                        m.setAccessible(true);
                        cameraSetPosition = m;
                    }
                }
            }
            if (cameraSetPosition != null) cameraSetPosition.invoke(camera, pos);
        } catch (ReflectiveOperationException ignored) {
            // Si no se puede mover la cámara, la cinemática se ve desde la tercera persona normal.
        }
    }

    // ------------------------------------------------------------------ bloqueo del control

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (active == null) return;
        var input = event.getInput();
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (active == null) return;
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (active != null) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (active != null) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderHand(RenderHandEvent event) {
        if (active != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (active != null) event.setResult(Event.Result.DENY);
    }

    /** Durante la cinemática no suena nada de fuera; durante la horda final, solo calla la música del juego. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlaySound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound == null) return;
        boolean ours = TheAIDirector.MOD_ID.equals(sound.getLocation().getNamespace()) && sound.getLocation().getPath().startsWith("laststand.");
        if (ours) return;
        if (active != null) {
            event.setSound(null);
        } else if (music != null && sound.getSource() == SoundSource.MUSIC && Minecraft.getInstance().getSoundManager().isActive(music)) {
            event.setSound(null);
        }
    }

    /** Sin HUD: solo el overlay de la cinemática. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (active != null && !event.getOverlay().id().getPath().equals("last_stand")) event.setCanceled(true);
    }

    @Mod.EventBusSubscriber(modid = TheAIDirector.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Overlays {
        private Overlays() {}

        @SubscribeEvent
        public static void register(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("last_stand", LastStandOverlay::render);
        }
    }

    // ------------------------------------------------------------------ poses

    /**
     * Pose del saludo de puños, con la mano derecha (vacía), sobre el modelo ya animado. Devuelve true si
     * cambió algo. Al terminar, cada uno saca su arma y es el propio arma quien coloca los brazos.
     */
    static boolean applyPose(AbstractClientPlayer player, PosedPlayerModel model) {
        Cinematic c = active;
        if (c == null || !c.dap) return false;
        boolean member = false;
        for (Member m : c.members) member |= m.entityId() == player.getId();
        if (!member) return false;
        double tau = time(Minecraft.getInstance().getFrameTime()) - LastStandScript.DAP_START_SECONDS;
        // Congelado del golpe: los puños se quedan juntos un instante tras el choque.
        double stop = LastStandScript.HIT_STOP_SECONDS;
        if (tau > 0.75) tau = tau < 0.75 + stop ? 0.75 : tau - stop;
        if (tau <= 0 || tau >= 1.6) return false;
        float restX = model.rightArm.xRot, restY = model.rightArm.yRot, restZ = model.rightArm.zRot;
        float x, y, z;
        if (tau < 0.45) {                       // sube el brazo
            float u = ease((float) (tau / 0.45));
            x = lerp(restX, -0.95f, u);
            y = lerp(restY, 0f, u);
            z = lerp(restZ, 0.05f, u);
        } else if (tau < 0.75) {                // se acerca despacio... y choca
            float u = (float) ((tau - 0.45) / 0.30);
            u = u * u * u;
            x = lerp(-0.95f, -1.31f, u);
            y = 0f;
            z = lerp(0.05f, 0f, u);
        } else if (tau < 0.95) {                // rebote y "explosión" de la mano hacia fuera
            float u = ease((float) ((tau - 0.75) / 0.20));
            x = lerp(-1.31f, -1.02f, u);
            y = 0f;
            z = lerp(0f, 0.5f, u);
        } else {                                // vuelve a su sitio
            float u = ease((float) ((tau - 0.95) / 0.65));
            x = lerp(-1.02f, restX, u);
            y = lerp(0f, restY, u);
            z = lerp(0.5f, restZ, u);
        }
        model.rightArm.xRot = x;
        model.rightArm.yRot = y;
        model.rightArm.zRot = z;
        // Asentimiento al chocar.
        double nod = Math.exp(-Math.pow((tau - 0.78) / 0.12, 2));
        model.head.xRot += (float) (0.18 * nod);
        return true;
    }

    static float ease(float v) {
        v = Math.max(0f, Math.min(1f, v));
        return 1f - (1f - v) * (1f - v) * (1f - v);
    }

    static float lerp(float a, float b, float u) {
        return a + (b - a) * u;
    }
}
