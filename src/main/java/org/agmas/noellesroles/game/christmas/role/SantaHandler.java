package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import org.agmas.noellesroles.game.christmas.ChristmasNetwork;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;
import org.agmas.noellesroles.game.christmas.gift.ChristmasFx;
import org.agmas.noellesroles.game.christmas.gift.GiftLootRules;

import java.util.*;

public final class SantaHandler {
    private static boolean registered;
    private SantaHandler() {}

    public static void register() {
        if (registered) return;
        registered = true;
        RoleSkill.register(SantaRole.register(), RoleSkill.skill(
                ResourceLocation.fromNamespaceAndPath("noellesroles", "christmas_santa_chime"),
                "skill.noellesroles.christmas_santa.chime", context -> chimeSense(context.player()))
                .cooldownTicks(500).showOnHud(true).build());
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(entity instanceof Player)
                    || !ChristmasRuntime.isEnabled(level)) return InteractionResult.PASS;
            ItemStack main = player.getMainHandItem();
            boolean isWish = main.is(ChristmasItems.WISH_GIFT_BOX);
            boolean isSurprise = main.is(ChristmasItems.SURPRISE_GIFT_BOX);
            if ((!isWish && !isSurprise)
                    || !(ChristmasRoleRules.isRole(player, SantaRole.ID) || ChristmasRoleRules.isRole(player, ReindeerRole.ID))) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (!(player instanceof ServerPlayer sender) || !(entity instanceof ServerPlayer target)) {
                return InteractionResult.FAIL;
            }
            boolean ok = isWish ? deliver(sender, target) : deliverSurprise(sender, target);
            return ok ? InteractionResult.CONSUME : InteractionResult.FAIL;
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
            p.serverLevel().sendParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + 1, p.getZ(), 30, .6, .6, .6, .06);
            p.displayClientMessage(Component.translatable("message.noellesroles.christmas.santa_escape"), true);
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
            d.session = s;
            d.issued.clear();
            d.escapeUsed = false;
            d.miraclePromptSent = false;
            d.escapeUntil = 0;
            d.packUntil = 0;
            List<UUID> candidates = new ArrayList<>(candidates(p));
            Collections.shuffle(candidates);
            d.progress.initialize(candidates, s.tier.santaTargetDeliveries, s.config.santaCheerTarget);
            issueStarterGift(p, d);
            d.update();
        }
        return d;
    }

    private static void issueStarterGift(ServerPlayer santa, SantaData d) {
        if (d.progress.pending().isEmpty() || santa.getInventory().getFreeSlot() < 0) return;
        UUID target = d.progress.pending().getFirst();
        ItemStack stack = createWishGift(target, santa.getUUID(), d.session.started);
        if (santa.getInventory().add(stack)) {
            d.issued.add(target);
            d.packed = d.issued.size();
        }
    }

    private static ItemStack createWishGift(UUID target, UUID santaId, long round) {
        ItemStack stack = new ItemStack(ChristmasItems.WISH_GIFT_BOX);
        CompoundTag tag = new CompoundTag();
        tag.putUUID("TargetUuid", target);
        tag.putUUID("SantaUuid", santaId);
        tag.putLong("Round", round);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static List<UUID> candidates(ServerPlayer p) {
        return p.serverLevel().players().stream().filter(t -> t != p && ChristmasRuntime.eligible(t)).map(ServerPlayer::getUUID).toList();
    }

    public static void tick(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            SantaData d = activeData(p);
            if (d == null) continue;
            if (d.progress.miracleLit() && level.getGameTime() % 10 == 0) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0, true, false));
                level.sendParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + 1.2, p.getZ(), 2, 0.4, 0.4, 0.4, 0.01);
            }
            if (level.getGameTime() % 20 != 0 || d.progress.won()) continue;
            d.progress.replaceUnavailable(candidates(p));
            d.issued.retainAll(d.progress.pending());
            d.packed = d.issued.size();
            d.update();
        }
    }

    public static List<String> wishlist(ServerPlayer p) {
        SantaData d = activeData(p);
        if (d == null) return List.of();
        return d.progress.pending().stream().limit(d.session.tier.santaVisibleWishlistCount)
                .map(id -> p.server.getPlayerList().getPlayer(id)).filter(Objects::nonNull).map(t -> t.getGameProfile().getName()).toList();
    }

    public static int cheer(ServerPlayer p) {
        SantaData d = activeData(p);
        return d == null ? 0 : d.progress.cheer();
    }

    public static int cheerTarget(ServerPlayer p) {
        SantaData d = activeData(p);
        return d == null ? 100 : d.progress.cheerTarget();
    }

    public static boolean canLightMiracle(ServerPlayer p) {
        SantaData d = activeData(p);
        return d != null && d.progress.canLightMiracle();
    }

    public static boolean isMiracleLit(ServerPlayer p) {
        SantaData d = activeData(p);
        return d != null && d.progress.miracleLit();
    }

    public static void addCheerFromTree(ServerLevel level, int amount) {
        if (amount <= 0) return;
        for (ServerPlayer p : level.players()) {
            SantaData d = activeData(p);
            if (d == null) continue;
            d.progress.addCheer(amount);
            d.update();
            checkMiraclePrompt(p, d);
        }
    }

    public static boolean pack(ServerPlayer p, boolean quick) {
        SantaData d = activeData(p);
        if (d == null) return false;
        if (d.progress.miracleLit()) {
            if (!quick) p.displayClientMessage(Component.translatable("message.noellesroles.christmas.miracle_already_lit"), true);
            return false;
        }
        if (d.issued.size() >= d.session.tier.santaBagCapacity) {
            if (!quick) p.displayClientMessage(Component.translatable("message.noellesroles.christmas.santa_bag_full", d.session.tier.santaBagCapacity), true);
            return false;
        }
        long now = p.level().getGameTime();
        if (!quick && now < d.packUntil) {
            int sec = (int) ((d.packUntil - now + 19) / 20);
            p.displayClientMessage(Component.translatable("message.noellesroles.christmas.pack_cooldown", sec), true);
            return false;
        }
        UUID target = d.progress.pending().stream().filter(id -> !d.issued.contains(id)).findFirst().orElse(null);
        if (target == null) {
            return packSurpriseInternal(p, d, quick, now);
        }
        if (p.getInventory().getFreeSlot() < 0) {
            if (!quick) p.displayClientMessage(Component.translatable("message.noellesroles.christmas.inventory_full"), true);
            return false;
        }
        ItemStack stack = createWishGift(target, p.getUUID(), d.session.started);
        if (!p.getInventory().add(stack)) return false;
        d.issued.add(target);
        d.packed = d.issued.size();
        d.update();
        if (!quick) d.packUntil = now + d.session.tier.santaPackCooldownTicks;
        ServerPlayer targetPlayer = p.server.getPlayerList().getPlayer(target);
        if (!quick) {
            p.displayClientMessage(Component.translatable("message.noellesroles.christmas.packed_wish",
                    targetPlayer != null ? targetPlayer.getDisplayName() : Component.literal("?")), true);
            p.level().playSound(null, p.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.9f, 1.2f);
        }
        return true;
    }

    public static boolean packSurprise(ServerPlayer p) {
        SantaData d = activeData(p);
        if (d == null) return false;
        return packSurpriseInternal(p, d, true, p.level().getGameTime());
    }

    private static boolean packSurpriseInternal(ServerPlayer p, SantaData d, boolean quick, long now) {
        if (p.getInventory().getFreeSlot() < 0) {
            if (!quick) p.displayClientMessage(Component.translatable("message.noellesroles.christmas.inventory_full"), true);
            return false;
        }
        ItemStack stack = new ItemStack(ChristmasItems.SURPRISE_GIFT_BOX);
        CompoundTag tag = new CompoundTag();
        tag.putUUID("SantaUuid", p.getUUID());
        tag.putLong("Round", d.session.started);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (!p.getInventory().add(stack)) return false;
        if (!quick) {
            d.packUntil = now + Math.max(80, d.session.tier.santaPackCooldownTicks - 40);
            p.displayClientMessage(Component.translatable("message.noellesroles.christmas.packed_surprise"), true);
            p.level().playSound(null, p.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.9f, 1.35f);
        }
        return true;
    }

    public static boolean packFromTree(ServerPlayer p) {
        SantaData d = activeData(p);
        if (d == null) return false;
        if (d.progress.canLightMiracle()) {
            return false;
        }
        return pack(p, false);
    }

    public static boolean deliver(ServerPlayer sender, ServerPlayer target) {
        ItemStack stack = sender.getMainHandItem();
        if (!ChristmasRuntime.eligible(sender)
                || !(ChristmasRoleRules.isRole(sender, SantaRole.ID) || ChristmasRoleRules.isRole(sender, ReindeerRole.ID))
                || !stack.is(ChristmasItems.WISH_GIFT_BOX) || !ChristmasRoleRules.reachable(sender, target)) return false;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.hasUUID("TargetUuid") || !tag.hasUUID("SantaUuid")) return false;
        if (!tag.getUUID("TargetUuid").equals(target.getUUID())) {
            ServerPlayer intended = sender.server.getPlayerList().getPlayer(tag.getUUID("TargetUuid"));
            sender.displayClientMessage(Component.translatable("message.noellesroles.christmas.wrong_recipient",
                    intended != null ? intended.getDisplayName() : Component.literal("?")), true);
            return false;
        }
        ServerPlayer santa = sender.server.getPlayerList().getPlayer(tag.getUUID("SantaUuid"));
        if (santa == null || santa.serverLevel() != sender.serverLevel()) return false;
        SantaData d = data(santa);
        if (d == null || d.session != ChristmasRuntime.session(sender.serverLevel()) || tag.getLong("Round") != d.session.started
                || !d.issued.contains(target.getUUID()) || !d.progress.deliver(target.getUUID())) return false;

        stack.shrink(1);
        d.issued.remove(target.getUUID());
        d.packed = d.issued.size();

        boolean isKiller = RoleTeam.isKiller(SREGameWorldComponent.KEY.get(target.level()).getRole(target));
        d.progress.addCheer(isKiller ? 35 : 30);
        d.update();

        GiftLootRules.reward(target);
        SREPlayerMoodComponent.KEY.get(target).setMood(1f);
        SREPlayerShopComponent.KEY.get(target).addToBalance(30);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 0));

        if (sender == santa) {
            SREPlayerShopComponent.KEY.get(santa).addToBalance(45);
            ChristmasRuntime.reward(santa, 6);
        } else {
            SREPlayerShopComponent.KEY.get(sender).addToBalance(40);
            ChristmasRuntime.reward(sender, 6);
            SREPlayerShopComponent.KEY.get(santa).addToBalance(25);
            ChristmasRuntime.reward(santa, 4);
            santa.displayClientMessage(Component.translatable("message.noellesroles.christmas.reindeer_delivered", target.getDisplayName()), true);
        }
        d.session.trees.onGiftDelivered();
        fireGiftGunFx(sender, target, 2);

        sender.displayClientMessage(Component.translatable("message.noellesroles.christmas.gift_delivered", target.getDisplayName()), true);
        target.displayClientMessage(Component.translatable("message.noellesroles.christmas.gift_received", sender.getDisplayName()), true);
        if (isKiller) {
            santa.displayClientMessage(Component.translatable("message.noellesroles.christmas.naughty_recipient", target.getDisplayName()), false);
        }
        checkMiraclePrompt(santa, d);
        ChristmasNetwork.sync(sender.serverLevel());
        return true;
    }

    public static boolean deliverSurprise(ServerPlayer sender, ServerPlayer target) {
        ItemStack stack = sender.getMainHandItem();
        if (!ChristmasRuntime.eligible(sender)
                || !(ChristmasRoleRules.isRole(sender, SantaRole.ID) || ChristmasRoleRules.isRole(sender, ReindeerRole.ID))
                || !stack.is(ChristmasItems.SURPRISE_GIFT_BOX) || !ChristmasRoleRules.reachable(sender, target)) return false;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.hasUUID("SantaUuid")) return false;
        ServerPlayer santa = sender.server.getPlayerList().getPlayer(tag.getUUID("SantaUuid"));
        if (santa == null || santa.serverLevel() != sender.serverLevel()) return false;
        SantaData d = data(santa);
        if (d == null || d.session != ChristmasRuntime.session(sender.serverLevel()) || tag.getLong("Round") != d.session.started) return false;
        if (!d.progress.deliverSurprise(target.getUUID())) {
            sender.displayClientMessage(Component.translatable("message.noellesroles.christmas.already_gifted", target.getDisplayName()), true);
            return false;
        }

        stack.shrink(1);
        boolean isKiller = RoleTeam.isKiller(SREGameWorldComponent.KEY.get(target.level()).getRole(target));
        d.progress.addCheer(isKiller ? 25 : 20);
        d.update();

        GiftLootRules.deliverSurpriseEvent(sender, target, isKiller);
        SREPlayerShopComponent.KEY.get(sender).addToBalance(25);
        ChristmasRuntime.reward(santa, 4);
        d.session.trees.onGiftDelivered();
        fireGiftGunFx(sender, target, 1);

        if (isKiller) {
            santa.displayClientMessage(Component.translatable("message.noellesroles.christmas.naughty_recipient", target.getDisplayName()), false);
        }
        checkMiraclePrompt(santa, d);
        ChristmasNetwork.sync(sender.serverLevel());
        return true;
    }

    public static boolean lightMiracle(ServerPlayer santa, BlockPos treeAnchor) {
        SantaData d = activeData(santa);
        if (d == null || !d.progress.lightMiracle()) return false;
        d.update();
        ServerLevel level = santa.serverLevel();
        Vec3 origin = Vec3.atCenterOf(treeAnchor).add(0, 2.2, 0);
        ChristmasFx.playConfettiGun(level, origin, new Vec3(0, 1, 0), ChristmasFx.STYLE_TREE_MIRACLE, 3);
        d.session.gifts.spawnBatch(2);
        SREPlayerShopComponent.KEY.get(santa).addToBalance(100);
        ChristmasRuntime.reward(santa, 12);

        // 授予无限狂欢礼花铃（12秒冷却）
        ItemStack infiniteBell = new ItemStack(ChristmasItems.PARTY_BELL);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("InfinitePartyBell", true);
        infiniteBell.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        ChristmasItems.give(santa, infiniteBell);

        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(Component.translatable("message.noellesroles.christmas.miracle_lit", santa.getDisplayName()), false);
            if (ChristmasRuntime.eligible(p)) {
                p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                p.removeEffect(MobEffects.BLINDNESS);
                ChristmasItems.give(p, new ItemStack(ChristmasItems.CANDY_CANE));
                level.sendParticles(ParticleTypes.FIREWORK, p.getX(), p.getY() + 1.8, p.getZ(), 10, 0.35, 0.35, 0.35, 0.08);
            }
        }
        ChristmasNetwork.sync(level);
        return true;
    }

    public static boolean chimeSense(ServerPlayer santa) {
        SantaData d = activeData(santa);
        if (d == null) return false;
        ServerLevel level = santa.serverLevel();
        santa.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 0));
        level.playSound(null, santa.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0f, 1.35f);
        level.sendParticles(ParticleTypes.SNOWFLAKE, santa.getX(), santa.getY() + 1.2, santa.getZ(), 20, 0.6, 0.6, 0.6, 0.04);

        ServerPlayer nearest = null;
        double bestDistSq = Double.MAX_VALUE;
        for (ServerPlayer candidate : level.players()) {
            if (candidate == santa || !ChristmasRuntime.eligible(candidate) || d.progress.hasGifted(candidate.getUUID())) continue;
            double distSq = candidate.distanceToSqr(santa);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                nearest = candidate;
            }
        }
        if (nearest != null) {
            int dist = (int) Math.round(Math.sqrt(bestDistSq));
            String arrow = direction(santa, nearest.blockPosition());
            santa.displayClientMessage(Component.translatable("message.noellesroles.christmas.chime_sense",
                    nearest.getDisplayName(), arrow, dist), true);
        } else {
            santa.displayClientMessage(Component.translatable("message.noellesroles.christmas.chime_no_target"), true);
        }
        return true;
    }

    private static String direction(ServerPlayer player, BlockPos pos) {
        double dx = pos.getX() + 0.5 - player.getX();
        double dz = pos.getZ() + 0.5 - player.getZ();
        if (dx * dx + dz * dz < 1) return "•";
        double relative = Math.toDegrees(Math.atan2(-dx, dz)) - player.getYRot();
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        return arrows[Math.floorMod((int) Math.round(relative / 45), 8)];
    }

    private static void fireGiftGunFx(ServerPlayer sender, ServerPlayer target, int intensity) {
        Vec3 origin = sender.getEyePosition().add(sender.getLookAngle().scale(0.45));
        Vec3 targetCenter = target.position().add(0, 1.15, 0);
        Vec3 dir = targetCenter.subtract(origin);
        ChristmasFx.playConfettiGun(sender.serverLevel(), origin, dir, ChristmasFx.STYLE_GIFT_GUN, intensity);
    }

    private static void checkMiraclePrompt(ServerPlayer santa, SantaData d) {
        if (!d.miraclePromptSent && d.progress.canLightMiracle()) {
            d.miraclePromptSent = true;
            santa.displayClientMessage(Component.translatable("message.noellesroles.christmas.miracle_ready"), false);
            santa.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 1.25f);
        }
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

    public static boolean completed(ServerPlayer p) {
        SantaData d = data(p);
        return d != null && d.progress.won();
    }
}
