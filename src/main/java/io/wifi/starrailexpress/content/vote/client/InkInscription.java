package io.wifi.starrailexpress.content.vote.client;

import java.util.List;

/** 书法图集的排版索引，离线绘制与游戏共用。只按界面实际显示的全文精确匹配，不按模式 ID 猜标题。 */
public final class InkInscription {
    public static final int COLS = 13, WIDTH = 112, HEIGHT = 480;
    public static final List<String> TITLES = List.of(
            "普通谋杀模式", "生化狂潮", "邪恶战争", "职业轮选模式", "阳光志愿模式", "志愿海选模式", "阳光（黑暗）自选模式", "无限小脑模式",
            "暴民模式", "职业变换模式", "烫手的山芋模式", "躲猫猫模式", "恋人模式", "回声托运站", "鹅鸭杀", "三方会战",
            "蚂蚁大战模式", "轮椅模式", "轮盘赌锦标赛", "游客模式", "赌徒模式", "亡命徒模式", "难民模式", "难民恋人模式",
            "狙击模式", "小偷模式", "传统模式", "分配测试模式", "谋杀模式", "阳光自选模式", "第四房间", "回声托运站（开发中）",
            "黑暗自选模式", "不光明轮抽模式", "单选职业轮选模式", "BP 禁选征召模式", "传包轮抽模式", "白象抢牌轮抽", "暗标竞拍模式",
            "双身份潜伏开局", "代价重随轮抽", "轮椅大战模式", "三项随机模式", "五项随机模式", "诡门酒店 (DOORS)", "棱界爆破",
            "对立双刃", "对立双刃锦标赛", "训练场");
    public static final int ROWS = Math.ceilDiv(TITLES.size(), COLS);
    // 横排图集每格上半是名册宋字，下半是画下楷字。两种字号独立落笔，避免小字缩糊。
    public static final int LIST_EM = 28, CAPTION_EM = 48, LABEL_WIDTH = 576;
    public static final int LABEL_HEIGHT = LIST_EM + CAPTION_EM;
    public static final int LABEL_ROWS = Math.ceilDiv(TITLES.size(), 2);

    public static final String VOTE_SUFFIX = " 票", VOTED_LABEL = "已投票";

    private InkInscription() {}

    /** 资源包改写了量词、间距或语序时，应使用游戏给出的完整译文。 */
    static boolean hasTallyGlyphs(String digits, String translated) {
        if (digits.isEmpty() || !translated.equals(digits + VOTE_SUFFIX)) return false;
        for (int i = 0; i < digits.length(); i++) {
            if (digits.charAt(i) < '0' || digits.charAt(i) > '9') return false;
        }
        return true;
    }

    public static int index(String displayName) {
        return TITLES.indexOf(displayName);
    }

    /** 自定义汉字题签最多两列，单列过密时均分。返回零表示按原文横排后旋转。 */
    static int rows(String name, int pictureHeight) {
        int count = name.codePointCount(0, name.length());
        if (count > 24 || !name.codePoints().allMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN)) {
            return 0;
        }
        int capacity = Math.clamp(pictureHeight * 85 / 900, 7, 12);
        return count <= capacity ? count : Math.ceilDiv(count, 2);
    }

    /** 外语长名只在中间的空格处换行，不拆单词或符号。 */
    static int wordBreak(String name) {
        int mid = name.length() / 2;
        int left = name.lastIndexOf(' ', mid), right = name.indexOf(' ', mid);
        int split = left < 0 || (right >= 0 && right - mid < mid - left) ? right : left;
        return split > 0 && split < name.length() - 1 ? split : -1;
    }
}
