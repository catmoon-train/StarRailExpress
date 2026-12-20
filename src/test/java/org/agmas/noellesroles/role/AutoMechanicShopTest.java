package org.agmas.noellesroles.role;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 汽车修理工商店「可改装轮椅」「两轮车架」每局购买上限的回归测试。
 *
 * <p>上限依赖商店条目的 {@code canBuy} / {@code onBuy} 与 {@code DynamicShopComponent}
 * 的每局购买次数，无法在纯 JVM 单测里构造出真实购买流程，因此按项目既有做法用源码结构断言
 * 锁住关键分支与顺序。</p>
 */
class AutoMechanicShopTest {

    private static final String ROLE_PATH = "src/main/java/org/agmas/noellesroles/game/roles/innocence/auto_mechanic/AutoMechanicRole.java";

    private static String read(String path) throws Exception {
        return Files.readString(Path.of(path));
    }

    /** 轮椅与两轮车架都必须走带次数上限的专用构造，而不是普通 entry(...)。 */
    @Test
    void limitedItemsUseDedicatedEntry() throws Exception {
        String source = read(ROLE_PATH);
        assertTrue(source.contains("public static final int MODULAR_CHAIR_PURCHASE_LIMIT = 3;"),
                "可改装轮椅的每局购买上限不是 3 次");
        assertTrue(source.contains("public static final int BICYCLE_FRAME_PURCHASE_LIMIT = 3;"),
                "两轮车架的每局购买上限不是 3 次");
        int shop = source.indexOf("public List<ShopEntry> getShopEntries()");
        assertTrue(shop > -1, "汽车修理工商店不见了");
        String shopBody = source.substring(shop, source.indexOf("warrantyModuleEntries()", shop));
        assertTrue(shopBody.contains("limitedEntry(ModItems.MODULAR_CHAIR, 25, MODULAR_CHAIR_PURCHASE_LIMIT,"),
                "轮椅商品没有使用带购买上限的条目");
        assertTrue(shopBody.contains("limitedEntry(ModItems.BICYCLE_FRAME, 25, BICYCLE_FRAME_PURCHASE_LIMIT,"),
                "两轮车架没有使用带购买上限的条目");
        assertFalse(shopBody.contains("entry(ModItems.MODULAR_CHAIR"), "轮椅商品仍在用普通 entry(...)，没有购买上限");
        assertFalse(shopBody.contains("entry(ModItems.BICYCLE_FRAME"), "两轮车架仍在用普通 entry(...)，没有购买上限");
        assertTrue(shopBody.contains("\"message.noellesroles.auto_mechanic.modular_chair_limit\""),
                "轮椅商品的失败提示键写错了");
        assertTrue(shopBody.contains("\"message.noellesroles.auto_mechanic.bicycle_frame_limit\""),
                "两轮车架的失败提示键写错了");
    }

    /** 达到上限后购买必须失败并给出原因提示，且不得扣款 / 消耗折扣券。 */
    @Test
    void purchaseIsBlockedWithReasonAtLimit() throws Exception {
        String source = read(ROLE_PATH);
        int start = source.indexOf("private static ShopEntry limitedEntry(");
        assertTrue(start > -1, "缺少带购买上限的条目实现");
        String body = source.substring(start, source.length());
        int canBuy = body.indexOf("public boolean canBuy(Player player)");
        assertTrue(canBuy > -1, "条目没有限制购买次数");
        String canBuyBody = body.substring(canBuy, body.indexOf("public boolean onBuy(Player player)", canBuy));
        int limitCheck = canBuyBody.indexOf("purchasedCount(player) >= maxPurchases");
        assertTrue(limitCheck > -1, "canBuy 没有按每局购买次数拦截");
        assertTrue(limitCheck < canBuyBody.indexOf("return false;"), "次数判定之后必须直接拒绝购买");
        assertTrue(canBuyBody.contains("setFailedMessage(Component.translatable(limitMessageKey, maxPurchases))"),
                "达到上限后没有设置购买失败的原因提示（含上限次数参数）");
        assertTrue(canBuyBody.contains("return super.canBuy(player);"), "未到上限时必须保留原有购买校验");
    }

    /** 只有真正买到手才计入次数，且成功购买要写回每局购买次数。 */
    @Test
    void successfulPurchaseIsCounted() throws Exception {
        String source = read(ROLE_PATH);
        int start = source.indexOf("private static ShopEntry limitedEntry(");
        assertTrue(start > -1, "缺少带购买上限的条目实现");
        String body = source.substring(start, source.length());
        int onBuy = body.indexOf("public boolean onBuy(Player player)");
        assertTrue(onBuy > -1, "条目没有记录购买次数");
        String onBuyBody = body.substring(onBuy, body.indexOf("private String priceKey()", onBuy));
        assertTrue(onBuyBody.contains("if (!super.onBuy(player))"), "必须先完成发放入包再计数，背包满时不能算买过");
        assertTrue(onBuyBody.contains("recordPurchase(priceKey())"), "成功购买没有写回每局购买次数");
        assertTrue(body.contains("DynamicShopComponent.KEY.get(player).getPurchaseCount(priceKey())"),
                "上限判定没有读取每局购买次数");
        assertTrue(body.contains("DynamicShopComponent.keyOf(this.stack())"),
                "购买次数必须按商品价格键读取 / 记录，不能自造键");
    }

    /** 购买失败提示三语齐全。 */
    @Test
    void limitMessageExistsInAllLanguages() throws Exception {
        for (String lang : List.of("zh_cn", "zh_tw", "en_us")) {
            String langFile = read("src/main/resources/assets/noellesroles/lang/" + lang + ".json");
            assertTrue(langFile.contains("\"message.noellesroles.auto_mechanic.modular_chair_limit\""),
                    lang + " 缺少可改装轮椅购买上限提示");
            assertTrue(langFile.contains("\"message.noellesroles.auto_mechanic.bicycle_frame_limit\""),
                    lang + " 缺少两轮车架购买上限提示");
        }
    }
}
