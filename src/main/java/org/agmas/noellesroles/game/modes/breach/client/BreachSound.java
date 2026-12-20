package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachAcoustics;
import org.agmas.noellesroles.game.modes.breach.BreachNet;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.WeakHashMap;

/** 爆破的短音效和声纹共用一次听距、音量和播放判定，不依赖实体追踪距离。 */
final class BreachSound {
    enum Kind {
        FOOT(0x75edff, 620, 0), GUN(0xff865b, 520, 1), RELOAD(0x81a8ff, 680, 2),
        BLADE(0xffdc90, 430, 0), CORE(0x72ffd2, 850, 2), SKILL(0xd293ff, 720, 1);

        final int color, millis, lane;
        Kind(int color, int millis, int lane) {
            this.color = color;
            this.millis = millis;
            this.lane = lane;
        }
    }

    record Profile(Kind kind, int range, float volume) {}
    private record Pulse(Kind kind, int sector, int strength, long start) {}
    private static final ArrayDeque<Pulse> pulses = new ArrayDeque<>();
    private static final ArrayDeque<SoundInstance> voices = new ArrayDeque<>();
    private static final WeakHashMap<WeighedSoundEvents, Boolean> clips = new WeakHashMap<>();
    private static long lastSound;
    private static float load;

    private BreachSound() {}

    static Profile profile(String event) {
        return switch (event) {
            case "step" -> new Profile(Kind.FOOT, BreachAcoustics.STEP_RANGE, .80f);
            case "land" -> new Profile(Kind.FOOT, BreachAcoustics.LAND_RANGE, .94f);
            case "side" -> new Profile(Kind.GUN, 94, .60f);
            case "smg" -> new Profile(Kind.GUN, 96, .48f);
            case "shot" -> new Profile(Kind.GUN, 100, .69f);
            case "rifle" -> new Profile(Kind.GUN, 104, .62f);
            case "scope" -> new Profile(Kind.GUN, 108, .74f);
            case "heavy" -> new Profile(Kind.GUN, 106, .53f);
            case "reload" -> new Profile(Kind.RELOAD, 48, .53f);
            case "swipe" -> new Profile(Kind.BLADE, 36, .52f);
            case "heavy_swipe" -> new Profile(Kind.BLADE, 48, .65f);
            case "plant", "defuse" -> new Profile(Kind.CORE, 64, .68f);
            case "burst" -> new Profile(Kind.CORE, 64, .72f);
            case "pulse" -> new Profile(Kind.CORE, 64, .46f);
            case "plant_work", "defuse_work" -> new Profile(Kind.CORE, 64, .56f);
            case "skill", "sensor", "tether" -> new Profile(Kind.SKILL, 64, .56f);
            default -> null;
        };
    }

    static void step(Minecraft mc, CompoundTag data) {
        var fallback = ResourceLocation.tryParse(data.getString("sound"));
        if (fallback == null) return;
        boolean land = data.getBoolean("land");
        var id = BreachFootstepSounds.resolve(mc, data.getString("block"),
                land ? data.getString("step") : fallback.toString(), land, fallback);
        // 材质库命中时保留 Presence Footsteps，否则优先使用 sre-lib 的爆破脚步。
        if (id.equals(fallback)) {
            var step = ResourceLocation.fromNamespaceAndPath("breach", land ? "land" : "step");
            if (mc.getSoundManager().getSoundEvent(step) != null) id = step;
        }
        var at = new Vec3(data.getDouble("x"), data.getDouble("y"), data.getDouble("z"));
        emit(mc, profile(land ? "land" : "step"), id, at,
                data.getFloat("volume"), data.getFloat("pitch"), data.getBoolean("self"));
    }

    static void play(Minecraft mc, String event, Vec3 origin) {
        play(mc, event, origin, event.equals("burst") ? .68f : 1f);
    }

    static void play(Minecraft mc, String event, Vec3 origin, float pitch) {
        var profile = profile(event.startsWith("skill_") ? "skill" : event);
        if (profile == null || profile.kind == Kind.FOOT) return;
        var id = clip(mc, event);
        emit(mc, profile, id, origin, 1, pitch, false);
    }

    // 独立资源包未装或只含占位文件时改用原版短音。按本次资源加载的事件缓存，只检查一次文件头。
    private static ResourceLocation clip(Minecraft mc, String event) {
        var id = ResourceLocation.fromNamespaceAndPath("breach", event);
        var sounds = mc.getSoundManager().getSoundEvent(id);
        if (sounds != null && clips.computeIfAbsent(sounds, ignored -> {
            var file = mc.getResourceManager().getResource(Sound.SOUND_LISTER.idToFile(id));
            if (file.isEmpty()) return true; // 自定义资源包也可以将事件映射到其他文件。
            try (var stream = new DataInputStream(file.get().open())) {
                return stream.readInt() == 0x4f676753; // OggS
            } catch (IOException e) {
                return false;
            }
        })) return id;
        if (event.startsWith("skill_") || event.equals("sensor") || event.equals("tether"))
            return SoundEvents.NOTE_BLOCK_PLING.value().getLocation();
        var fallback = switch (event) {
            case "burst" -> SoundEvents.GENERIC_EXPLODE.value();
            case "side", "smg" -> SoundEvents.FIREWORK_ROCKET_BLAST;
            case "reload" -> SoundEvents.CROSSBOW_LOADING_END.value();
            case "swipe" -> SoundEvents.PLAYER_ATTACK_SWEEP;
            case "heavy_swipe" -> SoundEvents.TRIDENT_THROW.value();
            case "plant" -> SoundEvents.RESPAWN_ANCHOR_CHARGE;
            case "defuse" -> SoundEvents.RESPAWN_ANCHOR_DEPLETE.value();
            case "plant_work" -> SoundEvents.IRON_TRAPDOOR_CLOSE;
            case "defuse_work" -> SoundEvents.IRON_TRAPDOOR_OPEN;
            case "pulse" -> SoundEvents.NOTE_BLOCK_BIT.value();
            default -> SoundEvents.FIREWORK_ROCKET_LARGE_BLAST;
        };
        return fallback.getLocation();
    }

    static float attenuation(double distance, int range) {
        if (!(distance >= 0 && distance < range)) return 0;
        double left = 1 - distance/range;
        return (float)(.35*left + .65*Math.sqrt(left));
    }

    private static boolean muted(Minecraft mc) {
        return mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0
                || mc.options.getSoundSourceVolume(SoundSource.PLAYERS) <= 0;
    }

    private static void emit(Minecraft mc, Profile profile, ResourceLocation id, Vec3 origin,
                             float volume, float pitch, boolean self) {
        if (mc.level == null || mc.player == null || muted(mc)
                || (!BreachClient.active() && !BreachClient.spectatorWithoutInstinct())) return;
        var camera = mc.gameRenderer.getMainCamera();
        if (!camera.isInitialized()) return;
        var ear = camera.getPosition();
        // 本人的脚步随收包时的视点居中，网络延迟不会制造来自身后的第二个人。
        if (self) origin = ear.add(0, -.85, 0);
        var delta = origin.subtract(ear);
        float falloff = attenuation(delta.length(), profile.range);
        float gain = profile.volume * volume * falloff * (self ? .60f : 1);
        if (!(gain > .005f && gain <= 1) || !Float.isFinite(pitch)) return;

        // 约百毫秒的短时能量包络。交叉火力时让后续声音平滑让出余量，不裁剪单发的起音。
        long now = Util.getMillis();
        float energy = load * (float)Math.exp((lastSound - now) / 110.0) + gain*gain;
        gain /= (float)Math.sqrt(Math.max(1, energy));
        // NONE 仅关掉原版 16 格的二次衰减，仍用绝对世界坐标、非相对声源。
        // OpenAL 保留声像，Sound Physics 仍可按真实声源计算遮挡和反射。
        var sound = new SimpleSoundInstance(id, SoundSource.PLAYERS, gain, Math.clamp(pitch, .5f, 2f),
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE,
                origin.x, origin.y, origin.z, false);
        var manager = mc.getSoundManager();
        manager.play(sound);
        if (!manager.isActive(sound)) return;
        load = energy;
        lastSound = now;
        if (voices.size() >= 64) manager.stop(voices.removeFirst());
        voices.addLast(sound);
        if (self || !BreachFeedback.local() || delta.horizontalDistanceSqr() < .25) return;

        // 只记世界方向的十二分区、三档强度和声音种类；不保存坐标、身份或跟踪目标。
        int sector = sector(delta.x, delta.z);
        int strength = falloff > .72f ? 3 : falloff > .40f ? 2 : 1;
        pulses.removeIf(p -> now - p.start >= p.kind.millis || p.sector == sector && p.kind == profile.kind);
        if (pulses.size() >= 12) pulses.removeFirst();
        pulses.addLast(new Pulse(profile.kind, sector, strength, now));
    }

    static int sector(double x, double z) {
        return Math.floorMod((int)Math.round(Math.toDegrees(Math.atan2(-x, z))/30), 12);
    }

    static void draw(GuiGraphics g) {
        if (pulses.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (!BreachFeedback.local() || muted(mc) || BreachClient.phase() == BreachNet.Phase.END
                || BreachClient.phase() == BreachNet.Phase.DRAFT) {
            pulses.clear();
            return;
        }
        if (mc.options.hideGui || SmokeAim.active()) return;
        long now = Util.getMillis();
        pulses.removeIf(p -> now - p.start >= p.kind.millis);
        float yaw = mc.gameRenderer.getMainCamera().getYRot();
        float base = Math.clamp(Math.min(g.guiWidth(), g.guiHeight())*.17f, 30f, 82f);
        var pose = g.pose();
        for (var p : pulses) {
            float t = (float)(now - p.start)/p.kind.millis;
            float fade = (1-t)*(1-t);
            int alpha = Math.round((145 + p.strength*30)*fade);
            if (alpha < 4) continue;
            int radius = Math.round(base + p.kind.lane*8 + 6*(1-fade));
            pose.pushPose();
            pose.translate(g.guiWidth()*.5f, g.guiHeight()*.5f, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(p.sector*30 - yaw - p.strength*5));
            for (int i = -p.strength; i <= p.strength; i++) {
                int height = 2 + p.strength - Math.abs(i);
                g.fill(-2, -radius-height-1, 2, -radius+1, (alpha/2 << 24) | 0x07121b);
                g.fill(-1, -radius-height, 1, -radius, (alpha << 24) | p.kind.color);
                pose.mulPose(Axis.ZP.rotationDegrees(5));
            }
            pose.popPose();
        }
    }

    static void clear() {
        pulses.clear();
        if (!voices.isEmpty()) {
            var manager = Minecraft.getInstance().getSoundManager();
            voices.forEach(manager::stop);
            voices.clear();
        }
        lastSound = 0;
        load = 0;
    }
}
