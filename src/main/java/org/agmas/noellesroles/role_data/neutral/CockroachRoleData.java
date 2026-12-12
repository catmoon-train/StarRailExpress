package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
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
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.api.visual.SouthernCockroachVisualState;
import org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachEgg;
import org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachGrowth;
import org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachPounce;

import java.util.Locale;

/** 体型由服务端累计吸金决定，公开缩放随原版属性同步，卵只保留在服务端。 */
public final class CockroachRoleData extends SimpleRoleData {
    public static final ResourceLocation SCALE_ID = Noellesroles.id("southern_cockroach_size");
    public final CockroachEgg egg = new CockroachEgg();
    public final CockroachPounce pounce = new CockroachPounce();
    private CockroachGrowth growth;
    private int sizeSteps = 1;
    private boolean crawling;
    private ItemStack wings = ItemStack.EMPTY;

    public CockroachRoleData(RoleDataContext context) { super(context); }

    @Override
    public void init() {
        if (!(player instanceof ServerPlayer sp)) return;
        growth = new CockroachGrowth(SREGameWorldComponent.KEY.get(sp.level()).getPlayerCount());
        applySize(sp);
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
        egg.clear();
        SouthernCockroachVisualState.setRoleEnabled(sp, false);
        var scale = sp.getAttribute(Attributes.SCALE);
        if (scale != null) scale.removeModifier(SCALE_ID);
        if (!wings.isEmpty() && sp.getItemBySlot(EquipmentSlot.CHEST) == wings) {
            sp.stopFallFlying();
            sp.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        }
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        if (SREGameWorldComponent.KEY.get(sp.level()).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
        egg.tick(sp, this);
        if (sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            pounce.clear(sp);
            return;
        }
        pounce.tick(sp, this);
    }

    public boolean canScare() { return CockroachGrowth.canScare(sizeSteps); }
    public boolean sharesWin(boolean alive, boolean hasWinner) {
        return CockroachGrowth.sharesWin(sizeSteps, alive, hasWinner);
    }

    public boolean crawling() { return crawling; }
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
    }

    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (!ctx.isClientSide()) return;
        sizeSteps = Math.max(1, tag.getInt("sizeSteps"));
        crawling = tag.getBoolean("crawling");
    }
}
