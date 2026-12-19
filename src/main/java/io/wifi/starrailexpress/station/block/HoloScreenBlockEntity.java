package io.wifi.starrailexpress.station.block;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.station.StationBlocks;
import io.wifi.starrailexpress.station.StationInfoService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 悬浮电子屏方块实体：存储屏幕尺寸、悬浮高度、Shader 样式与交互动作。
 */
public class HoloScreenBlockEntity extends BlockEntity {

    public static final int STYLE_CYAN_HUD = 0;
    public static final int STYLE_COSMIC_CINEMA = 1;
    public static final int STYLE_SILVER_SIGN = 2;
    public static final int STYLE_VIOLET_WARP = 3;
    public static final int STYLE_AMBER_GOLD = 4;
    public static final int STYLE_TEAL_MINT = 5;

    private static final String[] CINEMA_CHANNELS = {
            SreI18n.tr("sre.auto.027765b82021"),
            SreI18n.tr("sre.auto.a9ed1e219a44"),
            SreI18n.tr("sre.auto.5bfa3cb49a0b"),
            SreI18n.tr("sre.auto.ec4ca29661f8")
    };

    private String title = SreI18n.tr("sre.auto.4bd87d93a52c");
    private String subtitle = "THE ENDLESS STAR TRAIN";
    private final List<String> lines = new ArrayList<>(List.of(
            SreI18n.tr("sre.auto.dab5b86c7610"),
            SreI18n.tr("sre.auto.50cf6e08e690")
    ));
    private float width = 4.2f;
    private float height = 2.4f;
    private float offsetY = 2.1f;
    private int style = STYLE_CYAN_HUD;
    private int channel = 0;
    private String action = "directory";
    private String infoSource = "";

    public HoloScreenBlockEntity(BlockPos pos, BlockState state) {
        super(StationBlocks.HOLO_SCREEN_ENTITY, pos, state);
    }

    public void configure(String title, String subtitle, List<String> lines,
                          float width, float height, float offsetY,
                          int style, int channel, String action) {
        configure(title, subtitle, lines, width, height, offsetY, style, channel, action, "");
    }

    public void configure(String title, String subtitle, List<String> lines,
                          float width, float height, float offsetY,
                          int style, int channel, String action, String infoSource) {
        this.title = title != null ? title : "";
        this.subtitle = subtitle != null ? subtitle : "";
        this.lines.clear();
        if (lines != null) {
            this.lines.addAll(lines);
        }
        this.width = Math.max(1.0f, Math.min(32.0f, width));
        this.height = Math.max(0.8f, Math.min(18.0f, height));
        this.offsetY = Math.max(0.8f, Math.min(16.0f, offsetY));
        this.style = style;
        this.channel = Math.floorMod(channel, 4);
        this.action = action != null ? action : "none";
        this.infoSource = infoSource != null ? infoSource : "";
        if (this.level instanceof ServerLevel serverLevel && !this.infoSource.isEmpty()) {
            refreshDynamicContent(serverLevel, false);
        }
        sync();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HoloScreenBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel) || be.infoSource.isEmpty()) {
            return;
        }
        if (((level.getGameTime() + Math.abs(pos.asLong())) % 40L) != 0L) {
            return;
        }
        be.refreshDynamicContent(serverLevel, true);
    }

    private void refreshDynamicContent(ServerLevel level, boolean notifyClient) {
        StationInfoService.DynamicScreenContent content = StationInfoService.computeContent(level, infoSource);
        if (content == null) {
            return;
        }
        String nextSub = content.subtitle() != null ? content.subtitle() : "";
        List<String> nextLines = content.lines() != null ? content.lines() : List.of();
        if (Objects.equals(this.subtitle, nextSub) && Objects.equals(this.lines, nextLines)) {
            return;
        }
        this.subtitle = nextSub;
        this.lines.clear();
        this.lines.addAll(nextLines);
        if (notifyClient) {
            sync();
        }
    }

    public void cycleCinemaChannel(ServerPlayer player) {
        this.channel = (this.channel + 1) % CINEMA_CHANNELS.length;
        this.subtitle = CINEMA_CHANNELS[this.channel];
        sync();
        if (this.level != null) {
            this.level.playSound(null, this.worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.BLOCKS, 0.8f, 1.15f + this.channel * 0.12f);
        }
        player.displayClientMessage(
                Component.translatable("sre.auto.9b862902d8a5").append(String.valueOf(this.subtitle)).withStyle(ChatFormatting.AQUA),
                true);
    }

    public void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("Title", title);
        tag.putString("Subtitle", subtitle);
        ListTag list = new ListTag();
        for (String line : lines) {
            list.add(StringTag.valueOf(line));
        }
        tag.put("Lines", list);
        tag.putFloat("Width", width);
        tag.putFloat("Height", height);
        tag.putFloat("OffsetY", offsetY);
        tag.putInt("Style", style);
        tag.putInt("Channel", channel);
        tag.putString("Action", action);
        tag.putString("InfoSource", infoSource);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Title")) title = tag.getString("Title");
        if (tag.contains("Subtitle")) subtitle = tag.getString("Subtitle");
        if (tag.contains("Lines", Tag.TAG_LIST)) {
            lines.clear();
            ListTag list = tag.getList("Lines", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                lines.add(list.getString(i));
            }
        }
        if (tag.contains("Width")) width = tag.getFloat("Width");
        if (tag.contains("Height")) height = tag.getFloat("Height");
        if (tag.contains("OffsetY")) offsetY = tag.getFloat("OffsetY");
        if (tag.contains("Style")) style = tag.getInt("Style");
        if (tag.contains("Channel")) channel = tag.getInt("Channel");
        if (tag.contains("Action")) action = tag.getString("Action");
        if (tag.contains("InfoSource")) infoSource = tag.getString("InfoSource");
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    public String getTitle() { return title; }
    public String getSubtitle() { return subtitle; }
    public List<String> getLines() { return lines; }
    public float getScreenWidth() { return width; }
    public float getScreenHeight() { return height; }
    public float getOffsetY() { return offsetY; }
    public int getStyle() { return style; }
    public int getChannel() { return channel; }
    public String getAction() { return action; }
    public String getInfoSource() { return infoSource; }
}
