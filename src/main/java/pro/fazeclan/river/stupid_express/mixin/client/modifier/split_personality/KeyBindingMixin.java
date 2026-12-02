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

package pro.fazeclan.river.stupid_express.mixin.client.modifier.split_personality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

@Mixin(KeyMapping.class)
public abstract class KeyBindingMixin {
    @Shadow
    public abstract boolean same(KeyMapping other);

    @Unique
    private boolean shouldSuppressKey() {
        if (SRE.isLobby) {
            return false;
        }
        final var instance = Minecraft.getInstance();
        if (instance == null || instance.player == null || instance.level == null) {
            return false;
        }
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            return false;
        }

        final var player = instance.player;
        final var options = instance.options;

        // 情况 1：第一人格正在被第二人格接管控制 -> 屏蔽第一人格的移动与动作按键（保留背包 E 选择界面与切换键）
        if (WorldModifierComponent.KEY.get(player.level()).isModifier(player, SEModifiers.SPLIT_PERSONALITY)) {
            final var spc = SplitPersonalityComponent.KEY.get(player);
            if (spc == null || !spc.isMerged()) {
                return false;
            }
            if (spc.isMainPersonality()) {
                InControlCCA cca = InControlCCA.KEY.maybeGet(player).orElse(null);
                if (spc.isSecondControllingMain() || (cca != null && cca.isControlling)) {
                    return isGameplayActionOrMoveKey(options);
                }
                return false;
            }
            if (spc.isSecondPersonality()) {
                // 控制权在第二人格时：完全放行按键（由远程控制驱动器与 Use/Spectator mixin 接管，取消操作限制）
                if (spc.isSecondControllingMain()) {
                    return false;
                }
                // 仅旁观观察时：屏蔽移动和动作按键，保留背包(E)/聊天/列表/切换键
                return isGameplayActionOrMoveKey(options);
            }
        }
        return false;
    }

    @Unique
    private boolean isGameplayActionOrMoveKey(net.minecraft.client.Options options) {
        if (this.same(options.keySwapOffhand) ||
                this.same(options.keyJump) ||
                this.same(options.keyDrop) ||
                this.same(options.keyUp) ||
                this.same(options.keyRight) ||
                this.same(options.keyLeft) ||
                this.same(options.keyDown) ||
                this.same(options.keyUse) ||
                this.same(options.keyAttack) ||
                this.same(options.keyShift) ||
                this.same(options.keySprint) ||
                this.same(options.keyAdvancements)) {
            return true;
        }
        for (KeyMapping hotbarKey : options.keyHotbarSlots) {
            if (this.same(hotbarKey)) {
                return true;
            }
        }
        return false;
    }

    @ModifyReturnValue(method = "consumeClick", at = @At("RETURN"))
    private boolean noe$restrainWasPressedKeys(boolean original) {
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
