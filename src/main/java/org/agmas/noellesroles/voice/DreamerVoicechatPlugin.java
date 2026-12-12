package org.agmas.noellesroles.voice;

import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.agmas.noellesroles.voice.client.DreamerVoiceClientManager;

/**
 * 注册「梦者」SVC 语音切片录制与空间幻听回放（仅在客户端生效）。
 */
public class DreamerVoicechatPlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return "noellesroles_dreamer_hallucination";
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) {
            return;
        }
        DreamerVoiceClientManager.registerVoicechat(registration);
    }
}
