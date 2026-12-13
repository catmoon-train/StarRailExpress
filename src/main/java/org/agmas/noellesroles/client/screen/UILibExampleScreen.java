/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.client.screen;
import io.wifi.utils.SreI18n;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.widget.nodes.AbstractNodeWidget;
import org.agmas.noellesroles.client.widget.nodes.NodeListWidget;
import org.agmas.noellesroles.client.widget.nodes.NodeWidgetFactory;
import org.agmas.noellesroles.client.widget.nodes.ScrollListNodeWidget;

import java.util.Map;

public class UILibExampleScreen extends AbstractPixelScreen {
    Screen parent;

    public UILibExampleScreen() {
        super(Component.empty());
    }

    public UILibExampleScreen(Screen parent) {
        this();
        this.parent = parent;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

    @Override
    protected void init() {
        super.init();
        this.rootNode = NodeWidgetFactory.createDefaultMenuTemplate(0, 0, width, height,
                Component.literal("settings_root"));
        addRenderableWidget(rootNode);
        NodeListWidget rootList = (NodeListWidget) rootNode.getNode(0);
        NodeListWidget typeCardsList = (NodeListWidget) rootList.getNode(0);
        float typeCardHeightPercent = 0.08f;
        float typeCardWidthPercent = 0.18f;

        ScrollListNodeWidget videoSettingsList = NodeWidgetFactory.createDefaultScrollList(0, 0, rootList.getWidth(),
                rootList.getHeight() - typeCardsList.getHeight() - 2,
                Component.literal("video_content_list"));
        NodeWidgetFactory.createDefaultScrollBarOptionWidget(0, 0, width, (int) (height * typeCardHeightPercent),
                Component.literal("test video setting"), videoSettingsList);

        // TODO : 右边不显示进度条的bug
        ScrollListNodeWidget audioSettingsList = NodeWidgetFactory.createDefaultScrollList(0, 0, rootList.getWidth(),
                rootList.getHeight() - typeCardsList.getHeight() - 2,
                Component.literal("audio_content_list"));
        for (int i = 0; i < 20; ++i) {
            NodeWidgetFactory.createDefaultScrollBarOptionWidget(0, 0, width - 50,
                    (int) (height * typeCardHeightPercent),
                    Component.literal("test audio setting"), audioSettingsList);
        }

        NodeWidgetFactory.createDefaultLabelBtn(0, 0,
                (int) (typeCardWidthPercent * width), (int) (typeCardHeightPercent * height),
                Component.literal("VIDEO"),
                typeCardsList, (btn) -> {
                    // warn : 具体列表索引为2，不要随意更改list的内容
                    AbstractNodeWidget lastNode = rootList.getNode(2);
                    if (lastNode != null) {
                        if (!lastNode.equals(videoSettingsList)) {
                            lastNode.removeFromParent();
                            rootList.pushBack(videoSettingsList);
                        }
                    } else
                        rootList.pushBack(videoSettingsList);
                });
        NodeWidgetFactory.createDefaultLabelBtn(0, 0,
                (int) (typeCardWidthPercent * width), (int) (typeCardHeightPercent * height),
                Component.literal("AUDIO"),
                typeCardsList, (btn) -> {
                    AbstractNodeWidget lastNode = rootList.getNode(2);
                    if (lastNode != null) {
                        if (!lastNode.equals(audioSettingsList)) {
                            lastNode.removeFromParent();
                            rootList.pushBack(audioSettingsList);
                        }
                    } else
                        rootList.pushBack(audioSettingsList);
                });
        NodeWidgetFactory.createDefaultLabelBtn(0, 0, 100, 20,
                Component.literal(SreI18n.tr("sre.auto.e047b492089b")), videoSettingsList, btn -> {
                    btn.getNextNodes().getFirst().setMessage(Component.literal(SreI18n.tr("sre.auto.bcaaa9e36645")));
                });
    }

    @Override
    public boolean mouseScrolled(double d, double e, double f, double g) {
        rootNode.mouseScrolled(d, e, f, g);
        return true;
    }

    @Override
    public boolean mouseDragged(double d, double e, int i, double f, double g) {
        rootNode.mouseDragged(d, e, i, f, g);
        return true;
    }

    protected AbstractNodeWidget rootNode;
    protected Map<Component, AbstractNodeWidget> contentLists;
}
