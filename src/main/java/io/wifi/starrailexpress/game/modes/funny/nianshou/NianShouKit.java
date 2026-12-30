package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.Skill;

/** 技能物品绑定本局和持有人；名字仅用于展示，不作为授权凭据。 */
public final class NianShouKit {
    private static final String TAG = "sre:nianshou";
    private static final String MATERIALS = "NianFireworks", AMMO = "NianAmmo", DAMAGE = "NianDamage";
    // 枪托短击与射击共用一把枪，物品绑定、发放和冷却清理只认射击。
    private static final EnumSet<Skill> KIT_SKILLS = EnumSet.complementOf(EnumSet.of(Skill.BASH));
    private final UUID round;
    private final NianGunDamage damage;

    NianShouKit(UUID round) { this(round, NianGunDamage.DEFAULT); }

    public NianShouKit(UUID roundId, NianGunDamage damage) {
        this.round = roundId;
        this.damage = Objects.requireNonNull(damage);
    }

    /** 供技能条复用发放时的物品映射，不向客户端暴露对局对象。 */
    public static Item displayItem(String skillName) {
        return item(Skill.valueOf(skillName));
    }

    /** 仅供显示：排除同种普通物品和他人的道具；授权仍由服务端 identify 校验本局。 */
    public static boolean displayOwned(CustomData data, UUID owner) {
        return data != null && bound(data.copyTag(), owner, null);
    }

    static boolean bound(CompoundTag tag, UUID owner, UUID round) {
        return tag.hasUUID(TAG) && (round == null || round.equals(tag.getUUID(TAG)))
                && tag.hasUUID("Owner") && owner.equals(tag.getUUID("Owner"));
    }

    /** 同一份物品组件的展示数据；服务端不会从中读取弹量、伤害或改装资格。 */
    public record GunDisplay(UUID roundId, NianGunState state, int ammo) {}

    public static NianGunState displayGun(ItemStack stack, UUID owner, UUID round) {
        var gun = displayGunInfo(stack, owner, round);
        return gun == null ? null : gun.state();
    }

    public static GunDisplay displayGunInfo(ItemStack stack, UUID owner, UUID round) {
        if (!stack.is(TMMItems.NIAN_FIREWORK_GUN)) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CustomModelData model = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return data == null || model == null ? null : readGun(data.copyTag(), model.value(), owner, round);
    }

    static GunDisplay readGun(CompoundTag tag, int model, UUID owner, UUID round) {
        if (!bound(tag, owner, round) || !tag.contains(MATERIALS, Tag.TAG_INT) || !tag.contains(AMMO, Tag.TAG_INT))
            return null;
        int ammo = tag.getInt(AMMO);
        if (ammo < 0 || ammo > NianGun.MAX_AMMO) return null;
        var state = NianGunState.fromModel(model, tag.getInt(MATERIALS));
        return state == null ? null : new GunDisplay(tag.getUUID(TAG), state, ammo);
    }

    /** 仅在改装台开屏校验通过后读取，技能条和每刻的状态检查不需要解析伤害。 */
    public static NianGunDamage displayGunDamage(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? NianGunDamage.DEFAULT : readGunDamage(data.copyTag());
    }

    static NianGunDamage readGunDamage(CompoundTag tag) {
        int[] levels = tag.getIntArray(DAMAGE);
        if (levels.length != 3) return NianGunDamage.DEFAULT;
        try {
            return new NianGunDamage(levels[0], levels[1], levels[2]);
        } catch (IllegalArgumentException ignored) {
            // 旧栈或损坏的展示数据整组回退，不混用不同来源的档位。
            return NianGunDamage.DEFAULT;
        }
    }

    static boolean ownsGun(ItemStack stack, UUID owner, UUID round) {
        return stack.is(TMMItems.NIAN_FIREWORK_GUN) && bound(stack.getOrDefault(
                DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag(), owner, round);
    }

    /** 拾取时可能正手持鞭炮、收枪入包，或在背包界面移动枪。 */
    static ItemStack findGun(ServerPlayer player, UUID round) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (ownsGun(stack, player.getUUID(), round)) return stack;
        }
        ItemStack carried = player.containerMenu.getCarried();
        return ownsGun(carried, player.getUUID(), round) ? carried : ItemStack.EMPTY;
    }

    static void writeGunData(CompoundTag tag, NianGunState state, int ammo, NianGunDamage damage) {
        tag.putInt(MATERIALS, state.materials());
        tag.putInt(AMMO, ammo);
        tag.putIntArray(DAMAGE, new int[]{damage.base(), damage.first(), damage.second()});
    }

    private static void writeGun(ItemStack stack, NianGunState state, int ammo, NianGunDamage damage) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> writeGunData(tag, state, ammo, damage));
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(state.modelData()));
    }

    static void syncGun(ServerPlayer player, ItemStack stack, NianGun gun) {
        writeGun(stack, gun.state(), gun.ammo(), gun.damageLevels());
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        if (player.containerMenu != player.inventoryMenu) player.inventoryMenu.broadcastChanges();
    }

    public static int actionDuration(String action) {
        return switch (action) {
            case "charge" -> NianShouRules.WINDUP;
            case "dash" -> NianShouRules.DASH;
            case "stun" -> NianShouRules.STUN;
            default -> 0;
        };
    }

    static String key(Skill skill) { return skill.name().toLowerCase(Locale.ROOT); }

    static Component text(String key, Object... args) {
        return Component.translatable("message.sre.nianshou." + key, args);
    }

    private static Item item(Skill skill) {
        return switch (skill) {
            case CLAW -> Items.FLINT;
            case CHARGE -> Items.BLAZE_POWDER;
            case ROAR -> Items.ECHO_SHARD;
            case SHOT, BASH -> TMMItems.NIAN_FIREWORK_GUN;
            case FIRECRACKER -> TMMItems.FIRECRACKER;
        };
    }

    static boolean marked(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().hasUUID(TAG);
    }

    Skill identify(ServerPlayer player, ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!bound(tag, player.getUUID(), round)) return null;
        for (Skill skill : KIT_SKILLS) if (stack.is(item(skill))) return skill;
        return null;
    }

    void give(ServerPlayer player, boolean beast, int safeTicks) {
        var inventory = player.getInventory();
        CompoundTag tag = new CompoundTag();
        tag.putUUID(TAG, round);
        tag.putUUID("Owner", player.getUUID());
        int slot = 0;
        for (Skill skill : KIT_SKILLS) {
            if (skill.beast != beast) continue;
            ItemStack stack = new ItemStack(item(skill));
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            if (skill == Skill.FIRECRACKER) {
                stack.set(DataComponents.MAX_STACK_SIZE, 3);
                stack.setCount(3);
            } else {
                if (skill == Skill.SHOT) writeGun(stack, NianGunState.INITIAL, 0, damage);
                stack.set(DataComponents.ITEM_NAME, text(key(skill)).copy().withStyle(
                        beast ? ChatFormatting.RED : ChatFormatting.GOLD));
                if (safeTicks > 0) player.getCooldowns().addCooldown(stack.getItem(), safeTicks);
            }
            // 不覆盖基础初始化发放的房间钥匙等地图道具。
            ItemStack displaced = inventory.removeItemNoUpdate(slot);
            inventory.setItem(slot++, stack);
            if (!displaced.isEmpty()) inventory.add(displaced);
        }
        inventory.selected = 0;
        player.inventoryMenu.broadcastChanges();
        player.connection.send(new ClientboundSetCarriedItemPacket(0));
        player.sendSystemMessage(text(beast ? "beast_tip" : "hunter_tip"));
        if (safeTicks > 0) player.displayClientMessage(text("safe"), true);
    }

    static void clear(ServerPlayer player, boolean beast) {
        SREItemUtils.clearItem(player, NianShouKit::marked);
        for (Skill skill : KIT_SKILLS) {
            if (skill.beast == beast) player.getCooldowns().removeCooldown(item(skill));
        }
    }
}
