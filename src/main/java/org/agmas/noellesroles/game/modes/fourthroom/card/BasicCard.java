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

package org.agmas.noellesroles.game.modes.fourthroom.card;
import io.wifi.utils.SreI18n;

import org.agmas.noellesroles.game.modes.fourthroom.game.FourthRoomGameManager;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public enum BasicCard implements Card {
    DEATH("death") {
        @Override
        public boolean isInstantOnDraw() {
            return true;
        }

        @Override
        public void onDraw(FourthRoomGameManager manager, UUID playerId, CardInstance instance) {
            manager.inflictCardDamage(playerId, playerId, "death_card");
        }

        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            return false;
        }
    },
    CLEANSE("cleanse") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            manager.shuffleDiscardIntoDeck(playerId);
            return true;
        }
    },
    BOTTOM_DRAW("bottom_draw") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            manager.drawCards(playerId, 1, true);
            return true;
        }
    },
    SEIZE("seize") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            return manager.stealRandomCard(playerId, targetId);
        }
    },
    SKIP("skip") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            // 跳过卡牌立即跳过当前玩家的回合，不摸牌
            return manager.skipCurrentTurn(playerId);
        }
    },
    VETO("veto") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            if (manager.hasCardInHand(targetId, "veto")) {
                manager.removeCardFromHand(targetId, "veto");
                manager.logPlayerRoomAction(playerId, "card", SreI18n.tr("sre.auto.9cf8d0e6afeb"), SreI18n.tr("sre.auto.3b3aa15e5394"), manager.playerName(targetId), "");
            } else {
                manager.drawCards(targetId, 1, false);
                manager.logPlayerRoomAction(playerId, "card", SreI18n.tr("sre.auto.9cf8d0e6afeb"), SreI18n.tr("sre.auto.0c25aba263fb"), manager.playerName(targetId), "");
            }
            return true;
        }
    },
    POINT_KILL("point_kill") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            manager.addExtraTurns(targetId, 1);
            return true;
        }
    },
    DISMANTLE("dismantle") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            return manager.dismantleRandomCard(targetId);
        }
    },
    PEEK("peek") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            manager.peekTopCards(playerId, 3);
            return true;
        }
    },
    LIFE("life") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            // 命格卡不能主动打出，只能在死亡牌触发时被动使用
            return false;
        }
    },
    COPY("copy") {
        @Override
        public boolean play(FourthRoomGameManager manager, UUID playerId, @Nullable UUID targetId, CardInstance instance) {
            return manager.copyRandomCard(playerId, targetId);
        }
    };

    private final String id;

    BasicCard(String id) {
        this.id = id;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public CardCategory category() {
        return CardCategory.BASIC;
    }
}