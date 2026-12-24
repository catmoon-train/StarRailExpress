package io.wifi.starrailexpress.game.modes;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 「统一应用」阶段的修饰符顺序（{@link SREMurderGameMode#applyPriority}）单元测试。
 *
 * <p>互斥冲突由 {@code ModifierOpposingHelper} 按「后到者优先」兜底，所以应用顺序就是冲突时的胜负顺序。
 * 这里锁住三条不变量：
 * <ul>
 * <li>绑定职业补发的修饰符必须晚于同批随机修饰符（否则会被互斥的随机修饰符移除，表现为绑定有概率失效）；</li>
 * <li>自身声明了「绑定修饰符」的来源修饰符要更晚（它在 {@code ModifierAssigned} 里补发出来的修饰符
 * 同样要晚于同批随机修饰符才会赢）；</li>
 * <li>强制修饰符始终最后（强制优先于随机分配与职业绑定修饰符）。</li>
 * </ul>
 */
class ModifierApplyOrderTest {

    private static final UUID PLAYER = UUID.randomUUID();

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static SREModifier modifier(String path) {
        return new SREModifier(
                ResourceLocation.fromNamespaceAndPath("sretest", path),
                0xFFFFFF,
                null,
                null,
                false,
                false);
    }

    @Test
    void boundRoleGrantIsAppliedAfterRandomModifiers() {
        SREModifier random = modifier("order_random");
        SREModifier boundRole = modifier("order_bound_role");
        Set<SREModifier> boundHere = Set.of(boundRole);

        assertEquals(0, SREMurderGameMode.applyPriority(random, PLAYER, boundHere, Map.of()),
                "随机分配的修饰符最先应用");
        assertEquals(1, SREMurderGameMode.applyPriority(boundRole, PLAYER, boundHere, Map.of()),
                "绑定职业补发的修饰符必须晚于随机修饰符应用，否则会被互斥的随机修饰符顶掉");
    }

    @Test
    void bindingSourceIsAppliedAfterBoundRoleGrants() {
        SREModifier boundBySource = modifier("order_bound_by_source");
        SREModifier source = modifier("order_source").addBoundModifier(boundBySource);
        Set<SREModifier> boundHere = Set.of(modifier("order_bound_role"));

        assertEquals(2, SREMurderGameMode.applyPriority(source, PLAYER, boundHere, Map.of()),
                "会补发绑定修饰符的来源要晚于绑定职业补发项，补发出来的修饰符才晚于同批随机修饰符");
        assertEquals(0, SREMurderGameMode.applyPriority(boundBySource, PLAYER, Set.of(), Map.of()),
                "被绑定方本身只是普通修饰符，优先级不因此抬高");
    }

    @Test
    void forcedModifierStaysLast() {
        SREModifier forced = modifier("order_forced").addBoundModifier(modifier("order_forced_bound"));
        Map<SREModifier, List<UUID>> forcedPlayers = Map.of(forced, List.of(PLAYER));

        assertEquals(3, SREMurderGameMode.applyPriority(forced, PLAYER, Set.of(forced), forcedPlayers),
                "强制修饰符优先于随机分配与职业绑定修饰符，必须最后应用");
        assertEquals(2, SREMurderGameMode.applyPriority(forced, UUID.randomUUID(), Set.of(), forcedPlayers),
                "别的玩家的强制分配不应影响本次排序（退回来源修饰符一档）");
    }
}
