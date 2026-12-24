/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.component;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.modes.funny.SREDarkRoleGameMode;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.UUID;

public class DefibrillatorComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    private final Player player;
    public long protectionExpiry = 0;
    public boolean isDead = false;
    public long resurrectionTime = 0;
    public UUID corpseEntityId = null;
    public Vec3 deathPos = null;
    public boolean defibrillatorMark = false;
    public static ComponentKey<DefibrillatorComponent> KEY = ModComponents.DEFIBRILLATOR;

    public DefibrillatorComponent(Player player) {
        this.player = player;
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    public void setProtection(long durationTicks) {
        this.protectionExpiry = SRE.getTicksFromGameStart() + durationTicks;
        ModComponents.DEFIBRILLATOR.sync(player);
    }

    public boolean hasProtection() {
        return SRE.getTicksFromGameStart() < protectionExpiry;
    }

    public void triggerDeath(long resurrectionDelayTicks, UUID corpseId, Vec3 pos) {
        // 宿傩这类自身待复活的职业优先走自身复活：起搏器保护不排定会抢跑的复活。
        if (player instanceof ServerPlayer selfReviving
                && org.agmas.noellesroles.game.roles.shinjuku.ShinjukuDuel.awaitingSelfRevival(selfReviving)) {
            return;
        }
        this.protectionExpiry = 0;
        this.defibrillatorMark = false;
        this.isDead = true;
        this.resurrectionTime = SRE.getTicksFromGameStart() + resurrectionDelayTicks;
        this.corpseEntityId = corpseId;
        this.deathPos = pos;
        if (player instanceof ServerPlayer sp) {
            DeathPenaltyComponent.KEY.get(sp).setPenaltyWithPositionLimit(-1, pos, true);
            // 该玩家即将被复活：若尸体已生成，标记为不可交互，
            // 防止复活完成前被亡灵法师 / 骸骨之书 / 殡仪员等其它途径交互
            PlayerBodyEntity body = findPlayerBodyEntity(sp);
            if (body != null) {
                body.setNonInteractable(true);
            }
        }
        ModComponents.DEFIBRILLATOR.sync(player);
    }

    public static PlayerBodyEntity findPlayerBodyEntity(ServerPlayer serverPlayer) {
        // 寻找尸体
        if (serverPlayer.serverLevel() instanceof ServerLevel slevel) {
            var entities = slevel.getAllEntities();
            for (var bentity : entities) {
                if (bentity instanceof PlayerBodyEntity body
                        && !org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(body)) {
                    // 尸体可能没有 Player UUID（例如被吞食后残留的无主尸体），
                    // 用非空的一方调用 equals，避免空指针并把无主尸体跳过。
                    if (serverPlayer.getUUID().equals(body.getPlayerUuid())) {
                        return body;
                    }
                }
            }
        }
        return null;
    }

    @Override
    public void init() {
        this.protectionExpiry = 0;
        this.isDead = false;
        this.resurrectionTime = 0;
        this.corpseEntityId = null;
        this.deathPos = null;
        this.defibrillatorMark = false;
        this.player.removeEffect(ModEffects.MOVE_BANED);
        this.player.removeEffect(ModEffects.USED_BANED);
        ModComponents.DEFIBRILLATOR.sync(player);
    }

    @Override
    public void clear() {
        this.init();
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.protectionExpiry = tag.getLong("protectionExpiry");
        this.isDead = tag.getBoolean("isDead");
        this.resurrectionTime = tag.getLong("resurrectionTime");
        this.defibrillatorMark = tag.getBoolean("defibrillatorMark");
        if (tag.hasUUID("corpseEntityId")) {
            this.corpseEntityId = tag.getUUID("corpseEntityId");
        }
        if (tag.contains("deathX")) {
            this.deathPos = new Vec3(tag.getDouble("deathX"), tag.getDouble("deathY"), tag.getDouble("deathZ"));
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putLong("protectionExpiry", this.protectionExpiry);
        tag.putBoolean("isDead", this.isDead);
        tag.putLong("resurrectionTime", this.resurrectionTime);
        tag.putBoolean("defibrillatorMark", this.defibrillatorMark);
        if (this.corpseEntityId != null) {
            tag.putUUID("corpseEntityId", this.corpseEntityId);
        }
        if (this.deathPos != null) {
            tag.putDouble("deathX", this.deathPos.x);
            tag.putDouble("deathY", this.deathPos.y);
            tag.putDouble("deathZ", this.deathPos.z);
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void serverTick() {
        if (!SREGameWorldComponent.KEY.get(this.player.level()).isRunning())
            return;
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        if (this.isDead && player.isSpectator()
                && SRE.getTicksFromGameStart() >= this.resurrectionTime) {
            if (org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems.isFinalDeath(player)) {
                this.init();
                return;
            }
            if (org.agmas.noellesroles.game.roles.innocence.decree.DecreeService.blocksRevival(player)) return;
            // 其它复活否决（如新宿决战宿傩自身复活倒计时）：本次起搏器复活作废，不抢跑。
            if (!io.wifi.starrailexpress.event.GameUtilityEvents.ALLOW_REVIVE.invoker().allow(serverPlayer, null)) {
                this.init();
                return;
            }
            // 复活逻辑
            DeathPenaltyComponent.KEY.get(serverPlayer).init();

            if (this.deathPos != null) {
                serverPlayer.teleportTo(this.deathPos.x, this.deathPos.y, this.deathPos.z);
            }
            serverPlayer.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);

            player.setHealth(player.getMaxHealth());

            var bd = findPlayerBodyEntity(serverPlayer);
            if (bd != null)
                bd.discard();

            TrainVoicePlugin.resetPlayer(player.getUUID());
            this.init();
            SREDarkRoleGameMode.clearFollowVictory(serverPlayer);
            SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), null);

            player.updateFluidOnEyes();
            player.updateInWaterStateAndDoFluidPushing();
            
            player.addEffect(ModEffects.of(ModEffects.SAFE_TIME, 10, 1, false, false, true));
            player.displayClientMessage(Component.translatable("message.noellesroles.defibrillator.revived"),
                    true);

        }

    }

    @Override
    public void clientTick() {
        if (!SREGameWorldComponent.KEY.get(this.player.level()).isRunning())
            return;
        if (this.isDead && player.isSpectator()) {
            if (player.level().getGameTime() % 20 == 0) {
                player.displayClientMessage(Component.translatable("message.noellesroles.doctor.about_to_revive",
                        (this.resurrectionTime - SRE.getTicksFromGameStart()) / 20), true);
            }
        }
    }

    public boolean isReviving() {
        return this.resurrectionTime > 0;
    }
}
