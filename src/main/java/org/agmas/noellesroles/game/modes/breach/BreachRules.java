package org.agmas.noellesroles.game.modes.breach;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** 每场比赛开始时读取一次，比赛期间保留该快照。时长单位为秒。 */
public record BreachRules(int target, int buy, int live, int fuse, int bonus) {
    static final BreachRules DEFAULT = new BreachRules(7, 25, 100, 45, 500);

    public boolean won(int us, int them) {
        return us >= target && us - them >= 2;
    }

    public boolean overtime(int a, int b) {
        return Math.max(a, b) >= target && Math.min(a, b) >= target - 1;
    }

    public int attack(int round) {
        if (round < target) return 0;
        // 双方同为 target - 1 分时仍由队 1 进攻，下一轮起逐轮交换。
        if (round < 2L * target) return 1;
        return round & 1;
    }

    public boolean reset(int round) {
        return round == 1 || round == target;
    }

    public static BreachRules load(ServerLevel level) {
        return Data.get(level).rules;
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var root = literal("breachconfig").requires(src -> src.hasPermission(2))
                    .then(literal("show").executes(ctx -> show(ctx.getSource(), load(ctx.getSource().getLevel()))))
                    .then(literal("reset").executes(ctx -> update(ctx.getSource(), DEFAULT)));
            for (Setting setting : Setting.values()) {
                root.then(literal(setting.key).then(argument("value", IntegerArgumentType.integer(setting.min, setting.max))
                        .executes(ctx -> {
                            var src = ctx.getSource();
                            int value = IntegerArgumentType.getInteger(ctx, "value");
                            return update(src, load(src.getLevel()).with(setting, value));
                        })));
            }
            dispatcher.register(root);
        });
    }

    private static int update(CommandSourceStack src, BreachRules rules) {
        Data data = Data.get(src.getLevel());
        data.rules = rules;
        data.setDirty();
        return show(src, rules);
    }

    private static int show(CommandSourceStack src, BreachRules rules) {
        src.sendSuccess(() -> Component.literal("爆破配置（新比赛生效）：target=" + rules.target
                + " buy=" + rules.buy + "秒 live=" + rules.live + "秒 fuse=" + rules.fuse + "秒 bonus=" + rules.bonus), false);
        return 1;
    }

    private enum Setting {
        TARGET("target", 2, Integer.MAX_VALUE / 2),
        BUY("buy", 1, Integer.MAX_VALUE / 20),
        LIVE("live", 1, Integer.MAX_VALUE / 20),
        FUSE("fuse", 1, Integer.MAX_VALUE / 20),
        BONUS("bonus", 0, 9000);

        final String key;
        final int min, max;

        Setting(String key, int min, int max) {
            this.key = key;
            this.min = min;
            this.max = max;
        }
    }

    private BreachRules with(Setting setting, int value) {
        return switch (setting) {
            case TARGET -> new BreachRules(value, buy, live, fuse, bonus);
            case BUY -> new BreachRules(target, value, live, fuse, bonus);
            case LIVE -> new BreachRules(target, buy, value, fuse, bonus);
            case FUSE -> new BreachRules(target, buy, live, value, bonus);
            case BONUS -> new BreachRules(target, buy, live, fuse, value);
        };
    }

    static BreachRules read(CompoundTag tag) {
        BreachRules rules = DEFAULT;
        for (Setting setting : Setting.values()) {
            if (!tag.contains(setting.key, Tag.TAG_INT)) continue;
            int value = tag.getInt(setting.key);
            if (value >= setting.min && value <= setting.max) rules = rules.with(setting, value);
        }
        return rules;
    }

    CompoundTag write(CompoundTag tag) {
        tag.putInt(Setting.TARGET.key, target);
        tag.putInt(Setting.BUY.key, buy);
        tag.putInt(Setting.LIVE.key, live);
        tag.putInt(Setting.FUSE.key, fuse);
        tag.putInt(Setting.BONUS.key, bonus);
        return tag;
    }

    private static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(() -> new Data(DEFAULT),
                (tag, registries) -> new Data(BreachRules.read(tag)), null);
        private BreachRules rules;

        private Data(BreachRules rules) {
            this.rules = rules;
        }

        static Data get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(FACTORY, "sre_breach_rules");
        }

        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            return rules.write(tag);
        }
    }
}
