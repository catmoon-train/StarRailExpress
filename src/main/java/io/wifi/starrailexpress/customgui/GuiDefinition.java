package io.wifi.starrailexpress.customgui;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

/** 数据包界面。界面 ID 只取自文件路径；不接收客户端指定的函数或目标。 */
public final class GuiDefinition {
    private static final Gson GSON = new Gson();
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    String title = "";
    int rows = 3;
    int timeoutTicks = 600;
    boolean requireAlive;
    String requiredTag = "";
    boolean requireSelection;
    String background = "";
    List<Button> buttons = List.of();
    Selector selector;

    static class Action {
        String functionId = "";
        String openGui = "";
        String message = "";
        boolean confirm;
    }

    static final class Button extends Action {
        int slot = -1;
        String icon = "minecraft:paper";
        String label = "";
        String value = "";
        List<String> lore = List.of();
        boolean glint;
        String requiredTag = "";
        String forbidTag = "";
        String requireTargetTag = "";
        String forbidTargetTag = "";
        boolean back;
        boolean cancel;

        boolean visible(java.util.Set<String> owner, java.util.Set<String> target, boolean hasParent) {
            if (back && !hasParent) return false;
            if (!requiredTag.isEmpty() && !owner.contains(requiredTag)) return false;
            if (!forbidTag.isEmpty() && owner.contains(forbidTag)) return false;
            if (target == null) return requireTargetTag.isEmpty() && forbidTargetTag.isEmpty();
            return (requireTargetTag.isEmpty() || target.contains(requireTargetTag))
                    && (forbidTargetTag.isEmpty() || !target.contains(forbidTargetTag));
        }
    }

    static final class Selector extends Action {
        boolean includeSelf;
        boolean aliveOnly = true;
        double radius;
        String targetTag = "";
        boolean lineOfSight;
        boolean nearestFirst;
        boolean carryTarget;
    }

    public static GuiDefinition parse(JsonElement json) {
        GuiDefinition gui = GSON.fromJson(json, GuiDefinition.class);
        check(gui != null && gui.rows >= 1 && gui.rows <= 6, "rows");
        check(gui.timeoutTicks >= 1 && gui.timeoutTicks <= 72000, "timeoutTicks");
        check(gui.title != null && gui.title.length() <= 128 && gui.requiredTag != null, "title/requiredTag");
        check(gui.background.isEmpty() || validId(gui.background), "background");
        check(gui.buttons != null && (!gui.buttons.isEmpty() || gui.selector != null), "buttons/selector");
        var used = new HashSet<Integer>();
        for (Button b : gui.buttons) {
            check(b != null && b.slot >= 0 && b.slot < gui.rows * 9 && used.add(b.slot), "slot");
            check(validId(b.icon) && b.label != null && b.label.length() <= 128, "icon/label");
            check(b.value.matches("[a-zA-Z0-9_.:-]{0,64}") && b.requiredTag != null, "value/requiredTag");
            check(b.lore != null && b.lore.size() <= 10 && b.lore.stream().allMatch(s -> s != null && s.length() <= 256), "lore");
            validate(b);
            check(b.forbidTag != null && b.requireTargetTag != null && b.forbidTargetTag != null, "button tags");
            check(!(b.back && b.cancel) && (!(b.back || b.cancel) || (b.openGui.isEmpty() && b.functionId.isEmpty())), "back/cancel");
        }
        if (gui.selector != null) {
            Selector s = gui.selector;
            check(gui.rows >= 2 && used.stream().allMatch(i -> i >= gui.capacity() && i != gui.capacity() && i != gui.capacity() + 8), "selector slots");
            check(Double.isFinite(s.radius) && s.radius >= 0 && s.radius <= 1024 && s.targetTag != null, "radius/targetTag");
            validate(s);
            check(!s.carryTarget || !s.openGui.isEmpty(), "carryTarget requires openGui");
        }
        return gui;
    }

    public static boolean validId(String id) {
        return id != null && ID.matcher(id).matches() && !id.contains("..") && !id.contains("//");
    }

    int capacity() { return (rows - 1) * 9; }

    private static void validate(Action a) {
        check(a.functionId.isEmpty() || validId(a.functionId), "functionId");
        check(a.openGui.isEmpty() || validId(a.openGui), "openGui");
        check(a.message != null && a.message.length() <= 256, "message");
    }

    private static void check(boolean ok, String field) {
        if (!ok) throw new IllegalArgumentException("无效的界面字段: " + field);
    }
}
