package org.agmas.noellesroles.wheelchair.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.wheelchair.*;
import org.lwjgl.glfw.GLFW;

final class RotationScreen extends Screen {
    final WheelchairModuleEntity root;
    final float original;
    float angle;
    private double lastX = Double.NaN;
    RotationScreen(WheelchairModuleEntity root) {
        super(Component.translatable("chair.rotate_help"));
        this.root = root;
        var module = root.getItem().get(ModDataComponentTypes.CHAIR_MODULE);
        original = angle = module == null ? 0 : module.rotation();
    }
    boolean affects(WheelchairModuleEntity part) {
        return part == root || part.chair() == root.chair() && part.slot().startsWith(root.slot()+"/");
    }
    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        if (!Double.isNaN(lastX)) angle = net.minecraft.util.Mth.wrapDegrees(angle+(float)(x-lastX));
        lastX=x;
        g.drawCenteredString(font,title,width/2,height-34,0xffffff);
        g.drawCenteredString(font,Math.round(angle)+"°",width/2,height-20,0xffffff);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key == GLFW.GLFW_KEY_R) { angle=0; return true; }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button != 1) return false;
        ClientPlayNetworking.send(new ChairManagement.Request(root.getId(),0,"rotate","",Float.toString(angle)));
        onClose();
        return true;
    }
    @Override public boolean isPauseScreen() { return false; }
}
