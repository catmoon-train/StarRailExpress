package io.wifi.starrailexpress.jiangnan;

import dev.doctor4t.ratatouille.util.registrar.EntityTypeRegistrar;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.jiangnan.entity.WupengBoatEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public interface JiangnanEntities {
    EntityTypeRegistrar ENTITIES = new EntityTypeRegistrar(SRE.MOD_ID);

    EntityType<WupengBoatEntity> WUPENG_BOAT = ENTITIES.create("wupeng_boat",
            EntityType.Builder.of(WupengBoatEntity::new, MobCategory.MISC)
                    .sized(2.1f, 1.35f)
                    .clientTrackingRange(128)
                    .updateInterval(2)
                    .fireImmune());

    static void initialize() {
        ENTITIES.registerEntries();
    }
}
