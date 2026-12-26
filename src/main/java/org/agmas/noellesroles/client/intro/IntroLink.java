package org.agmas.noellesroles.client.intro;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.GameModeIntroEntry;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.index.IntroMobEffect;
import io.wifi.starrailexpress.index.TMMDescEffects;
import io.wifi.starrailexpress.index.TMMDescItems;
import io.wifi.starrailexpress.index.TermIntroEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import io.wifi.starrailexpress.customitem.CustomItemIntroEntry;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.List;

/** 只解析游戏内条目和本地资源。技能锚点使用名称键，与翻译后的显示名无关。 */
public final class IntroLink {
    private final Object entry;
    private final String skill;
    private final ResourceLocation texture;
    private final ItemStack stack;
    private final boolean potionStyle;
    private final Component label;
    private final Component detail;
    private final Integer customColor;

    /** 游戏币图标素材：与金币共用 {@code coins} 词条说明，两者只有图形不同。 */
    private static final ResourceLocation MINIGAME_COIN = SRE.id("textures/item/minigame_coin.png");

    private IntroLink(Object entry, String skill, ResourceLocation texture) {
        this(entry, skill, texture, false, null, null, null, null);
    }

    private IntroLink(Object entry, String skill, ResourceLocation texture, boolean potionStyle) {
        this(entry, skill, texture, potionStyle, null, null, null, null);
    }

    private IntroLink(Object entry, String skill, ResourceLocation texture, boolean potionStyle,
                      Component label, Component detail, Integer customColor, ItemStack iconOverride) {
        this.entry = entry;
        this.skill = skill;
        this.texture = texture != null ? texture
                : entry instanceof TermIntroEntry term ? termTexture(term.id()) : null;
        this.potionStyle = potionStyle;
        this.label = label;
        this.detail = detail;
        this.customColor = customColor;
        ItemStack icon = switch (entry) {
            case null -> ItemStack.EMPTY;
            case Item item -> item.getDefaultInstance();
            case CustomItemIntroEntry custom -> custom.iconStack();
            case GameModeIntroEntry mode -> mode.group().icon.getDefaultInstance();
            case TermIntroEntry term -> Items.BOOK.getDefaultInstance();
            case SREModifier modifier -> Items.NAME_TAG.getDefaultInstance();
            default -> skill == null ? ItemStack.EMPTY : Items.ENCHANTED_BOOK.getDefaultInstance();
        };
        this.stack = iconOverride != null ? iconOverride : potionStyle ? new ItemStack(Items.POTION) : icon;
    }

    /** 复制已有链接并替换显示图标：条目、名称、说明、颜色与跳转目标都保持原样。 */
    private IntroLink(IntroLink source, ResourceLocation texture, ItemStack stack) {
        this.entry = source.entry;
        this.skill = source.skill;
        this.texture = texture;
        this.potionStyle = source.potionStyle;
        this.label = source.label;
        this.detail = source.detail;
        this.customColor = source.customColor;
        this.stack = stack;
    }

    /**
     * 应用引用里的 {@code |icon:...} 绘制参数，例如 {@code term:coins|icon:minigame_coin}。
     *
     * <p>参数写法与 {@code icon:} 引用一致，只替换链接显示的图形，索引目标、名称与说明不变；
     * 图标解析不到时保留原图标，所以不写参数时就是条目原本的默认图标。
     */
    IntroLink withIcon(String value, Object owner) {
        if (value == null || value.isBlank()) return this;
        IntroLink icon = icon(value, owner);
        if (icon == null || icon.texture == null && icon.stack.isEmpty()) return this;
        return new IntroLink(this, icon.texture, icon.stack);
    }

    public static IntroLink of(Object entry) {
        return new IntroLink(entry, null, entry instanceof SRERole role ? HudMoodRenderer.getMoodTextureByTeam(role) : null);
    }

    public static IntroLink skill(SRERole owner, String nameKey) {
        return new IntroLink(owner, nameKey, null);
    }

    public static IntroLink potionEffect(IntroMobEffect effect) {
        return new IntroLink(effect, null, null, true);
    }

    /** 仅显示名称/说明的条目，例如没有独立介绍页的附魔。 */
    public static IntroLink badge(Component label, Component detail, int color, ItemStack icon) {
        return new IntroLink(null, null, null, false, label, detail, color, icon);
    }

    /**
     * 自定义列车物品索引（{@code customitem:对应id}）。
     *
     * <p>所有自定义列车物品共用同一个注册物品，只有配置里的 id 不同，所以图标 / 名称 / 描述都按 id 现查
     * {@link CustomItemIntroEntry}：名称取该物品栈的显示名（配置的 displayName，没配置时是通用的「自定义列车物品」），
     * 描述默认取该物品配置里的 tooltip 文本。条目已进入 U 键介绍页的「物品」分类，点击可跳转到该条目。
     *
     * @param id 自定义列车物品 id（不区分大小写，配置里存的是小写）
     * @return 解析不到（id 为空 / 拿不到自定义物品本体）时返回 {@code null}
     */
    public static IntroLink customItem(String id) {
        if (id == null || id.isBlank()) return null;
        CustomItemIntroEntry entry = new CustomItemIntroEntry(id);
        IntroLink link = new IntroLink(entry, null, null);
        return link.stack.isEmpty() ? null : link;
    }


    public Object entry() {
        return entry;
    }

    public String skill() {
        return skill;
    }

    Component name() {
        if (label != null) return label;
        if (entry == null) return Component.literal(texture.toString());
        if (skill == null) return RoleUtils.getRoleOrModifierOrItemName(entry);
        if (skill.isEmpty()) return RoleUtils.getRoleName((SRERole) entry).append(" · ")
                .append(Component.translatable("screen.roleintroduce.detail.skill"));
        return Component.translatable(skill);
    }

    Component description() {
        if (detail != null) return detail;
        if (entry == null) return Component.empty();
        if (skill != null) {
            if (!skill.isEmpty() && Language.getInstance().has(skill + ".desc"))
                return Component.translatable(skill + ".desc");
            String key = skillTextKey((SRERole) entry);
            if (key != null) return Component.translatable(key);
        }
        if (entry instanceof TermIntroEntry) return RoleUtils.getRoleOrModifierOrItemDescription(entry);
        return summary(entry);
    }

    public static boolean hasItemSummary(Item item) {
        return !Language.getInstance().getOrDefault(item.getDescriptionId() + ".desc.simple", "").isBlank();
    }

    /** 旧物品一般只有 .desc，不能把它降级成更短的 .tooltip。 */
    public static Component summary(Object entry) {
        if (entry instanceof Item item && !hasItemSummary(item)) {
            if (!Language.getInstance().has(item.getDescriptionId() + ".desc")
                    && !Language.getInstance().has(item.getDescriptionId() + ".tooltip")
                    && RoleUtils.hasItemExtraDescription(item)) return RoleUtils.getItemExtraDescription(item);
            return RoleUtils.getRoleOrModifierOrItemDescription(item);
        }
        return RoleUtils.getRoleOrModifierOrItemSimpleDescription(entry);
    }

    public static String skillTextKey(SRERole role) {
        String key = "skill.intro.role." + role.identifier().getPath();
        if (Language.getInstance().has(key)) return key;
        return Language.getInstance().has(key + ".simple") ? key + ".simple" : null;
    }

    public static boolean hasSkills(SRERole role) {
        return skillTextKey(role) != null || !RoleSkill.getDefinitions(role).isEmpty()
                || !RolePassive.getDefinitions(role).isEmpty();
    }

    int color() {
        if (customColor != null) return customColor;
        if (skill != null) return 0x88DDF9;
        if (potionStyle) return 0xF5BA72;
        if (entry instanceof Item) return 0x90E4CF;
        if (entry instanceof CustomItemIntroEntry) return 0x90E4CF;
        if (entry instanceof SREModifier) return 0xDCB6FF;
        if (entry instanceof TermIntroEntry term) {
            return switch (term.id()) {
                case "civilian_faction" -> 0x9AD77F;
                case "sheriff_faction" -> 0x76C7E8;
                case "killer_faction" -> 0xED8D86;
                default -> 0xF0C878;
            };
        }
        if (entry == null) return 0xF0C878;
        // 保留阵营/药水色调，深色职业在深底上也能读清。
        return ((RoleUtils.getRoleOrModifierColor(entry) & 0xFEFEFE) >>> 1) + 0x7F7F7F;
    }

    void drawIcon(GuiGraphics g, int x, int y, int size) {
        if (texture != null) {
            g.blit(texture, x, y, 0f, 0f, size, size, size, size);
        } else if (!potionStyle && entry instanceof IntroMobEffect effect) {
            g.blit(x, y, 0, size, size, Minecraft.getInstance().getMobEffectTextures().get(effect.holder));
        } else if (!stack.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(size / 16f, size / 16f, 1f);
            g.renderItem(stack, 0, 0);
            g.pose().popPose();
        }
    }

    static IntroLink resolve(String ref, Object owner) {
        int colon = ref.indexOf(':');
        if (colon < 1) return null;
        String kind = ref.substring(0, colon);
        String value = ref.substring(colon + 1);
        if (kind.equals("icon")) return icon(value, owner);
        // 自定义列车物品的 id 不是 ResourceLocation（是小写自由文本），必须在解析 id 之前单独处理
        if (kind.equals("customitem") || kind.equals("custom_item")) return customItem(value);
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null || id.getPath().isEmpty()) return null;
        boolean full = value.contains(":");
        if (kind.equals("skill")) {
            if (owner instanceof SRERole role) {
                IntroLink local = findSkill(role, value);
                if (local != null) return local;
            }
            for (SRERole role : TMMRoles.ROLES.values()) {
                IntroLink skill = findSkill(role, value);
                if (skill != null) return skill;
            }
            SRERole role = full ? TMMRoles.getRole(id) : TMMRoles.getRoleByPath(value);
            return role != null && hasSkills(role) ? skill(role, "") : null;
        }
        if (kind.equals("potion")) return potion(value, id, full);
        if (kind.equals("potion_item")) return potionItem(value, id, full);
        if (kind.equals("potion_effect") || kind.equals("effect_potion")) {
            IntroMobEffect effect = effect(value);
            return effect == null ? null : potionEffect(effect);
        }
        if (kind.equals("enchant") || kind.equals("enchantment")) return enchant(value, id, full);
        if (kind.equals("entity") || kind.equals("mob")) return entity(value, id, full);
        if (kind.equals("attribute") || kind.equals("attr")) return attribute(value, id, full);
        Object target = switch (kind) {
            case "role" -> full ? TMMRoles.getRole(id) : TMMRoles.getRoleByPath(value);
            case "modifier", "mod" -> full ? HMLModifiers.getModifier(id) : HMLModifiers.getModifierByPath(value);
            case "item" -> item(value, id, full);
            case "block" -> block(value, id, full);
            case "effect", "buff", "debuff", "status" -> effect(value);
            case "faction", "team" -> faction(value);
            case "term" -> TermIntroEntry.ALL.stream().filter(t -> matches(t.identifier(), value)).findFirst().orElse(null);
            case "mode", "gamemode", "game_mode" ->
                    GameModeIntroEntry.all().stream().filter(m -> matches(m.identifier(), value)).findFirst().orElse(null);
            default -> null;
        };
        return target == null ? null : of(target);
    }

    private static IntroMobEffect effect(String value) {
        TMMDescEffects.ensureRegistered();
        return TMMDescEffects.introEffects.stream()
                .filter(e -> matches(e.id(), value)).findFirst().orElse(null);
    }

    private static IntroLink potion(String value, ResourceLocation id, boolean full) {
        IntroLink item = potionItem(value, id, full);
        if (item != null) return item;
        IntroMobEffect effect = effect(value);
        return effect == null ? null : potionEffect(effect);
    }

    private static IntroLink potionItem(String value, ResourceLocation id, boolean full) {
        TMMDescEffects.ensureRegistered();
        for (Item potion : TMMDescEffects.introPotionItems) {
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(potion);
            if (full ? key.equals(id) : matches(key, value)) return of(potion);
        }
        return null;
    }

    /**
     * 附魔索引。附魔是数据包注册表：已连接服务器时按注册表取名称与 ID，
     * 标题界面、车站入口等拿不到连接的界面按附魔名称键兜底，避免引用原样显示。
     */
    private static IntroLink enchant(String value, ResourceLocation id, boolean full) {
        var connection = Minecraft.getInstance().getConnection();
        var registry = connection == null ? null
                : connection.registryAccess().registry(Registries.ENCHANTMENT).orElse(null);
        if (registry != null) {
            var enchantment = registry.get(id);
            if (enchantment == null && !full) {
                for (var entry : registry.entrySet()) {
                    if (entry.getKey().location().getPath().equals(value)) {
                        enchantment = entry.getValue();
                        break;
                    }
                }
            }
            if (enchantment != null) return enchantBadge(registry.getKey(enchantment), enchantment.description());
        }
        ResourceLocation key = full ? id : ResourceLocation.withDefaultNamespace(value);
        String nameKey = "enchantment." + key.getNamespace() + "." + key.getPath();
        // 没有注册表时用附魔名称键判断是否存在，未知附魔仍保留原文，不猜一个链接。
        if (!Language.getInstance().has(nameKey)) return null;
        return enchantBadge(key, Component.translatable(nameKey));
    }

    private static IntroLink enchantBadge(ResourceLocation key, Component name) {
        String descKey = "enchantment." + key.getNamespace() + "." + key.getPath() + ".desc";
        Component detail = Language.getInstance().has(descKey) ? Component.translatable(descKey) : Component.empty();
        return badge(name, detail, 0xD8B4FF, Items.ENCHANTED_BOOK.getDefaultInstance());
    }

    private static IntroLink entity(String value, ResourceLocation id, boolean full) {
        var entity = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (entity == null && !full) {
            for (var entry : BuiltInRegistries.ENTITY_TYPE.entrySet()) {
                if (entry.getKey().location().getPath().equals(value)) {
                    entity = entry.getValue();
                    break;
                }
            }
        }
        if (entity == null) return null;
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity);
        String descKey = "entity." + key.getNamespace() + "." + key.getPath() + ".desc";
        Component detail = Language.getInstance().has(descKey) ? Component.translatable(descKey) : Component.empty();
        SpawnEggItem egg = SpawnEggItem.byId(entity);
        ItemStack icon = egg != null ? egg.getDefaultInstance() : Items.NAME_TAG.getDefaultInstance();
        return badge(Component.translatable(entity.getDescriptionId()), detail, 0x9AD7C7, icon);
    }

    private static IntroLink attribute(String value, ResourceLocation id, boolean full) {
        var attribute = BuiltInRegistries.ATTRIBUTE.getOptional(id).orElse(null);
        if (attribute == null && !full) {
            for (var entry : BuiltInRegistries.ATTRIBUTE.entrySet()) {
                if (entry.getKey().location().getPath().equals(value)) {
                    attribute = entry.getValue();
                    break;
                }
            }
        }
        if (attribute == null) return null;
        ResourceLocation key = BuiltInRegistries.ATTRIBUTE.getKey(attribute);
        String descKey = "attribute." + key.getNamespace() + "." + key.getPath() + ".desc";
        Component detail = Language.getInstance().has(descKey) ? Component.translatable(descKey) : Component.empty();
        return badge(Component.translatable(attribute.getDescriptionId()), detail, 0xF0B27A, Items.COMPASS.getDefaultInstance());
    }

    private static Item block(String value, ResourceLocation id, boolean full) {
        Block block = null;
        if (full) {
            block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        } else {
            for (String namespace : List.of("noellesroles", "starrailexpress", "trainmurdermystery",
                    "stupid_express", "wathe", "minecraft")) {
                block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(namespace, value))
                        .orElse(null);
                if (block != null) break;
            }
            if (block == null) {
                for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
                    if (entry.getKey().location().getPath().equals(value)) {
                        block = entry.getValue();
                        break;
                    }
                }
            }
        }
        if (block == null) return null;
        Item item = block.asItem();
        return item == null || item == Items.AIR ? null : item;
    }

    private static TermIntroEntry faction(String value) {
        String path = value.contains(":") ? value.substring(value.lastIndexOf(':') + 1) : value;
        String id = switch (path) {
            case "civilian", "innocent", "passenger" -> "civilian_faction";
            case "sheriff", "vigilante" -> "sheriff_faction";
            case "killer" -> "killer_faction";
            case "neutral" -> "neutral_faction";
            default -> path;
        };
        return TermIntroEntry.ALL.stream().filter(t -> t.id().equals(id)).findFirst().orElse(null);
    }

    private static boolean matches(ResourceLocation id, String value) {
        return id.getPath().equals(value) || id.toString().equals(value);
    }


    private static IntroLink findSkill(SRERole role, String value) {
        for (var def : RoleSkill.getDefinitions(role))
            if (matches(def.id(), value) || def.nameKey().equals(value)) return skill(role, def.nameKey());
        for (var def : RolePassive.getDefinitions(role))
            if (matches(def.id(), value) || def.nameKey().equals(value)) return skill(role, def.nameKey());
        return null;
    }

    private static Item item(String value, ResourceLocation id, boolean full) {
        if (full) return BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        for (String namespace : List.of("noellesroles", "starrailexpress", "trainmurdermystery",
                "stupid_express", "wathe", "minecraft")) {
            var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(namespace, value));
            if (item.isPresent()) return item.get();
        }
        for (Item item : TMMDescItems.introItems)
            if (BuiltInRegistries.ITEM.getKey(item).getPath().equals(value)) return item;
        for (var entry : BuiltInRegistries.ITEM.entrySet())
            if (entry.getKey().location().getPath().equals(value)) return entry.getValue();
        return null;
    }

    /** 术语条目的语义图标；无专属素材时返回 null，继续使用书本兜底。 */
    private static ResourceLocation termTexture(String id) {
        return switch (id) {
            case "coins" -> SRE.watheId("textures/font/coin.png");
            case "civilian_faction", "mood_sanity" ->
                    SRE.watheId("textures/gui/sprites/hud/mood_happy.png");
            case "sheriff_faction" -> Noellesroles.id("textures/gui/sprites/hud/mood_vig.png");
            case "killer_faction" -> SRE.watheId("textures/gui/sprites/hud/mood_killer.png");
            case "neutral_faction", "independent_neutral" ->
                    Noellesroles.id("textures/gui/sprites/hud/mood_neu.png");
            case "pro_innocent_neutral" -> Noellesroles.id("textures/gui/sprites/hud/mood_good_neu.png");
            case "pro_killer_neutral" -> Noellesroles.id("textures/gui/sprites/hud/mood_jester.png");
            case "special_neutral" -> Noellesroles.id("textures/gui/sprites/hud/mood_neu_special.png");
            case "event_neutral" -> Noellesroles.id("textures/gui/sprites/hud/mood_neu_event.png");
            case "virtual_health" ->
                    ResourceLocation.withDefaultNamespace("textures/gui/sprites/hud/heart/full.png");
            case "hunger" ->
                    ResourceLocation.withDefaultNamespace("textures/gui/sprites/hud/food_full.png");
            case "stamina", "warmth", "thirst", "pollution" ->
                    Noellesroles.id("textures/gui/sprites/stamina/" + id + "_icon.png");
            default -> null;
        };
    }

    private static IntroLink icon(String value, Object owner) {
        // 可写 icon:item:命名空间:物品、icon:role:职业，也可直接使用常见图标或物品短名。
        int separator = value.indexOf(':');
        if (separator > 0 && !value.startsWith("icon:")) {
            IntroLink explicit = resolve(value, owner);
            if (explicit != null) return explicit;
        }
        String term = switch (value) {
            case "coin", "coins" -> "coins";
            case "heart", "health" -> "virtual_health";
            case "shield", "stamina", "warmth", "pollution", "thirst", "hunger" -> value;
            default -> null;
        };
        if (term != null) {
            ResourceLocation icon = termTexture(term);
            if (icon != null) return new IntroLink(new TermIntroEntry(term), null, icon);
        }
        // 游戏币与金币共用 coins 词条说明，只是图形换成游戏币素材；不写图标时仍是金币图标。
        if (value.equals("minigame_coin") || value.equals("game_coin") || value.equals("minigame_token"))
            return new IntroLink(new TermIntroEntry("coins"), null, MINIGAME_COIN);
        if (value.endsWith(".png")) {
            ResourceLocation path = ResourceLocation.tryParse(value);
            if (path != null && path.getPath().startsWith("textures/") && !value.contains("..")
                    && Minecraft.getInstance().getResourceManager().getResource(path).isPresent())
                return new IntroLink(null, null, path);
            return null;
        }
        for (String type : List.of("item", "customitem", "block", "role", "modifier", "effect", "potion", "potion_effect", "enchant", "enchantment", "entity", "mob", "attribute", "attr", "faction", "term", "mode")) {
            IntroLink link = resolve(type + ":" + value, owner);
            if (link != null) return link;
        }
        return null;
    }
}
