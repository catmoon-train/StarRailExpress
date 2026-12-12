package org.agmas.noellesroles.game.christmas.gift;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.christmas.ChristmasConfig;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;
import org.agmas.noellesroles.game.christmas.role.GoblinHandler;
import org.agmas.noellesroles.game.christmas.role.ReindeerHandler;

import java.util.*;

/** 礼盒展示与交互实体不存盘，真假仅记录在服务端会话中。 */
public final class GiftBoxManager {
    public static final String TARGET_TAG = "noellesroles_christmas_gift";
    private final ServerLevel level;
    private final ChristmasConfig.TierConfig tier;
    private final ChristmasConfig config;
    private final Map<BlockPos, Gift> gifts = new LinkedHashMap<>();
    private final Map<UUID, Long> lastUse = new HashMap<>();
    private int delay;
    private long ticks;

    public GiftBoxManager(ServerLevel level, ChristmasConfig.TierConfig tier, ChristmasConfig config) {
        this.level = level; this.tier = tier; this.config = config;
    }

    public void tick() {
        if (!ChristmasRuntime.isEnabled(level)) return;
        ticks++;
        lastUse.values().removeIf(time -> ticks - time >= 5);
        gifts.values().removeIf(g -> {
            if (g.expires > ticks && !g.display.isRemoved() && !g.target.isRemoved()) return false;
            g.discard(); return true;
        });
        if (delay > 0) { delay--; return; }
        delay = tier.publicGiftCooldownTicks - 1;
        if (gifts.size() >= tier.chimeGiftSpawnCount) return;
        spawnBatch(1);
    }

    public void spawnBatch(int count) {
        for (int i = 0; i < count; i++) {
            BlockPos pos = findPosition();
            if (pos == null) break;
            spawn(pos);
        }
    }

    private BlockPos findPosition() {
        var areas = AreasWorldComponent.KEY.get(level);
        var configured = config.gifts(areas.mapName);
        if (!configured.isEmpty()) {
            int start = level.random.nextInt(configured.size());
            for (int i = 0; i < configured.size(); i++) {
                var p = configured.get((start + i) % configured.size());
                BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
                if (valid(pos)) return pos;
            }
            return null;
        }
        List<ServerPlayer> players = level.players().stream().filter(ChristmasRuntime::eligible).toList();
        if (players.isEmpty()) return null;
        for (int i = 0; i < 32; i++) {
            BlockPos origin = players.get(level.random.nextInt(players.size())).blockPosition();
            BlockPos pos = origin.offset(level.random.nextInt(13) - 6, level.random.nextInt(5) - 2, level.random.nextInt(13) - 6);
            if (valid(pos)) return pos;
        }
        return null;
    }

    private boolean valid(BlockPos pos) {
        if (gifts.containsKey(pos) || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)
                || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var area = AreasWorldComponent.KEY.get(level).getPlayArea();
        if (area != null && !area.contains(Vec3.atCenterOf(pos))) return false;
        return level.getBlockState(pos).isAir() && level.getFluidState(pos).isEmpty()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    private void spawn(BlockPos pos) {
        GiftDisplay display = new GiftDisplay(level);
        display.setItemStack(new ItemStack(ChristmasItems.PUBLIC_GIFT_BOX));
        display.setItemTransform(ItemDisplayContext.NONE);
        display.setPos(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        GiftTarget target = new GiftTarget(level);
        target.setWidth(1); target.setHeight(1); target.setResponse(true);
        target.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        target.addTag(TARGET_TAG);
        if (!level.addFreshEntity(display)) return;
        if (!level.addFreshEntity(target)) { display.discard(); return; }
        gifts.put(pos, new Gift(display, target, true, ticks + config.giftLifetimeTicks));
    }

    public boolean place(ServerPlayer player, BlockPos pos, boolean coal) {
        if (!canReach(player,pos) || !valid(pos) || !isRole(player,"christmas_goblin") || gifts.values().stream().filter(g -> !g.real).count() >= tier.goblinMaxActivePranks) return false;
        spawn(pos);
        Gift gift = gifts.get(pos);
        if (gift == null) return false;
        gift.real = false; gift.coal = coal; gift.owner = player.getUUID();
        return true;
    }

    public InteractionResult interactEntity(ServerPlayer player, Entity entity) {
        for (var entry : gifts.entrySet()) {
            if (entry.getValue().target == entity) return interact(player, entry.getKey());
        }
        return InteractionResult.FAIL;
    }

    public InteractionResult interact(ServerPlayer player, BlockPos pos) {
        Gift gift = gifts.get(pos);
        if (gift == null) return InteractionResult.PASS;
        if (!canReach(player, pos) || !live(gift) || !player.hasLineOfSight(gift.target)) return InteractionResult.FAIL;
        if (lastUse.containsKey(player.getUUID())) return InteractionResult.CONSUME;
        lastUse.put(player.getUUID(), ticks);
        if (gift.real && isRole(player, "christmas_goblin") && player.isShiftKeyDown()) {
            return GoblinHandler.swap(player, pos) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        if (!gift.real && player.getMainHandItem().is(ChristmasItems.DEFUSER)) {
            player.getMainHandItem().shrink(1);
            gifts.remove(pos);
            gift.discard();
            io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(player).addToBalance(25);
            ChristmasRuntime.reward(player, 5);
            player.level().playSound(null, pos, net.minecraft.sounds.SoundEvents.SHEEP_SHEAR, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.2f);
            return InteractionResult.CONSUME;
        }
        if (!gift.real && isRole(player, "christmas_reindeer")) {
            return ReindeerHandler.disarm(player, pos) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        gifts.remove(pos);
        gift.discard();
        if (gift.real) GiftLootRules.reward(player);
        else if (gift.coal) ChristmasRuntime.session(level).bombs.arm(player, gift.owner);
        else {
            ChristmasFx.playTrickPop(level, Vec3.atCenterOf(pos).add(0, 0.4, 0));
            GiftLootRules.prank(player);
            ServerPlayer owner = gift.owner == null ? null : level.getServer().getPlayerList().getPlayer(gift.owner);
            if (owner != null) ChristmasRuntime.reward(owner,3);
        }
        return InteractionResult.CONSUME;
    }

    /** 哥布林把真礼盒替换为假礼盒；展示实体保持原样。 */
    public boolean swap(ServerPlayer player, BlockPos pos) {
        Gift gift = gifts.get(pos);
        if (!canReach(player, pos) || !isRole(player, "christmas_goblin") || !live(gift) || !gift.real
                || !player.hasLineOfSight(gift.target) || gifts.values().stream().filter(g -> !g.real).count() >= tier.goblinMaxActivePranks) return false;
        gift.real = false; gift.owner = player.getUUID();
        return true;
    }
    public boolean isTrue(BlockPos pos) { Gift gift = gifts.get(pos); return live(gift) && gift.real; }
    public boolean disarm(BlockPos pos) {
        Gift gift = gifts.get(pos);
        if (!live(gift) || gift.real) return false;
        gifts.remove(pos); gift.discard(); return true;
    }
    public List<BlockPos> fakePositions(ServerPlayer player) {
        if (player.serverLevel() != level || !ChristmasRuntime.eligible(player) || !isRole(player, "christmas_reindeer")) return List.of();
        return gifts.entrySet().stream().filter(e -> live(e.getValue()) && !e.getValue().real
                && player.distanceToSqr(Vec3.atCenterOf(e.getKey())) <= tier.reindeerSenseRadius * tier.reindeerSenseRadius).map(Map.Entry::getKey).toList();
    }
    private boolean canReach(ServerPlayer player, BlockPos pos) {
        return player.serverLevel() == level && ChristmasRuntime.eligible(player)
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 36;
    }
    private boolean isRole(ServerPlayer player, String id) {
        var role = SREGameWorldComponent.KEY.get(level).getRole(player);
        return role != null && role.identifier().getPath().equals(id);
    }
    private boolean live(Gift gift) { return gift != null && gift.expires > ticks && !gift.target.isRemoved() && !gift.display.isRemoved(); }
    public void clear() { gifts.values().forEach(Gift::discard); gifts.clear(); lastUse.clear(); delay = 0; ticks = 0; }

    private static final class Gift {
        final GiftDisplay display; final GiftTarget target; final long expires; boolean real;
        boolean coal;
        UUID owner;
        Gift(GiftDisplay display, GiftTarget target, boolean real, long expires) {
            this.display = display; this.target = target; this.real = real; this.expires = expires;
        }
        void discard() { display.discard(); target.discard(); }
    }
    private static final class GiftDisplay extends Display.ItemDisplay {
        GiftDisplay(Level level) { super(EntityType.ITEM_DISPLAY, level); }
        @Override public boolean shouldBeSaved() { return false; }
    }
    private static final class GiftTarget extends Interaction {
        GiftTarget(Level level) { super(EntityType.INTERACTION, level); }
        @Override public boolean shouldBeSaved() { return false; }
    }
}
