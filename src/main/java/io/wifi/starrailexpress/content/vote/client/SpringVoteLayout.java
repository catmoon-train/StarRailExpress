package io.wifi.starrailexpress.content.vote.client;

/** 新春名册和画卷的绘制与鼠标命中使用相同的 GUI 坐标。 */
public final class SpringVoteLayout {
    private SpringVoteLayout() {}

    public record Box(int x, int y, int w, int h) {
        public int right() { return x + w; }
        public int bottom() { return y + h; }
        public int cx() { return x + w / 2; }
        public int cy() { return y + h / 2; }
        public boolean contains(double mx, double my) {
            return mx >= x && mx < right() && my >= y && my < bottom();
        }
    }

    public static int header(int h) { return Math.clamp(h / 5, 50, 106); }

    /** 两个阶段为春联保留一致的边距；小屏的福签只占标题两边。 */
    public record Decorations(Box left, Box right, boolean couplets) {
        int inset() { return couplets ? left.right() + 6 : 0; }
    }

    public static Decorations decorations(int w, int h) {
        boolean full = w >= 570 && w * 10 >= h * 14;
        int size = full ? Math.clamp(h * 7 / 100, 19, 52) : Math.clamp(header(h) / 3, 16, 29);
        int height = full ? size * 8 : size;
        int spread = Math.clamp(h * 2, 960, 1420);
        int x = full ? Math.max(Math.clamp(w / 75, 7, 17), (w - spread) / 2) : 14;
        int y = full ? (h - height) / 2 - h / 28 : Math.max(28, header(h) - size - 4);
        return new Decorations(new Box(x, y, size, height), new Box(w - size - x, y, size, height), full);
    }

    /** first 是名册首行的显示位置，不是服务器选项下标。 */
    public record Modes(int first, int count, int total, int stride, Box list, Box picture, Box caption, Box track) {
        public Box row(int slot) {
            return new Box(list.x, list.y + slot * stride, list.w, stride);
        }

        public int rowAt(double mx, double my) {
            return list.contains(mx, my) ? first + (int) (my - list.y) / stride : -1;
        }

        /** 移动键盘焦点时仅滚动刚好所需的行数，票数刷新不改变首行。 */
        public int reveal(int index) {
            if (count == 0) return 0;
            int target = Math.clamp(index, 0, total - 1);
            return Math.clamp(first, Math.max(0, target - count + 1), Math.min(target, total - count));
        }

        public Box thumb() {
            int size = Math.max(10, track.h * count / Math.max(1, total));
            int offset = first * (track.h - size) / Math.max(1, total - count);
            return new Box(track.x, track.y + offset, track.w, size);
        }

        public int scrollTo(double centerY) {
            int size = thumb().h;
            double fraction = (centerY - track.y - size / 2.0) / Math.max(1, track.h - size);
            return Math.clamp(Math.round(fraction * (total - count)), 0, total - count);
        }
    }

    public static Modes modes(int w, int h, int total, int firstVisible) {
        int top = header(h) + Math.clamp(h / 70, 2, 10);
        int roomH = h - top - Math.clamp(h / 14, 18, 46);
        int roomW = Math.min(1140, w - 2 * (decorations(w, h).inset() + Math.clamp(w / 58, 6, 18)));
        int bodyW = Math.min(roomW, roomH * 5 / 2);
        int bodyH = Math.min(roomH, Math.max(168, bodyW * 2 / 3));
        int x = (w - bodyW) / 2, cy = top + roomH / 2;
        int gap = Math.clamp(bodyW / 32, 8, 24);
        int listW = Math.clamp(bodyW * 31 / 100, 128, 306);
        int count = Math.min(total, Math.max(1, bodyH / 12));
        int first = Math.clamp(firstVisible, 0, total - count);
        int stride = Math.min(Math.clamp(bodyW / 16, 24, 50), bodyH / Math.max(1, count));
        int listH = stride * count;
        Box list = new Box(x, cy - listH / 2, listW, listH);
        Box track = new Box(list.right() + 1, list.y, 5, list.h);

        // 画心始终为 2:1，窄屏让出上下空间，不裁掉左侧题签或右侧景物。
        int paperW = bodyW - listW - gap;
        int captionH = Math.clamp(Math.round(bodyH * .25F), 56, 114);
        int pictureH = Math.min(paperW / 2, bodyH - captionH);
        int cx = x + listW + gap + paperW / 2;
        int y = cy - (pictureH + captionH) / 2;
        Box picture = new Box(cx - pictureH, y, pictureH * 2, pictureH);
        Box caption = new Box(picture.x, picture.bottom(), picture.w, captionH);
        return new Modes(first, count, total, stride, list, picture, caption, track);
    }

    public record Pools(Box list, Box panel) {}

    public static Pools pools(int w, int h) {
        int top = header(h) + 6;
        int available = h - top - Math.clamp(h / 14, 14, 46);
        int height = Math.min(available, 384);
        int width = Math.min(890, w - 2 * (decorations(w, h).inset() + 10));
        int x = (w - width) / 2, y = top + (available - height) / 2;
        int left = Math.clamp(width * 42 / 100, 147, 334);
        int gap = Math.clamp(width / 42, 6, 20);
        return new Pools(new Box(x, y, left, height), new Box(x + left + gap, y, width - left - gap, height));
    }

    public record Maps(int first, int count, int slots, int stride, Box list, Box back, Box next,
                       Box panel, Box gate, Box caption, Box detail, Box submit) {
        public Box row(int slot) { return new Box(list.x, list.y + slot * stride, list.w, stride - 3); }
        public boolean wide() { return detail.x == caption.x; }
        public boolean inWindow(double mx, double my) {
            double dx = mx - gate.cx(), dy = my - gate.cy(), radius = gate.w * .44;
            return dx * dx + dy * dy <= radius * radius;
        }
        public int rowAt(double mx, double my) {
            for (int i = 0; i < count; i++) if (row(i).contains(mx, my)) return first + i;
            return -1;
        }
        public int turn(double mx, double my, int total) {
            if (first > 0 && back.contains(mx, my)) return -slots;
            if (first + count < total && next.contains(mx, my)) return slots;
            return 0;
        }
    }

    public static Maps maps(int w, int h, int total, int focus) {
        int space = h - header(h) - Math.clamp(h / 12, 21, 48);
        int bodyH = Math.min(354, space - Math.clamp(h / 20, 6, 26)), y = header(h) + (space - bodyH) / 2;
        int margin = Math.max(Math.clamp(w / 11, 18, 110), decorations(w, h).inset() * 2 + 12);
        int bodyW = Math.min(872, Math.min(w - margin, bodyH * 5 / 2));
        int x = (w - bodyW) / 2, listW = Math.clamp(bodyW * 26 / 100, 104, 210);
        int gap = Math.clamp(bodyW / 42, 6, 20);
        int navH = bodyH < 200 ? 18 : 23;
        int slots = Math.clamp((bodyH - navH) / 28, 4, 7);
        int first = focus / slots * slots, count = Math.clamp(total - first, 0, slots);
        int stride = (bodyH - navH) / slots;
        Box list = new Box(x, y, listW, slots * stride);
        Box back = new Box(x, y + bodyH - navH, 22, navH);
        Box next = new Box(x + listW - 22, back.y, 22, navH);
        Box panel = new Box(x + listW + gap, y, bodyW - listW - gap, bodyH);
        int pad = Math.clamp(panel.w / 28, 7, 18);
        boolean wide = panel.w >= 350 && bodyH >= 185;
        int size = wide ? Math.min(panel.w * 46 / 100, bodyH - 2 * pad)
                : Math.min(Math.min(panel.w / 3, bodyH / 3), 110);
        Box gate = new Box(panel.x + pad, wide ? panel.cy() - size / 2 : y + pad, size, size);
        int textX = gate.right() + pad, textW = panel.right() - textX - pad;
        int captionH = wide ? Math.clamp(bodyH / 4, 47, 74) : size;
        Box caption = new Box(textX, y + pad, textW, captionH);
        int actionX = wide ? textX : panel.x + pad, actionW = panel.right() - actionX - pad;
        int actionH = Math.clamp(bodyH / 8, 18, 32);
        Box submit = new Box(actionX, panel.bottom() - pad - actionH, actionW, actionH);
        int detailY = caption.bottom() + 6;
        Box detail = new Box(actionX, detailY, actionW, submit.y - detailY - 5);
        return new Maps(first, count, slots, stride, list, back, next, panel, gate, caption, detail, submit);
    }
}
