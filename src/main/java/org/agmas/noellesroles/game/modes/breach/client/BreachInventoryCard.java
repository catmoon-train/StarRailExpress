package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.breach.BreachNet;

import java.util.ArrayList;
import java.util.List;

/**
 * 背包界面左上角的爆破角色卡：给出当前角色与三个技能的按键、名称、说明和剩余次数。
 * 只读客户端已同步的状态，不额外发起网络请求；未在爆破对局中时返回 null。
 */
public final class BreachInventoryCard {
    public record Skill(String key, Component name, Component hint, int charges) {}
    public record Card(int color, Component title, Component role, List<Skill> skills) {}

    private BreachInventoryCard() {}

    /** 未在爆破对局中时返回 null，让背包界面回落到原本的职业介绍卡。 */
    public static Card current() {
        if (!BreachClient.active()) return null;
        int agent = BreachClient.state.getInt("agent");
        BreachNet.Agent[] agents = BreachNet.Agent.values();
        if (agent < 0 || agent >= agents.length) return null;
        var who = agents[agent];
        int[] charges = BreachClient.state.getIntArray("charges");
        List<Skill> skills = new ArrayList<>();
        for (int slot = 0; slot < who.skills.size(); slot++) {
            var skill = who.skills.get(slot);
            skills.add(new Skill(BreachClient.key(slot), Component.translatable(skill.key),
                    Component.translatable(skill.key + ".hint"), slot < charges.length ? charges[slot] : 0));
        }
        return new Card(who.color, Component.translatable("breach.agent." + agent),
                Component.translatable(who.role.key), skills);
    }
}
