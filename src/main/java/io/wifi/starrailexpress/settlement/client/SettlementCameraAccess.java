package io.wifi.starrailexpress.settlement.client;

import io.wifi.starrailexpress.mixin.client.settlement.SettlementCameraMixin;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;

/**
 * 结算镜头对 {@link Camera} 的最小写入口。
 *
 * <p>原版 {@code Camera#setup} 的 {@code level}/{@code entity} 等字段是私有的，
 * 本模组的 access widener 没有放开它们，所以由 {@link SettlementCameraMixin} 实现这两个方法。
 * 用接口而不是直接放宽字段，是为了让「谁能改相机」只有结算一个入口。
 */
public interface SettlementCameraAccess {

    /**
     * 把相机交还给指定视角实体与世界，并清掉托管（detached）标记。
     *
     * <p>调用之后原版 {@code Camera#setup} 会照常每帧计算位置和朝向，
     * 不再需要结算侧做任何覆盖。
     */
    void surrenderTo(BlockGetter level, Entity view);

    /** 标记相机已初始化，避免交还首帧仍被当成「未初始化」。 */
    void markSettled();
}
