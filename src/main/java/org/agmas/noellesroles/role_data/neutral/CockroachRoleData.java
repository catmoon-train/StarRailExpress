package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.api.visual.SouthernCockroachVisualState;
import org.agmas.noellesroles.game.roles.SmallRoleJump;
import org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachEgg;
import org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachGrowth;
import org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachPounce;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import java.util.Locale;

/** 体型由服务端累计吸金决定，公开缩放随原版属性同步，卵只保留在服务端。 */
public final class CockroachRoleData extends SimpleRoleData {
    public static final ResourceLocation SCALE_ID = Noellesroles.id("southern_cockroach_size");
    public final CockroachEgg egg = new CockroachEgg();
    public final CockroachPounce pounce = new CockroachPounce();
    private CockroachGrowth growth;
    private final SmallRoleJump mapJump = new SmallRoleJump();
    private int sizeSteps = 1;
    private boolean crawling;
    private int remainingSeconds;
    private ItemStack wings = ItemStack.EMPTY;
    private record ReturnPoint(GameType mode, Vec3 position, float yaw, float pitch) {}
    private ReturnPoint refugeeReturn;

    public CockroachRoleData(RoleDataContext context) { super(context); }

    @Override
    public void init() {
        if (!(player instanceof ServerPlayer sp)) return;
        growth = new CockroachGrowth(SREGameWorldComponent.KEY.get(sp.level()).getPlayerCount());
        applySize(sp);
        mapJump.enable(sp);
        if (sp.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) {
            wings = Items.ELYTRA.getDefaultInstance();
            sp.setItemSlot(EquipmentSlot.CHEST, wings);
        } else if (!sp.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            sp.addItem(Items.ELYTRA.getDefaultInstance());
        }
    }

    @Override
    public void clear() {
        if (!(player instanceof ServerPlayer sp)) return;
        pounce.clear(sp);
        refugeeReturn = null;
        mapJump.restore(sp);
        egg.clear();
        SouthernCockroachVisualState.setRoleEnabled(sp, false);
        var scale = sp.getAttribute(Attributes.SCALE);
        if (scale != null) scale.removeModifier(SCALE_ID);
        if (!wings.isEmpty() && sp.getItemBySlot(EquipmentSlot.CHEST) == wings) {
            sp.stopFallFlying();
            sp.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        }
    }

    /** 仅记录因亡命徒临时离场的存活玩家，不把死亡旁观者当成待回归玩家。 */
    public void suspendForRefugee(ServerPlayer sp) {
        if (sp.isSpectator() || !sp.isAlive() || !GameUtils.isPlayerAliveAndSurvival(sp)) return;
        pounce.clear(sp);
        if (refugeeReturn == null) {
            refugeeReturn = new ReturnPoint(sp.gameMode.getGameModeForPlayer(), sp.position(), sp.getYRot(), sp.getXRot());
        }
        sp.closeContainer();
        sp.stopUsingItem();
        sp.stopRiding();
        sp.stopFallFlying();
        sp.setCamera(sp);
        sp.setGameMode(GameType.SPECTATOR);
        TrainVoicePlugin.resetPlayer(sp.getUUID());
    }

    private void resumeAfterRefugee(ServerPlayer sp) {
        ReturnPoint saved = refugeeReturn;
        refugeeReturn = null;
        // 正常回溯已恢复模式和位置；仅为仍在旁观的临时离场者兜底。
        if (sp.isSpectator() && sp.isAlive()) {
            sp.setCamera(sp);
            sp.setDeltaMovement(Vec3.ZERO);
            sp.fallDistance = 0;
            Vec3 pos = saved.position();
            sp.connection.teleport(pos.x, pos.y, pos.z, saved.yaw(), saved.pitch());
            sp.setGameMode(saved.mode());
            TrainVoicePlugin.resetPlayer(sp.getUUID());
        }
        applySize(sp);
        sync();
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        if (SREGameWorldComponent.KEY.get(sp.level()).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            pounce.clear(sp);
            return;
        }
        var refugee = RefugeeComponent.KEY.get(sp.level());
        if (refugee.isAnyRevivals || refugee.isPendingRestore) {
            suspendForRefugee(sp);
            return;
        }
        if (refugeeReturn != null) resumeAfterRefugee(sp);
        egg.tick(sp, this);
        if (sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            pounce.clear(sp);
            return;
        }
        mapJump.enable(sp);
        pounce.tick(sp, this);
    }

    public boolean canScare() { return CockroachGrowth.canScare(sizeSteps); }
    public boolean sharesWin(boolean alive, boolean hasWinner) {
        return CockroachGrowth.sharesWin(sizeSteps, alive, hasWinner);
    }

    public boolean crawling() { return crawling; }
    public int remainingSeconds() { return remainingSeconds; }
    public void setCrawling(boolean active) {
        if (crawling == active) return;
        crawling = active;
        sync();
    }

    public void addGrowthCoin(ServerPlayer sp) {
        if (!growth.collectCoin()) return;
        applySize(sp);
        sp.displayClientMessage(Component.translatable("message.noellesroles.cockroach.growth",
                String.format(Locale.ROOT, "%.2f", sizeSteps / 100.0)), true);
        sync();
    }

    public void resetGrowth(ServerPlayer sp) {
        growth.reset();
        applySize(sp);
        sync();
    }

    /**
     * 领袖招募加成：体型翻倍。
     *
     * <p>完全复用蟑螂自身的体型路线：把 {@link CockroachGrowth} 里已统计的金币数折算出的体型步数翻倍，
     * 再走 {@link #applySize(ServerPlayer)} 刷新 {@link #SCALE_ID} 属性修饰符，
     * 服务端与客户端（{@code CockroachScaleMixin}）拿到的体型依旧一致。</p>
     */
    public void doubleSizeByLeader(ServerPlayer sp) {
        if (growth == null) {
            return;
        }
        growth.doubleSize();
        applySize(sp);
        sync();
    }

    private void applySize(ServerPlayer sp) {
        sizeSteps = growth.sizeSteps();
        var scale = sp.getAttribute(Attributes.SCALE);
        if (scale == null) return;
        scale.removeModifier(SCALE_ID);
        scale.addTransientModifier(new AttributeModifier(SCALE_ID, sizeSteps / 100.0 - 1,
                AttributeModifier.Operation.ADD_VALUE));
        SouthernCockroachVisualState.setRoleEnabled(sp, true);
        sp.refreshDimensions();
    }

    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("sizeSteps", sizeSteps);
        tag.putBoolean("crawling", crawling);
        tag.putInt("remainingSeconds", crawling ? pounce.remainingSeconds() : 0);
    }

    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (!ctx.isClientSide()) return;
        sizeSteps = Math.max(1, tag.getInt("sizeSteps"));
        crawling = tag.getBoolean("crawling");
        remainingSeconds = tag.getInt("remainingSeconds");
    }
}
