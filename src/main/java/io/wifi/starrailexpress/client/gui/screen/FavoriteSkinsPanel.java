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

package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.util.ClientSkinFavorites;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ItemSkin3dRegistry;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * 收藏皮肤聚合网格面板（复古列车风格，跨皮肤类别统一展示）。
 */
@Environment(EnvType.CLIENT)
public class FavoriteSkinsPanel extends AbstractWidget {
    private static final int CARD_WIDTH = 64;
    private static final int CARD_HEIGHT = 84;
    private static final int CARD_GAP = 6;
    private static final int PADDING = 6;

    private static final int PANEL_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x80);
    private static final int PANEL_BORDER = SRETheme.withAlpha(SRETheme.BORDER, 0x55);
    private static final int CARD_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xB0);
    private static final int CARD_BG_HOVER = 0xB02A1A08;
    private static final int CARD_BG_EQUIPPED = 0xB02A2010;
    private static final int CARD_BG_LOCKED = 0xB0140E08;
    private static final int CARD_BORDER_LOCKED = 0xFF3A3020;
    private static final int TEXT_NAME = 0xFFE8C88A;
    private static final int TEXT_EQUIPPED = SRETheme.GOLD;
    private static final int TEXT_EQUIP = SRETheme.GOLD_DIM;
    private static final int TEXT_LOCKED = 0xFF5A5340;
    private static final int TEXT_EMPTY = SRETheme.MUTED;
    private static final int SCROLL_TRACK = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x33);
    private static final int SCROLL_THUMB = SRETheme.withAlpha(SRETheme.BORDER, 0xAA);
    private static final int SCROLL_THUMB_HL = SRETheme.withAlpha(SRETheme.GOLD, 0xAA);

    private final SREPlayerSkinsComponent skinsComponent;
    private final BiConsumer<String, String> onSkinSelected;
    private final List<FavoriteCard> cards = new ArrayList<>();

    private float scroll = 0f;
    private float targetScroll = 0f;
    private float contentHeight = 0f;
    private float frameDelta = 0.016f;
    private boolean draggingScrollbar = false;
    private String searchQuery = "";
    private boolean only3d = false;
    private ItemSkinManager.QualityColor qualityFilter;

    public FavoriteSkinsPanel(int x, int y, int width, int height,
            SREPlayerSkinsComponent skinsComponent, BiConsumer<String, String> onSkinSelected,
            String searchFilter, boolean only3d, ItemSkinManager.QualityColor quality) {
        super(x, y, width, height, Component.empty());
        this.skinsComponent = skinsComponent;
        this.onSkinSelected = onSkinSelected;
        rebuild(searchFilter, only3d, quality);
    }

    public void setFrameDelta(float frameDelta) {
        this.frameDelta = frameDelta;
    }

    public final void rebuild(String filter, boolean only3d, ItemSkinManager.QualityColor quality) {
        String nextQuery = ItemSkinSearch.normalize(filter);
        boolean changed = !nextQuery.equals(searchQuery) || this.only3d != only3d || qualityFilter != quality;
        this.searchQuery = nextQuery;
        this.only3d = only3d;
        this.qualityFilter = quality;
        cards.clear();

        Map<String, Item> skinableItems = buildSkinableItemMap();
        for (ClientSkinFavorites.SkinKey key : ClientSkinFavorites.listFavorites()) {
            String skinType = key.skinType();
            String skinName = key.skinName();
            ResolvedSkin resolved = resolveEntry(skinType, skinName, skinableItems);
            if (resolved == null) {
                continue;
            }
            // 直接查注册表而非 getSkinFromName，避免未知 ID 回退到 default 显示为幽灵卡片
            Map<String, ItemSkinManager.Skin> registeredSkins = ItemSkinManager.getSkins(skinType);
            ItemSkinManager.Skin skin = registeredSkins.get(skinName);
            if (skin == null) {
                skin = registeredSkins.get(skinName.toLowerCase(Locale.ROOT));
            }
            boolean unlocked = skinsComponent.isSkinUnlockedForItemType(skinType, skinName);
            if (skin == null && !unlocked) {
                continue;
            }
            if (only3d && !ItemSkin3dRegistry.is3d(skinType, skinName)) {
                continue;
            }
            if (quality != null && (skin == null || skin.getColor() != quality.getColor())) {
                continue;
            }
            Component displayName = Component.translatableWithFallback(
                    "screen.sre.skins." + skinType + "." + skinName.toLowerCase(Locale.ROOT) + ".name",
                    formatSkinName(skinName));
            int score = searchQuery.isEmpty()
                    ? ItemSkinSearch.SCORE_EXACT
                    : ItemSkinSearch.score(searchQuery, displayName, skinName);
            if (!searchQuery.isEmpty() && score <= ItemSkinSearch.SCORE_NONE) {
                continue;
            }
            int color = skin != null ? skin.getColor() : 0xFFFFFFFF;
            cards.add(new FavoriteCard(skinType, skinName, resolved.icon, resolved.categoryLabel,
                    displayName, color, unlocked, score));
        }

        cards.sort(Comparator
                .comparingInt((FavoriteCard c) -> -c.score)
                .thenComparing(c -> !c.unlocked)
                .thenComparing(c -> c.skinType)
                .thenComparing(c -> c.skinName));

        int columns = columns();
        contentHeight = PADDING * 2f + (float) Math.ceil(cards.size() / (double) columns) * (CARD_HEIGHT + CARD_GAP);
        if (changed) {
            draggingScrollbar = false;
            targetScroll = 0;
            scroll = 0;
        } else {
            targetScroll = Mth.clamp(targetScroll, 0, maxScroll());
            scroll = Mth.clamp(scroll, 0, maxScroll());
        }
    }

    private static Map<String, Item> buildSkinableItemMap() {
        Map<String, Item> map = new HashMap<>();
        if (TMMItems.SkinableItem == null) {
            return map;
        }
        for (Item item : TMMItems.SkinableItem) {
            String type = ItemSkinManager.getItemSkinType(item);
            if (type == null) {
                ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
                type = key == null ? "" : key.getPath().toLowerCase(Locale.ROOT);
            }
            type = ClientSkinFavorites.normalizeSkinType(type);
            if (!type.isEmpty()) {
                map.putIfAbsent(type, item);
            }
        }
        return map;
    }

    private static ResolvedSkin resolveEntry(String skinType, String skinName, Map<String, Item> skinableItems) {
        return switch (skinType) {
            case ItemSkinManager.SkinTypes.MUSIC_BOX ->
                    new ResolvedSkin(new ItemStack(Items.JUKEBOX),
                            Component.translatable("screen.sre.skins.music_box_title"));
            case ItemSkinManager.SkinTypes.PET ->
                    new ResolvedSkin(new ItemStack(itemOrFallback("itemskins", "pet_" + skinName, Items.LEAD)),
                            Component.translatable("screen.sre.skins.pet_title"));
            case ItemSkinManager.SkinTypes.MVP_ANIMATION ->
                    new ResolvedSkin(new ItemStack(Items.DRAGON_HEAD),
                            Component.translatable("screen.sre.skins.mvp_animation_title"));
            case ItemSkinManager.SkinTypes.HAT ->
                    new ResolvedSkin(new ItemStack(itemOrFallback("hats", skinName, Items.LEATHER_HELMET)),
                            Component.translatable("screen.sre.skins.hat_title"));
            case "backpack" ->
                    new ResolvedSkin(new ItemStack(itemOrFallback("sre_cosmetics", skinName, Items.LEATHER_CHESTPLATE)),
                            Component.translatable("screen.sre.skins.backpack"));
            case "hand_accessory" ->
                    new ResolvedSkin(new ItemStack(itemOrFallback("sre_cosmetics", skinName, Items.LEATHER)),
                            Component.translatable("screen.sre.skins.hand_accessory"));
            case "costume" ->
                    new ResolvedSkin(new ItemStack(itemOrFallback("sre_cosmetics", skinName, Items.LEATHER_LEGGINGS)),
                            Component.translatable("screen.sre.skins.costume"));
            case "psycho_armor" ->
                    new ResolvedSkin(new ItemStack(itemOrFallback("sre_cosmetics", skinName, Items.NETHERITE_CHESTPLATE)),
                            Component.translatable("screen.sre.skins.psycho_armor"));
            default -> {
                Item item = skinableItems.get(skinType);
                if (item == null) {
                    yield null;
                }
                ItemStack stack = new ItemStack(item);
                stack.set(SREDataComponentTypes.SKIN, skinName);
                yield new ResolvedSkin(stack, item.getDescription());
            }
        };
    }

    private static Item itemOrFallback(String namespace, String path, Item fallback) {
        ResourceLocation id = ResourceLocation.tryBuild(namespace, path);
        if (id == null) {
            return fallback;
        }
        return BuiltInRegistries.ITEM.getOptional(id).orElse(fallback);
    }

    private static String formatSkinName(String raw) {
        StringBuilder result = new StringBuilder();
        for (String part : raw.split("[_\\-]")) {
            if (!part.isEmpty()) {
                result.append(Character.toUpperCase(part.charAt(0)))
                        .append(part.substring(1).toLowerCase(Locale.ROOT)).append(' ');
            }
        }
        return result.toString().trim();
    }

    private int columns() {
        return Math.max(1, (this.width - PADDING * 2 + CARD_GAP) / (CARD_WIDTH + CARD_GAP));
    }

    private float maxScroll() {
        return Math.max(0f, contentHeight - this.height);
    }

    private int cardX(int index) {
        return getX() + PADDING + (index % columns()) * (CARD_WIDTH + CARD_GAP);
    }

    private int cardY(int index) {
        return getY() + PADDING + (index / columns()) * (CARD_HEIGHT + CARD_GAP) - (int) scroll;
    }

    private int cardIndexAt(double mouseX, double mouseY) {
        int columns = columns();
        int localX = (int) mouseX - getX() - PADDING;
        int localY = (int) mouseY - getY() - PADDING + (int) scroll;
        if (localX < 0 || localY < 0) {
            return -1;
        }
        int col = localX / (CARD_WIDTH + CARD_GAP);
        int row = localY / (CARD_HEIGHT + CARD_GAP);
        if (col >= columns) {
            return -1;
        }
        int inCardX = localX % (CARD_WIDTH + CARD_GAP);
        int inCardY = localY % (CARD_HEIGHT + CARD_GAP);
        if (inCardX >= CARD_WIDTH || inCardY >= CARD_HEIGHT) {
            return -1;
        }
        int index = row * columns + col;
        return index >= 0 && index < cards.size() ? index : -1;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!this.isMouseOver(mouseX, mouseY)) {
            return false;
        }
        targetScroll = Mth.clamp(targetScroll - (float) scrollY * 28f, 0, maxScroll());
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || !this.isMouseOver(mouseX, mouseY)) {
            return false;
        }
        if (maxScroll() > 0) {
            int barWidth = 4;
            int trackX = getX() + width - barWidth - 3;
            int barHeight = Math.max(18, (int) (height * (height / contentHeight)));
            int barY = getY() + (int) ((height - barHeight) * (scroll / maxScroll()));
            if (mouseX >= trackX && mouseX <= trackX + barWidth && mouseY >= barY && mouseY <= barY + barHeight) {
                draggingScrollbar = true;
                return true;
            }
        }
        int index = cardIndexAt(mouseX, mouseY);
        if (index < 0) {
            return false;
        }
        FavoriteCard card = cards.get(index);
        int starX = cardX(index) + CARD_WIDTH - SkinFavoriteStar.SIZE - 2;
        int starY = cardY(index) + 2;
        if (SkinFavoriteStar.hit(mouseX, mouseY, starX, starY)) {
            boolean nowFav = ClientSkinFavorites.toggleFavorite(card.skinType, card.skinName);
            SkinFavoriteStar.playToggleSound(nowFav);
            rebuild(searchQuery, only3d, qualityFilter);
            return true;
        }
        if (!card.unlocked) {
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.VILLAGER_NO, 1.0f));
            return true;
        }
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        if (onSkinSelected != null) {
            onSkinSelected.accept(card.skinType, card.skinName);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar && maxScroll() > 0) {
            float scrollPerPx = maxScroll() / (height - Math.max(18, (int) (height * (height / contentHeight))));
            targetScroll = Mth.clamp(targetScroll + (float) dragY * scrollPerPx, 0, maxScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float dt = this.frameDelta;
        scroll = GuiAnim.approach(scroll, targetScroll, 14f, dt);

        graphics.fillGradient(getX(), getY(), getX() + width, getY() + height, PANEL_BG, PANEL_BG);
        graphics.fill(getX(), getY(), getX() + width, getY() + 1, PANEL_BORDER);
        graphics.fill(getX(), getY() + height - 1, getX() + width, getY() + height, PANEL_BORDER);

        var font = Minecraft.getInstance().font;
        if (ClientSkinFavorites.count() == 0) {
            graphics.drawCenteredString(font, Component.translatable("screen.sre.skins.favorites_empty"),
                    getX() + width / 2, getY() + height / 2 - 4, TEXT_EMPTY);
        } else if (cards.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("screen.sre.skins.empty_state"),
                    getX() + width / 2, getY() + height / 2 - 4, TEXT_EMPTY);
        }

        graphics.enableScissor(getX(), getY() + 1, getX() + width, getY() + height - 1);
        int hoveredIndex = this.isMouseOver(mouseX, mouseY) ? cardIndexAt(mouseX, mouseY) : -1;
        for (int i = 0; i < cards.size(); i++) {
            int cxPos = cardX(i);
            int cyPos = cardY(i);
            if (cyPos + CARD_HEIGHT < getY() || cyPos > getY() + height) {
                continue;
            }
            boolean starHovered = i == hoveredIndex && SkinFavoriteStar.hit(
                    mouseX, mouseY, cxPos + CARD_WIDTH - SkinFavoriteStar.SIZE - 2, cyPos + 2);
            renderCard(graphics, cards.get(i), cxPos, cyPos, i == hoveredIndex, starHovered, dt);
        }
        graphics.disableScissor();

        if (maxScroll() > 0) {
            int barWidth = 4;
            int trackX = getX() + width - barWidth - 3;
            int barHeight = Math.max(18, (int) (height * (height / contentHeight)));
            int barY = getY() + (int) ((height - barHeight) * (scroll / maxScroll()));
            graphics.fill(trackX, getY(), trackX + barWidth, getY() + height, SCROLL_TRACK);
            boolean hoverScroll = mouseX >= trackX && mouseX <= trackX + barWidth
                    && mouseY >= barY && mouseY <= barY + barHeight;
            graphics.fill(trackX, barY, trackX + barWidth, barY + barHeight,
                    hoverScroll ? SCROLL_THUMB_HL : SCROLL_THUMB);
        }
    }

    private void renderCard(GuiGraphics graphics, FavoriteCard card, int x, int y,
            boolean hovered, boolean starHovered, float dt) {
        card.hover = GuiAnim.toggle(card.hover, hovered && card.unlocked, 16f, dt);
        boolean equipped = card.skinName.equals(skinsComponent.getEquippedSkin(card.skinType));
        card.equipPulse = GuiAnim.toggle(card.equipPulse, equipped, 12f, dt);

        float scale = 1f + card.hover * 0.06f;
        int cx = x + CARD_WIDTH / 2;
        int cy = y + CARD_HEIGHT / 2;

        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy, 0);
        graphics.pose().scale(scale, scale, 1f);
        graphics.pose().translate(-cx, -cy, 0);

        int baseColor = !card.unlocked ? CARD_BG_LOCKED : CARD_BG;
        baseColor = GuiAnim.blend(baseColor, CARD_BG_HOVER, card.hover);
        baseColor = GuiAnim.blend(baseColor, CARD_BG_EQUIPPED, card.equipPulse * 0.5f);
        graphics.fill(x, y, x + CARD_WIDTH, y + CARD_HEIGHT, baseColor);

        int borderColor = card.unlocked ? card.qualityColor : CARD_BORDER_LOCKED;
        int borderAlpha = 0x50 + (int) (card.hover * 0x60) + (int) (card.equipPulse * 0x40);
        borderColor = GuiAnim.withAlpha(borderColor, Math.min(255, borderAlpha));
        graphics.fill(x, y, x + CARD_WIDTH, y + 1, borderColor);
        graphics.fill(x, y + CARD_HEIGHT - 1, x + CARD_WIDTH, y + CARD_HEIGHT, borderColor);
        graphics.fill(x, y, x + 1, y + CARD_HEIGHT, borderColor);
        graphics.fill(x + CARD_WIDTH - 1, y, x + CARD_WIDTH, y + CARD_HEIGHT, borderColor);

        var font = Minecraft.getInstance().font;
        if (card.icon != null && !card.icon.isEmpty()) {
            int iconSize = 32;
            int iconX = cx - iconSize / 2;
            int iconY = y + 8;
            graphics.pose().pushPose();
            graphics.pose().translate(iconX, iconY, 0);
            graphics.pose().scale(2f, 2f, 1f);
            if (!card.unlocked) {
                graphics.setColor(0.35f, 0.32f, 0.28f, 1f);
            }
            graphics.renderFakeItem(card.icon, 0, 0);
            graphics.setColor(1f, 1f, 1f, 1f);
            graphics.pose().popPose();
        } else {
            graphics.drawCenteredString(font, Component.literal("\u2205"), cx, y + 16,
                    card.unlocked ? TEXT_EMPTY : TEXT_LOCKED);
        }

        // 在图标与颜色复位后绘制星标，避免锁定置灰压暗金色星标
        SkinFavoriteStar.render(graphics, font,
                x + CARD_WIDTH - SkinFavoriteStar.SIZE - 2, y + 2, true, starHovered);

        int nameColor = !card.unlocked ? TEXT_LOCKED : (equipped ? TEXT_EQUIPPED : TEXT_NAME);
        graphics.drawCenteredString(font, font.plainSubstrByWidth(card.displayName.getString(), CARD_WIDTH - 8),
                cx, y + 44, nameColor);

        int categoryColor = card.unlocked ? TEXT_EMPTY : TEXT_LOCKED;
        graphics.drawCenteredString(font, font.plainSubstrByWidth(card.categoryLabel.getString(), CARD_WIDTH - 8),
                cx, y + 56, categoryColor);

        Component status;
        int statusColor;
        if (!card.unlocked) {
            status = Component.translatable("screen.sre.skins.locked_short");
            statusColor = TEXT_LOCKED;
        } else if (equipped) {
            status = Component.translatable("screen.sre.skins.equipped_short");
            statusColor = TEXT_EQUIPPED;
        } else {
            status = Component.translatable("screen.sre.skins.equip_short");
            statusColor = TEXT_EQUIP;
        }
        graphics.drawCenteredString(font, status, cx, y + 68, statusColor);

        graphics.pose().popPose();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
    }

    private record ResolvedSkin(ItemStack icon, Component categoryLabel) {}

    private static final class FavoriteCard {
        final String skinType;
        final String skinName;
        final ItemStack icon;
        final Component categoryLabel;
        final Component displayName;
        final int qualityColor;
        final boolean unlocked;
        final int score;
        float hover = 0f;
        float equipPulse = 0f;

        FavoriteCard(String skinType, String skinName, ItemStack icon, Component categoryLabel,
                Component displayName, int qualityColor, boolean unlocked, int score) {
            this.skinType = skinType;
            this.skinName = skinName;
            this.icon = icon;
            this.categoryLabel = categoryLabel;
            this.displayName = displayName;
            this.qualityColor = qualityColor;
            this.unlocked = unlocked;
            this.score = score;
        }
    }
}
