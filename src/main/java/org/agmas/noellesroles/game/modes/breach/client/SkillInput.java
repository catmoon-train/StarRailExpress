package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Action;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

/** 使用键由枪、刀和手持装备共用。确认在移动包发出后处理，使用服务端分配的本次装备令牌。 */
final class SkillInput {
    private static final Agent[] AGENTS = Agent.values();
    private static int waitingSlot = -1, waitingTicks, token;
    private static boolean queued, releaseUse;

    static void reset() {
        waitingSlot = -1;
        waitingTicks = token = 0;
        queued = releaseUse = false;
    }

    static boolean occupied() {
        return active() && (waitingSlot >= 0 || token != 0 || state.getInt("casting") > 0 || state.getInt("stun") > 0);
    }

    static boolean usingKey() { return releaseUse; }

    static boolean intercept(int action) {
        if (!active()) return false;
        if (action == 1 && releaseUse) return true;
        if (!occupied()) return false;
        if (action == 1 && (waitingSlot >= 0 || token != 0)) {
            queued = true;
            releaseUse = true;
        }
        return true;
    }

    static void receive(CompoundTag data) {
        int next = data.getInt("prepareToken");
        if (next != token) {
            if (waitingSlot < 0 || next == 0 || data.getInt("prepareSlot") != waitingSlot) queued = false;
            if (next != 0 && waitingSlot == data.getInt("prepareSlot")) waitingSlot = -1;
            token = next;
        }
        if (data.getInt("hp") <= 0 || data.contains("watch") || data.getInt("silenced") > 0
                || data.getInt("stun") > 0 || data.getInt("casting") > 0) {
            waitingSlot = -1;
            queued = false;
        }
    }

    static boolean request(int slot) {
        if (token != 0 && state.getInt("prepareSlot") == slot) {
            queued = false;
            send(Action.HOLSTER, token);
            return true;
        }
        int[] charges = state.getIntArray("charges"), cooldowns = state.getIntArray("cooldowns");
        if (slot >= charges.length || charges[slot] <= 0 || slot < cooldowns.length && cooldowns[slot] > 0
                || state.getInt("silenced") > 0 || state.getInt("casting") > 0 || state.getInt("stun") > 0
                || state.getInt("reload") > 0 || state.getInt("progress") > 0 || waitingSlot >= 0) return false;
        Skill skill = AGENTS[state.getInt("agent")].skills.get(slot);
        queued = false;
        if (skill.prepareTicks() > 0) {
            waitingSlot = slot;
            waitingTicks = 16;
            releaseUse = Minecraft.getInstance().options.keyUse.isDown();
        }
        BioGunClientAnimState.resetAds();
        send(Action.SKILL, slot);
        return true;
    }

    static void tick(Minecraft mc, boolean live) {
        if (!mc.options.keyUse.isDown()) releaseUse = false;
        if (waitingSlot >= 0 && --waitingTicks <= 0) {
            waitingSlot = -1;
            queued = false;
        }
        if (!live || token != 0 && mc.player.getInventory().selected != state.getInt("prepareHand")) {
            queued = false;
            if (token != 0) send(Action.HOLSTER, token);
        } else if (queued && token != 0 && waitingSlot < 0 && state.getInt("prepareLeft") == 0) {
            send(Action.DEPLOY, token);
            queued = false;
        }
    }
}
