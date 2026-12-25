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

package io.wifi.starrailexpress.api.replay.board;

import com.mojang.math.Transformation;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

import java.util.*;

public final class ReplayBoardService {
    /** 回放屏幕一次最多纳入的内容行数（让视口能滚过完整时间线）。 */
    private static final int SCREEN_MAX_REPLAY_LINES = 500;
    /** 开始向下滚动前的停顿 tick 数（先让玩家看到开头）。 */
    private static final int INITIAL_HOLD_TICKS = 20;
    /** 滚到底部后保持静止的 tick 数，随后自动清除全部文本展示实体。 */
    private static final int FINISH_HOLD_TICKS = 60;
    /** 每 tick 视口向下移动的行数（约每行 1 秒，便于阅读）。 */
    private static final double SCROLL_SPEED_ROWS_PER_TICK = 0.05D;
    /** 区块尚未加载时等待的最大 tick 数（10 分钟），超时自动放弃避免长期挂起。 */
    private static final int MAX_WAITING_TICKS = 20 * 60 * 10;
    private static final float DISPLAY_VIEW_RANGE = 0.6F;
    private static final double TEXT_OFFSET = 0.58D;
    private static final String NAME_PREFIX = "SRE Replay Screen:";
    private static final String LEGACY_NAME_PREFIX = "SRE Replay Screen: ";
    private static final String REPLAY_ENTITY_TAG = "sre_replay_screen";
    private static final String REPLAY_SCREEN_TAG_PREFIX = "sre_replay_screen:";
    private static final Map<String, ScrollAnimation> ACTIVE_ANIMATIONS = new HashMap<>();

    private ReplayBoardService() {
    }

    public static ReplayBoardSavedData.ReplayScreenEntry createScreen(ServerLevel level, String id, BlockPos origin,
            int width, int height, Direction direction) {
        ReplayBoardSavedData data = ReplayBoardSavedData.get(level);
        data.getScreen(id).ifPresent(previous -> {
            ServerLevel prevLevel = level.getServer().getLevel(previous.dimension());
            if (prevLevel != null) {
                clearTextDisplay(prevLevel, previous);
            }
        });
        Direction horizontal = normalize(direction);
        ReplayBoardSavedData.ReplayScreenEntry entry = new ReplayBoardSavedData.ReplayScreenEntry(id,
                level.dimension(), origin.immutable(), width, height, horizontal, null);
        buildBackground(level, entry);
        data.putScreen(entry, false);
        return entry;
    }

    public static boolean removeScreen(ServerLevel level, String id) {
        ReplayBoardSavedData data = ReplayBoardSavedData.get(level);
        Optional<ReplayBoardSavedData.ReplayScreenEntry> removed = data.removeScreen(id);
        removed.ifPresent(entry -> {
            ServerLevel screenLevel = level.getServer().getLevel(entry.dimension());
            if (screenLevel != null) {
                clearTextDisplay(screenLevel, entry);
            }
        });
        return removed.isPresent();
    }

    public static boolean showDefault(ServerLevel currentLevel, GameReplayManager manager) {
        ReplayBoardSavedData data = ReplayBoardSavedData.get(currentLevel);
        return data.getDefaultScreen().map(entry -> show(currentLevel, entry, manager)).orElse(false);
    }

    public static boolean show(ServerLevel currentLevel, String id, GameReplayManager manager) {
        ReplayBoardSavedData data = ReplayBoardSavedData.get(currentLevel);
        return data.getScreen(id).map(entry -> show(currentLevel, entry, manager)).orElse(false);
    }

    public static boolean show(ServerLevel currentLevel, ReplayBoardSavedData.ReplayScreenEntry entry,
            GameReplayManager manager) {
        ServerLevel level = currentLevel.getServer().getLevel(entry.dimension());
        if (level == null) {
            return false;
        }
        ReplayBoardSavedData.get(currentLevel).getScreen(entry.id()).ifPresent(existing -> {
            if (!existing.dimension().equals(entry.dimension()) || !existing.origin().equals(entry.origin())) {
                ServerLevel existingLevel = currentLevel.getServer().getLevel(existing.dimension());
                if (existingLevel != null) {
                    clearTextDisplay(existingLevel, existing);
                }
            }
        });
        buildBackground(level, entry);
        clearTextDisplay(level, entry);
        // 取完整时间线（不再按屏高截断），让视口能从头滚到尾
        List<Component> lines = manager.generateScreenReplayLines(SCREEN_MAX_REPLAY_LINES);
        ScrollAnimation animation = new ScrollAnimation(entry, lines);
        ACTIVE_ANIMATIONS.put(animationKey(level, entry.id()), animation);
        if (isScreenEntityTicking(level, entry)) {
            animation.tick(level);
        }
        return true;
    }

    public static int clearScreen(ServerLevel currentLevel, String id) {
        ReplayBoardSavedData data = ReplayBoardSavedData.get(currentLevel);
        Optional<ReplayBoardSavedData.ReplayScreenEntry> found = data.getScreen(id);
        if (found.isEmpty()) {
            return 0;
        }
        ReplayBoardSavedData.ReplayScreenEntry entry = found.get();
        ServerLevel screenLevel = currentLevel.getServer().getLevel(entry.dimension());
        if (screenLevel == null) {
            return 0;
        }
        return clearTextDisplay(screenLevel, entry);
    }

    public static int purgeAllLegacyDisplays(ServerLevel level) {
        int removed = 0;
        for (ReplayBoardSavedData.ReplayScreenEntry entry : ReplayBoardSavedData.get(level).screens().values()) {
            ServerLevel target = level.getServer().getLevel(entry.dimension());
            if (target != null) {
                removed += clearTextDisplay(target, entry);
            }
        }
        List<Display.TextDisplay> legacy = new ArrayList<>();
        for (ServerLevel target : level.getServer().getAllLevels()) {
            target.getAllEntities().forEach(entity -> {
                if (entity instanceof Display.TextDisplay td && isReplayDisplayEntity(td)) {
                    legacy.add(td);
                }
            });
        }
        for (Display.TextDisplay td : legacy) {
            if (!td.isRemoved()) {
                td.discard();
                removed++;
            }
        }
        return removed;
    }

    public static void onEntityLoad(Entity entity, ServerLevel level) {
        // 旧存档区块内历史残留并写盘的 TextDisplay 加载时立即清理，避免 2000+ 堆叠实体重现
        if (!(entity instanceof Display.TextDisplay) || entity instanceof ReplayTextDisplay) {
            return;
        }
        if (isReplayDisplayEntity(entity)) {
            entity.discard();
        }
    }

    public static void reset() {
        for (ScrollAnimation animation : ACTIVE_ANIMATIONS.values()) {
            animation.discardAll();
        }
        ACTIVE_ANIMATIONS.clear();
    }

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<String, ScrollAnimation>> iterator = ACTIVE_ANIMATIONS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, ScrollAnimation> entry = iterator.next();
            ScrollAnimation anim = entry.getValue();
            ServerLevel level = server.getLevel(anim.screen.dimension());
            if (level == null) {
                anim.discardAll();
                iterator.remove();
                continue;
            }
            if (anim.isDone()) {
                // 滚动结束（或异常中止）后统一清除全部临时文本展示实体，防止手动放置的回放屏积攒残留
                anim.discardAll();
                clearScreenEntitiesInBounds(level, anim.screen);
                ReplayBoardSavedData.get(level).updateLastTextDisplay(anim.screen.id(), null);
                iterator.remove();
                continue;
            }
            anim.tick(level);
        }
    }

    public static void buildBackground(ServerLevel level, ReplayBoardSavedData.ReplayScreenEntry entry) {
        // BlockPos origin = entry.origin();
//        for (int w = 0; w < entry.width(); w++) {
//            for (int h = 0; h < entry.height(); h++) {
//                BlockPos pos = backgroundPos(origin, entry.direction(), w, h);
//                level.setBlock(pos, Blocks.BLACK_WOOL.defaultBlockState(), Block.UPDATE_ALL);
//            }
//        }
    }

    public static BlockPos backgroundPos(BlockPos origin, Direction direction, int widthOffset, int heightOffset) {
        if (direction.getAxis() == Direction.Axis.Z) {
            return origin.offset(widthOffset, heightOffset, 0);
        }
        return origin.offset(0, heightOffset, widthOffset);
    }

    private static int clearTextDisplay(ServerLevel level, ReplayBoardSavedData.ReplayScreenEntry entry) {
        int removed = 0;
        String key = animationKey(level, entry.id());
        ScrollAnimation activeAnim = ACTIVE_ANIMATIONS.remove(key);
        if (activeAnim != null) {
            removed += activeAnim.discardAll();
        }
        UUID entityId = entry.lastTextDisplay();
        if (entityId != null) {
            Entity entity = level.getEntity(entityId);
            if (entity != null && !entity.isRemoved()) {
                entity.discard();
                removed++;
            }
        }
        removed += clearScreenEntitiesInBounds(level, entry);
        ReplayBoardSavedData.get(level).updateLastTextDisplay(entry.id(), null);
        return removed;
    }

    private static int clearScreenEntitiesInBounds(ServerLevel level, ReplayBoardSavedData.ReplayScreenEntry entry) {
        AABB screenBounds = textCleanupBounds(entry);
        if (!hasLoadedChunkInBounds(level, screenBounds)) {
            return 0;
        }
        int removed = 0;
        String screenName = displayName(entry.id());
        String legacyScreenName = legacyDisplayName(entry.id());
        String screenTag = REPLAY_SCREEN_TAG_PREFIX + entry.id();
        List<Display.TextDisplay> oldDisplays = level.getEntitiesOfClass(Display.TextDisplay.class, screenBounds);
        for (Display.TextDisplay td : oldDisplays) {
            if (td.isRemoved()) {
                continue;
            }
            String customName = td.getCustomName() == null ? "" : td.getCustomName().getString();
            if (td instanceof ReplayTextDisplay
                    || td.getTags().contains(REPLAY_ENTITY_TAG)
                    || td.getTags().contains(screenTag)
                    || screenName.equals(customName)
                    || legacyScreenName.equals(customName)
                    || customName.startsWith(NAME_PREFIX)) {
                td.discard();
                removed++;
            }
        }
        return removed;
    }

    private static boolean hasLoadedChunkInBounds(ServerLevel level, AABB bounds) {
        int minChunkX = SectionPos.blockToSectionCoord(Mth.floor(bounds.minX));
        int maxChunkX = SectionPos.blockToSectionCoord(Mth.floor(bounds.maxX));
        int minChunkZ = SectionPos.blockToSectionCoord(Mth.floor(bounds.minZ));
        int maxChunkZ = SectionPos.blockToSectionCoord(Mth.floor(bounds.maxZ));
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (level.areEntitiesLoaded(ChunkPos.asLong(cx, cz))) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean isReplayDisplayEntity(Entity entity) {
        if (!(entity instanceof Display.TextDisplay)) {
            return false;
        }
        if (entity.getTags().contains(REPLAY_ENTITY_TAG)) {
            return true;
        }
        for (String tag : entity.getTags()) {
            if (tag.startsWith(REPLAY_SCREEN_TAG_PREFIX)) {
                return true;
            }
        }
        Component customName = entity.getCustomName();
        return customName != null && customName.getString().startsWith(NAME_PREFIX);
    }

    public static BlockPos screenCenterPos(ReplayBoardSavedData.ReplayScreenEntry entry) {
        BlockPos origin = entry.origin();
        int halfW = entry.width() / 2;
        int halfH = entry.height() / 2;
        if (normalize(entry.direction()).getAxis() == Direction.Axis.Z) {
            return origin.offset(halfW, halfH, 0);
        }
        return origin.offset(0, halfH, halfW);
    }

    private static boolean isScreenEntityTicking(ServerLevel level, ReplayBoardSavedData.ReplayScreenEntry entry) {
        BlockPos center = screenCenterPos(entry);
        return level.areEntitiesLoaded(ChunkPos.asLong(center)) && level.isPositionEntityTicking(center);
    }

    private static Direction normalize(Direction direction) {
        if (direction == null || direction.getAxis().isVertical()) {
            return Direction.NORTH;
        }
        return direction;
    }

    private static float yawFor(Direction direction) {
        return switch (normalize(direction)) {
            case NORTH -> 180.0F;
            case SOUTH -> 0.0F;
            case WEST -> 90.0F;
            case EAST -> -90.0F;
            default -> 180.0F;
        };
    }

    private static float textScale(ReplayBoardSavedData.ReplayScreenEntry entry) {
        return Math.max(0.35F, Math.min(1.25F, entry.width() / 8.0F));
    }

    private static String animationKey(ServerLevel level, String id) {
        return level.dimension().location() + ":" + id;
    }

    private static String displayName(String id) {
        return NAME_PREFIX + id;
    }

    private static String legacyDisplayName(String id) {
        return LEGACY_NAME_PREFIX + id;
    }

    private static AABB textCleanupBounds(ReplayBoardSavedData.ReplayScreenEntry entry) {
        BlockPos origin = entry.origin();
        double minX = origin.getX();
        double minY = origin.getY();
        double minZ = origin.getZ();
        double maxX = origin.getX() + 1.0D;
        double maxY = origin.getY() + entry.height();
        double maxZ = origin.getZ() + 1.0D;
        if (entry.direction().getAxis() == Direction.Axis.Z) {
            maxX = origin.getX() + entry.width();
        } else {
            maxZ = origin.getZ() + entry.width();
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(3.0D);
    }

    private static Display.TextDisplay spawnLine(ServerLevel level, ReplayBoardSavedData.ReplayScreenEntry entry,
            Component text, double row, int visibleRows) {
        if (!isScreenEntityTicking(level, entry)) {
            return null;
        }
        Display.TextDisplay display = new ReplayTextDisplay(EntityType.TEXT_DISPLAY, level);
        display.setText(text);
        display.setNoGravity(true);
        display.setBillboardConstraints(Display.BillboardConstraints.FIXED);
        display.setYRot(yawFor(entry.direction()));
        display.setXRot(0.0F);
        display.setViewRange(DISPLAY_VIEW_RANGE);
        display.setLineWidth(Math.max(80, entry.width() * 40));
        display.setBackgroundColor(0x00000000);
        display.setTransformation(new Transformation(new Matrix4f().scale(textScale(entry))));
        positionLine(display, entry, row, visibleRows);
        display.setCustomName(Component.literal(displayName(entry.id())).withStyle(ChatFormatting.GRAY));
        display.setCustomNameVisible(false);
        display.addTag(REPLAY_ENTITY_TAG);
        display.addTag(REPLAY_SCREEN_TAG_PREFIX + entry.id());
        boolean added = level.addFreshEntity(display);
        // 区块未完整激活时 addFreshEntity 会立刻触发 UNLOADED_TO_CHUNK，绝不能继续保留引用
        if (!added || !display.isAlive() || display.isRemoved()) {
            display.discard();
            return null;
        }
        return display;
    }

    private static void positionLine(Display.TextDisplay display, ReplayBoardSavedData.ReplayScreenEntry entry, double row,
            int visibleRows) {
        BlockPos origin = entry.origin();
        double x = origin.getX() + 0.5D;
        double y = origin.getY() + entry.height() - 0.65D - row * lineSpacing(entry, visibleRows);
        double z = origin.getZ() + 0.5D;
        if (entry.direction().getAxis() == Direction.Axis.Z) {
            x += (entry.width() - 1) / 2.0D;
            z += entry.direction().getStepZ() * TEXT_OFFSET;
        } else {
            x += entry.direction().getStepX() * TEXT_OFFSET;
            z += (entry.width() - 1) / 2.0D;
        }
        display.moveTo(x, y, z, yawFor(entry.direction()), 0.0F);
    }

    private static double lineSpacing(ReplayBoardSavedData.ReplayScreenEntry entry, int visibleRows) {
        if (visibleRows <= 1) {
            return 0.42D;
        }
        double readableSpacing = 0.24D + textScale(entry) * 0.22D;
        double fittingSpacing = Math.max(0.24D, (entry.height() - 0.8D) / visibleRows);
        return Math.min(readableSpacing, fittingSpacing);
    }

    private static int visibleRows(ReplayBoardSavedData.ReplayScreenEntry entry) {
        return Math.max(2, entry.height() - 1);
    }

    /**
     * 回放屏幕滚动动画：视口从顶部开始，随时间向下滚过完整事件时间线，
     * 滚到底部停顿片刻后自动清除全部文本展示实体，避免跨局或手动摆放的回放屏堆积实体。
     */
    private static final class ScrollAnimation {
        private final ReplayBoardSavedData.ReplayScreenEntry screen;
        private final List<Component> lines;
        // 行号 -> 当前活动的文本展示实体（仅维护视口内的少量实体）
        private final Map<Integer, Display.TextDisplay> active = new HashMap<>();
        private double scroll;
        private int initialHold = INITIAL_HOLD_TICKS;
        private int finishHold;
        private int waitingTicks;
        private boolean startedRender;
        private boolean reachedBottom;
        private boolean aborted;

        private ScrollAnimation(ReplayBoardSavedData.ReplayScreenEntry screen, List<Component> lines) {
            this.screen = screen;
            this.lines = lines;
        }

        private double maxScroll(int visibleRows) {
            return Math.max(0.0D, lines.size() - (double) visibleRows);
        }

        private int discardAll() {
            int count = 0;
            for (Display.TextDisplay display : active.values()) {
                if (display != null && !display.isRemoved()) {
                    display.discard();
                    count++;
                }
            }
            active.clear();
            return count;
        }

        private void tick(ServerLevel level) {
            if (!isScreenEntityTicking(level, screen)) {
                if (!startedRender) {
                    waitingTicks++;
                    if (waitingTicks >= MAX_WAITING_TICKS) {
                        aborted = true;
                    }
                } else {
                    discardAll();
                    aborted = true;
                }
                return;
            }
            startedRender = true;
            int visibleRows = visibleRows(screen);
            double maxScroll = maxScroll(visibleRows);
            if (initialHold > 0) {
                initialHold--;
            } else if (scroll < maxScroll) {
                scroll = Math.min(maxScroll, scroll + SCROLL_SPEED_ROWS_PER_TICK);
                if (scroll >= maxScroll) {
                    reachedBottom = true;
                }
            } else {
                reachedBottom = true;
                finishHold++;
            }
            render(level, visibleRows);
        }

        private void render(ServerLevel level, int visibleRows) {
            int lo = Math.max(0, (int) Math.floor(scroll));
            int hi = Math.min(lines.size() - 1, lo + visibleRows);
            // 回收离开视口（或已失效）的展示实体
            Iterator<Map.Entry<Integer, Display.TextDisplay>> iterator = active.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, Display.TextDisplay> entry = iterator.next();
                int index = entry.getKey();
                Display.TextDisplay display = entry.getValue();
                if (index < lo || index > hi || display == null || !display.isAlive()) {
                    if (display != null && !display.isRemoved()) {
                        display.discard();
                    }
                    iterator.remove();
                }
            }
            // 生成 / 更新视口内的展示实体
            for (int index = lo; index <= hi; index++) {
                if (index < 0 || index >= lines.size()) {
                    continue;
                }
                double row = index - scroll;
                Display.TextDisplay display = active.get(index);
                if (display == null || !display.isAlive()) {
                    display = spawnLine(level, screen, lines.get(index), row, visibleRows);
                    if (display == null) {
                        break;
                    }
                    active.put(index, display);
                    ReplayBoardSavedData.get(level).updateLastTextDisplay(screen.id(), display.getUUID());
                } else {
                    positionLine(display, screen, row, visibleRows);
                }
            }
        }

        private boolean isDone() {
            return aborted || (reachedBottom && finishHold > FINISH_HOLD_TICKS);
        }
    }

    private static final class ReplayTextDisplay extends Display.TextDisplay {
        private ReplayTextDisplay(EntityType<?> entityType, Level level) {
            super(entityType, level);
        }

        @Override
        public boolean shouldBeSaved() {
            // 防止区块卸载或停服时把临时回放文本实体写入 .mca 导致跨局残留堆叠
            return false;
        }
    }
}
