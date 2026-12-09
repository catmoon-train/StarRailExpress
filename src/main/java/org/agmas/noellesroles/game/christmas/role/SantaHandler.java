package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;
import org.agmas.noellesroles.game.christmas.gift.GiftLootRules;
import java.util.*;

public final class SantaHandler {
    private static boolean registered;
    private SantaHandler() {}
    public static void register() {
        if (registered) return;
        registered = true;
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(entity instanceof net.minecraft.world.entity.player.Player)
                    || !ChristmasRuntime.isEnabled(level) || !player.getMainHandItem().is(ChristmasItems.WISH_GIFT_BOX)
                    || !(ChristmasRoleRules.isRole(player, SantaRole.ID) || ChristmasRoleRules.isRole(player, ReindeerRole.ID))) return InteractionResult.PASS;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            return player instanceof ServerPlayer sender && entity instanceof ServerPlayer target && deliver(sender, target)
                    ? InteractionResult.CONSUME : InteractionResult.FAIL;
        });
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            if (GameUtils.isForcedDeathInProgress() || !(victim instanceof ServerPlayer p)) return true;
            SantaData data = activeData(p);
            if (data == null) return true;
            long now = p.level().getGameTime();
            if (now < data.escapeUntil) return false;
            if (data.progress.won() || data.escapeUsed) return true;
            data.escapeUsed = true;
            data.escapeUntil = now + data.session.tier.santaEscapeInvulnTicks;
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, data.session.tier.santaEscapeInvulnTicks, 1));
            p.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.SNOWFLAKE,p.getX(),p.getY()+1,p.getZ(),30,.6,.6,.6,.06);
            return false;
        });
    }
    public static SantaData data(ServerPlayer p) { return RoleData.getNullable(SantaData.class, p); }
    private static SantaData activeData(ServerPlayer p) {
        if (!ChristmasRoleRules.allowed(p, SantaRole.ID)) return null;
        SantaData d = data(p);
        if (d == null) return null;
        var s = ChristmasRuntime.session(p.serverLevel());
        if (d.session != s) {
            d.session = s; d.issued.clear(); d.escapeUsed = false; d.escapeUntil = 0; d.packUntil = 0;
            List<UUID> candidates = new ArrayList<>(candidates(p)); Collections.shuffle(candidates);
            d.progress.initialize(candidates,s.tier.santaTargetDeliveries); d.update();
        }
        return d;
    }
    private static List<UUID> candidates(ServerPlayer p) {
        return p.serverLevel().players().stream().filter(t -> t != p && ChristmasRuntime.eligible(t)).map(ServerPlayer::getUUID).toList();
    }
    public static void tick(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            SantaData d = activeData(p);
            if (d == null || level.getGameTime()%20 != 0 || d.progress.won()) continue;
            d.progress.replaceUnavailable(candidates(p));
            d.issued.retainAll(d.progress.pending()); d.packed = d.issued.size(); d.update();
        }
    }
    public static List<String> wishlist(ServerPlayer p) {
        SantaData d = activeData(p); if (d == null) return List.of();
        return d.progress.pending().stream().limit(d.session.tier.santaVisibleWishlistCount)
                .map(id -> p.server.getPlayerList().getPlayer(id)).filter(Objects::nonNull).map(t -> t.getGameProfile().getName()).toList();
    }
    public static boolean pack(ServerPlayer p, boolean quick) {
        SantaData d = activeData(p); if (d == null || d.progress.won() || d.issued.size() >= d.session.tier.santaBagCapacity) return false;
        long now = p.level().getGameTime();
        if (!quick && now < d.packUntil) return false;
        UUID target = d.progress.pending().stream().filter(id -> !d.issued.contains(id)).findFirst().orElse(null);
        if (target == null || p.getInventory().getFreeSlot() < 0) return false;
        ItemStack stack = new ItemStack(ChristmasItems.WISH_GIFT_BOX);
        CompoundTag tag = new CompoundTag(); tag.putUUID("TargetUuid",target); tag.putUUID("SantaUuid",p.getUUID()); tag.putLong("Round",d.session.started);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (!p.getInventory().add(stack)) return false;
        d.issued.add(target); d.packed=d.issued.size(); d.update();
        if (!quick) d.packUntil=now+d.session.tier.santaPackCooldownTicks;
        return true;
    }
    public static boolean deliver(ServerPlayer sender, ServerPlayer target) {
        ItemStack stack=sender.getMainHandItem();
        if (!ChristmasRuntime.eligible(sender) || !(ChristmasRoleRules.isRole(sender,SantaRole.ID) || ChristmasRoleRules.isRole(sender,ReindeerRole.ID)) || !stack.is(ChristmasItems.WISH_GIFT_BOX) || !ChristmasRoleRules.reachable(sender,target)) return false;
        CompoundTag tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if (!tag.hasUUID("TargetUuid") || !tag.hasUUID("SantaUuid") || !tag.getUUID("TargetUuid").equals(target.getUUID())) return false;
        ServerPlayer santa=sender.server.getPlayerList().getPlayer(tag.getUUID("SantaUuid"));
        if (santa==null || santa.serverLevel()!=sender.serverLevel()) return false;
        SantaData d=data(santa);
        if (d==null || d.session!=ChristmasRuntime.session(sender.serverLevel()) || tag.getLong("Round")!=d.session.started || !d.issued.contains(target.getUUID()) || !d.progress.deliver(target.getUUID())) return false;
        stack.shrink(1); d.issued.remove(target.getUUID()); d.packed=d.issued.size(); d.update();
        GiftLootRules.reward(target); SREPlayerMoodComponent.KEY.get(target).setMood(1f); SREPlayerShopComponent.KEY.get(target).addToBalance(30);
        ChristmasRuntime.reward(santa,5);
        // 每次成功送达都给送礼者与收礼者一个提示音；全部送达时仍保留全场胜利音。
        if (d.progress.won()) {
            for (ServerPlayer p:sender.serverLevel().players()) p.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(),net.minecraft.sounds.SoundSource.PLAYERS,.8f,1f);
        } else {
            sender.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(),net.minecraft.sounds.SoundSource.PLAYERS,.8f,1f);
            target.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(),net.minecraft.sounds.SoundSource.PLAYERS,.8f,1f);
        }
        return true;
    }
    /** 心愿礼盒被掉包后释放打包容量，原心愿仍然待投递。 */
    public static void giftStolen(ServerPlayer holder, ItemStack stack) {
        if (!stack.is(ChristmasItems.WISH_GIFT_BOX)) return;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.hasUUID("SantaUuid") || !tag.hasUUID("TargetUuid")) return;
        ServerPlayer santa = holder.server.getPlayerList().getPlayer(tag.getUUID("SantaUuid"));
        if (santa == null) return;
        SantaData d = data(santa);
        if (d == null || d.session == null || d.session != ChristmasRuntime.session(holder.serverLevel()) || tag.getLong("Round") != d.session.started) return;
        d.issued.remove(tag.getUUID("TargetUuid"));
        d.packed = d.issued.size();
        d.update();
    }
    public static boolean completed(ServerPlayer p) { SantaData d=data(p); return d!=null && d.progress.won(); }
}
