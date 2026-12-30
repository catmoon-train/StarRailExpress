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

package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.client.hud.NianBeastHud;
import io.wifi.starrailexpress.client.render.hud.stamina.StaminaDefaultRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.StaminaMCStyleRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.StaminaOldRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.StaminaSplitStyleRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.HotbarCooldownRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.RedScreenRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.StaminaProvider;
import io.wifi.starrailexpress.util.ProgressProvider;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class StaminaRenderer {
	public static SREClientConfig CLIENT_CONFIG = SREClientConfig.instance();
	// 默认的体力条提供者
	public static final StaminaProvider staminaProvider = new StaminaProvider();

	/**
	 * 本帧是否会画出体力 / 蓄力条。
	 *
	 * <p>
	 * 排版（{@link io.wifi.starrailexpress.client.hud.TrainBottomHudLayout}）需要先知道
	 * 有没有体力条，才能决定地图状态条（污染值等）要不要让到上面一格。
	 * 这里只做与 {@link #renderHud} 相同的廉价判断，不参与任何渲染。
	 */
	public static boolean willRenderBar(@Nullable LocalPlayer player) {
		if (player == null || staminaProvider == null || player.isSpectator()) {
			return false;
		}
		if (CLIENT_CONFIG == null) {
			CLIENT_CONFIG = SREClientConfig.instance();
		}
		if (CLIENT_CONFIG != null && CLIENT_CONFIG.staminaStyle == SREClientConfig.StaminaStyle.NONE) {
			return false;
		}
		if (ChargeableItemRegistry.isChargeableStack(player.getMainHandItem())) {
			return ChargeableItemRegistry.getChargeInfo(player.getMainHandItem(), player) != null;
		}
		float maxStamina = staminaProvider.getMaxStamina(player);
		return maxStamina > 0 && maxStamina < Integer.MAX_VALUE;
	}
	public static void renderHud(@NotNull LocalPlayer player, @NotNull GuiGraphics context, float delta) {
		if (staminaProvider == null)
			return;

		// 渲染屏幕边缘红色效果
		RedScreenRenderer.renderScreenRedEffect(context, delta);

		// 年兽技能签已显示冷却；氧气、体力和受伤效果仍沿用原有渲染。
		if (!NianBeastHud.beastActive()) {
			if (CLIENT_CONFIG.showHotbarCooldown) {
				HotbarCooldownRenderer.render(context, delta);
			}
			if (CLIENT_CONFIG.showMainhandCooldown) {
				HotbarCooldownRenderer.renderMainHandCooldown(context, player, delta);
			}
		}
		// 氧气值渲染（水下）
		if (CLIENT_CONFIG.showMainhandCooldown) {
			StatusHudRenderer.renderOxygen(context, player, delta);
		}

		if (player.isSpectator()){
			// 避免和职业信息渲染冲突
			return;
		}
		ProgressProvider stamina = null;
		ProgressProvider itemCharge = null;
		final var mainHandStack = player.getMainHandItem();
		boolean isChargingWeapon = false;
		// 检查是否是蓄力物品
		if (ChargeableItemRegistry.isChargeableStack(mainHandStack)) {
			ChargeableItemRegistry.ChargeInfo chargeInfo = ChargeableItemRegistry.getChargeInfo(mainHandStack, player);
			if (chargeInfo != null) {
				isChargingWeapon = true;
				itemCharge = ProgressProvider.of(chargeInfo.chargePercentage);
				if (chargeInfo.chargePercentage >= 1.0f) {
					ChargeableItemRegistry.onFullyCharged(mainHandStack, player);
				}
			}
		}
		float staminaPercent = 0;
		float maxStamina = staminaProvider.getMaxStamina(player);

		if (maxStamina > 0 && maxStamina < Integer.MAX_VALUE) {
			staminaPercent = staminaProvider.getStaminaPercentage(player);
			stamina = ProgressProvider.of(staminaPercent);
		}
		switch (CLIENT_CONFIG.staminaStyle) {
			case DEFAULT -> StaminaDefaultRenderer.render(player, mainHandStack, context, delta, stamina, itemCharge,
					isChargingWeapon);
			case OLD_STYLE -> StaminaOldRenderer.render(player, mainHandStack, context, delta, stamina, itemCharge,
					isChargingWeapon);
			case SPLIT_STYLE ->
				StaminaSplitStyleRenderer.render(player, mainHandStack, context, delta, stamina, itemCharge,
						isChargingWeapon);
			case MINECRAFT_STYLE ->
				StaminaMCStyleRenderer.render(player, mainHandStack, context, delta, stamina, itemCharge,
						isChargingWeapon);
			default -> {
				/* 不渲染; */
			}
		}

	}

	public static void tick() {
		// 红色效果渲染
		switch (CLIENT_CONFIG.staminaStyle) {
			case DEFAULT:
				// 残月新款：从左到右，不居中
				StaminaDefaultRenderer.tick();
				break;
			case OLD_STYLE:
				// 残月旧款：居中
				StaminaOldRenderer.tick();
				break;
			case MINECRAFT_STYLE:
				StaminaMCStyleRenderer.tick();
				break;
			case SPLIT_STYLE:
				StaminaSplitStyleRenderer.tick();
				break;
			default:
				break;

		}
	}

	public static void triggerScreenEdgeEffect(int color, long durationMs, float intensity) {
		RedScreenRenderer.triggerScreenEdgeEffect(color, durationMs, intensity);
	}

	public static void triggerScreenEdgeEffect(int rgb) {
		RedScreenRenderer.triggerScreenEdgeEffect(rgb);
	}
}