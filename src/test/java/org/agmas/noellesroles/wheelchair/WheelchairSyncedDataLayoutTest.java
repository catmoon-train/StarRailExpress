package org.agmas.noellesroles.wheelchair;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 轮椅实体同步字段编号的回归测试。
 *
 * <p>原版 {@code SynchedEntityData.defineId} 按静态字段声明顺序分配数值编号，网络包只传编号，
 * 服务端与客户端必须拥有完全相同的布局。曾有人在字段列表中间插入新字段，导致其后的编号整体后移，
 * 服务端发出的字段落到客户端同编号的不同类型字段上，连接随即以 “Invalid entity data item type” 断开。
 * 这里锁住既有声明顺序：车体只允许在末尾追加，父类完全不允许变动。</p>
 */
class WheelchairSyncedDataLayoutTest {

    private static final String CHASSIS_PATH = "src/main/java/org/agmas/noellesroles/wheelchair/ModularWheelchairEntity.java";
    private static final String BASE_PATH = "src/main/java/org/agmas/noellesroles/content/entity/WheelchairEntity.java";

    private static List<String> accessorNames(String source, String entityClass) {
        Matcher matcher = Pattern.compile(
                "static\\s+final\\s+EntityDataAccessor<[^\\r\\n]*>\\s+(\\w+)\\s*=\\s*(?:\\r?\\n\\s*)?SynchedEntityData\\.defineId\\(\\s*"
                        + entityClass + "\\.class").matcher(source);
        List<String> names = new ArrayList<>();
        while (matcher.find()) names.add(matcher.group(1));
        return names;
    }

    @Test
    void chassisSyncedFieldOrderOnlyAppends() throws Exception {
        List<String> names = accessorNames(Files.readString(Path.of(CHASSIS_PATH)), "ModularWheelchairEntity");
        List<String> canonical = List.of(
                "BODY_POSE", "GROUNDED_TRACKS", "BODY_SIZE", "CLEARANCE", "DRIVE", "STEERING", "PIVOT",
                "DIFFERENTIAL", "DRIVER_ID", "AXLE_FORWARD", "WHEEL_INERTIA", "DRIVE_FACTORS", "ROTOR_ACTIVE",
                "GRAPPLE_BLOCK", "GRAPPLE_OFFSET", "ROPE_LENGTH", "FRAME", "SEAT_ANCHORS", "VIEW_LOCKS");
        assertTrue(names.size() >= canonical.size(), "同步字段少于基线：" + names);
        assertEquals(canonical, names.subList(0, canonical.size()),
                "轮椅上已有同步字段的顺序被改动；新增同步字段只能追加到末尾，否则已发布客户端会因字段编号错位断开连接");
    }

    @Test
    void baseSyncedFieldLayoutIsFrozen() throws Exception {
        assertEquals(List.of("DATA_STUN_TIME", "VEHICLE_LOCK"),
                accessorNames(Files.readString(Path.of(BASE_PATH)), "WheelchairEntity"),
                "WheelchairEntity 的同步字段是全部轮椅实体的编号基线，新增或重排都会让子类字段整体错位");
    }
}
