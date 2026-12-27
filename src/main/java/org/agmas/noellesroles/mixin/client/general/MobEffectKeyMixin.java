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

package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.SRE;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.client.MirrorReunionSceneManager;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyMapping.class)
public abstract class MobEffectKeyMixin {
    @Shadow
    public abstract boolean same(KeyMapping other);

    @Unique
    private boolean shouldSuppressKey() {
        final var instance = Minecraft.getInstance();
        if (instance != null && instance.player != null
                && org.agmas.noellesroles.client.dream.TrueDreamClient.isImmersed()) {
            final var options = instance.options;
            if (this.same(options.keyDrop)
                    || this.same(options.keySwapOffhand) || this.same(options.keyPickItem)
                    || this.same(options.keyInventory) || this.same(options.keyTogglePerspective)
                    || this.same(NoellesrolesClient.abilityBind)) {
                return true;
            }
            for (KeyMapping hotbar : options.keyHotbarSlots) {
                if (this.same(hotbar)) {
                    return true;
                }
            }
        }
        if (SRE.isLobby)
            return false;
        if (instance == null)
            return false;
        final LocalPlayer player = instance.player;
        if (player == null)
            return false;
        // 伪人复用技能键申请短暂手控；必须越过自身持续刷新的技能禁用效果。
        if (this.same(NoellesrolesClient.abilityBind)
                && org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.isReplaced(player)) {
            return false;
        }
        final var options = instance.options;
        if (org.agmas.noellesroles.game.modes.breach.client.SmokeAim.active()
                && (this.same(options.keyUp) || this.same(options.keyDown) || this.same(options.keyLeft)
                || this.same(options.keyRight) || this.same(options.keySprint) || this.same(options.keyJump)
                || this.same(options.keyShift) || this.same(options.keyAttack) || this.same(options.keyUse)
                || this.same(options.keyTogglePerspective))) return true;
        if (MirrorReunionSceneManager.INSTANCE.blocksPlayerControl()
                || org.agmas.noellesroles.client.CommandBlockFinaleClient.blocksPlayerControl()) {
            if (this.same(options.keyJump) || this.same(options.keyLeft) || this.same(options.keyRight)
                    || this.same(options.keyUp) || this.same(options.keyShift) || this.same(options.keyDown)
                    || this.same(options.keySprint) || this.same(options.keyInventory)) {
                return true;
            }
        }
        if (player.isCreative())
            return false;
        if (player.isSpectator()) {
            if (this.same(options.keySwapOffhand)) {
                return true;
            }
        }
        if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.OTHERWORLD_AURA)
                || player.hasEffect(ModEffects.TAROT_ASSEMBLY)
                || player.hasEffect(ModEffects.GHOST_CURSE)) {
            if (this.same(NoellesrolesClient.abilityBind)) {
                return true;
            }
        }
        if (player.hasEffect(ModEffects.MOVE_BANED) || player.hasEffect(ModEffects.GHOST_CURSE)) {
            if (this.same(options.keyJump) || this.same(options.keyLeft) || this.same(options.keyRight)
                    || this.same(options.keyUp) || this.same(options.keyShift) || this.same(options.keyDown))
                return true;
        }
        if (player.hasEffect(ModEffects.MOVEMENT_KEY_BLOCK)) {
            if (this.same(options.keyLeft) || this.same(options.keyRight)
                    || this.same(options.keyUp) || this.same(options.keyDown))
                return true;
        }
        // 禁止跳跃：只静默跳跃键，其它移动照常。
        if (player.hasEffect(ModEffects.NO_JUMP) && this.same(options.keyJump)) {
            return true;
        }

        if (player.hasEffect(ModEffects.TAROT_ASSEMBLY) || player.hasEffect(ModEffects.INVENTORY_BANED)) {
            if (this.same(options.keyInventory))
                return true;
            if (player.hasEffect(ModEffects.INVENTORY_BANED)) {
                for (KeyMapping hotbar : options.keyHotbarSlots) {
                    if (this.same(hotbar))
                        return true;
                }
                if (this.same(options.keySwapOffhand) || this.same(options.keyPickItem))
                    return true;
            }
        }
        if ((player.hasEffect(ModEffects.TURN_BANED) || player.hasEffect(ModEffects.THIRD_PERSON))
                && this.same(options.keyTogglePerspective))
            return true;
        // 交互封印：交互键（右键使用 / 方块交互）整体静默，不受里世界标记的方块交互放行影响。
        if (player.hasEffect(ModEffects.INTERACT_BANED) && this.same(options.keyUse)) {
            return true;
        }
        // 左键封印：攻击键（左键）静默。
        if (player.hasEffect(ModEffects.ATTACK_BANED) && this.same(options.keyAttack)) {
            return true;
        }
        if (player.hasEffect(ModEffects.USED_BANED) || player.hasEffect(ModEffects.GHOST_CURSE)
                || player.hasEffect(ModEffects.TAROT_ASSEMBLY)
                || org.agmas.noellesroles.content.effects.StatusAilmentHandler.isIntellectLocked(player)) {
            if (this.same(options.keyAttack) || this.same(options.keyDrop))
                return true;
            if (this.same(options.keyUse)) {
                // 里世界（怀旧者）/ 维度（冤魂）：仅准星指向方块时放行右键（按按钮、用钥匙开门等），
                // 指向空气/实体时仍抑制使用物品（开枪、消耗品等）。显形时 USED_BANED 已被清除，不会进入此分支。
                if (isLookingAtBlock(instance)
                        && (player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)
                            || player.hasEffect(ModEffects.WRAITH_DIMENSION))) {
                    return false;
                }
                return true;
            }
        }
        return false;
    }

    @Unique
    private boolean isLookingAtBlock(Minecraft instance) {
        final HitResult hit = instance.hitResult;
        return hit != null && hit.getType() == HitResult.Type.BLOCK;
    }

    @ModifyReturnValue(method = "consumeClick", at = @At("RETURN"))
    private boolean noe$restrainWasPressedKeys(boolean original) {
        // USED_BANED 会先吞掉点击；只交给梦境，不向其他物品或技能放行。
        if (original && org.agmas.noellesroles.client.dream.TrueDreamClient.isImmersed()) {
            Minecraft mc = Minecraft.getInstance();
            if ((Object) this == mc.options.keyUse || (Object) this == mc.options.keyAttack) {
                if (mc.screen == null) {
                    org.agmas.noellesroles.client.dream.TrueDreamClient.onLocalInteract((Object) this == mc.options.keyUse);
                }
                return false;
            }
        }
        return original && !this.shouldSuppressKey();
    }

    @ModifyReturnValue(method = "isDown", at = @At("RETURN"))
    private boolean noe$restrainIsPressedKeys(boolean original) {
        return original && !this.shouldSuppressKey();
    }

    @ModifyReturnValue(method = "matches", at = @At("RETURN"))
    private boolean noe$restrainMatchesKey(boolean original) {
        return original && !this.shouldSuppressKey();
    }
}
