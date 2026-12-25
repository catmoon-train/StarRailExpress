package org.agmas.noellesroles.client.motion.ui;

/** 同一帧的绘制和输入共用一份参数。固定顺序：绕支点缩放、旋转，最后平移。 */
public record UiTransform(float pivotX, float pivotY, float dx, float dy,
                          float scaleX, float scaleY, float degrees, float opacity) {
    public record Point(double x, double y) {
        public boolean inside(double left, double top, double width, double height) {
            return x >= left && x <= left + width && y >= top && y <= top + height;
        }
    }

    public static UiTransform around(float x, float y) {
        return new UiTransform(x, y, 0, 0, 1, 1, 0, 1);
    }

    public UiTransform translate(float x, float y) {
        return new UiTransform(pivotX, pivotY, dx + x, dy + y, scaleX, scaleY, degrees, opacity);
    }

    public UiTransform scale(float factor) { return scale(factor, factor); }
    public UiTransform scale(float x, float y) {
        return new UiTransform(pivotX, pivotY, dx, dy, scaleX * x, scaleY * y, degrees, opacity);
    }

    public UiTransform rotate(float angle) {
        return new UiTransform(pivotX, pivotY, dx, dy, scaleX, scaleY, degrees + angle, opacity);
    }

    public UiTransform fade(float factor) {
        return new UiTransform(pivotX, pivotY, dx, dy, scaleX, scaleY, degrees, Math.clamp(opacity * factor, 0f, 1f));
    }

    public boolean visible() { return opacity > 0 && scaleX != 0 && scaleY != 0; }

    /** 逆变换位置。嵌套绘制时由外层向内层逐级还原。 */
    public Point local(double x, double y) {
        Point offset = delta(x - pivotX - dx, y - pivotY - dy);
        return new Point(pivotX + offset.x, pivotY + offset.y);
    }

    /** 拖拽增量不含支点和平移；不可见帧不接受命中。 */
    public Point delta(double x, double y) {
        if (!visible()) return new Point(Double.NaN, Double.NaN);
        if (degrees == 0) return new Point(x / scaleX, y / scaleY);
        double radians = Math.toRadians(degrees);
        double c = Math.cos(radians), s = Math.sin(radians);
        return new Point((x * c + y * s) / scaleX, (y * c - x * s) / scaleY);
    }
}
