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

package org.agmas.noellesroles.game.fake_steve;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * 伪人代替被取代的身体说话时使用的日常台词。
 *
 * <p>这里只保存<b>翻译键</b>与语言无关的字面量，广播时由客户端按各自语言渲染；
 * 不要在服务端解析成文本再发送，否则文本会被服务端语言表固化，
 * 中文客户端也会看到服务端语言（如 en_us）的文本。
 */
public final class FakeSteveDialogue {
    private static final List<Phrase> DIRECTED_ROLE_REPLIES = List.of(
            Phrase.ofKey("sre.auto.ffb749be63b3"), Phrase.ofKey("sre.auto.b42e8dda59c7"), Phrase.ofKey("sre.auto.050f18ff8324"), Phrase.ofKey("sre.auto.7ba392742dd5"), Phrase.ofKey("sre.auto.1e9c72c4b675"),
            Phrase.ofKey("sre.auto.4cb39f70690d"), Phrase.ofKey("sre.auto.ab83ac16bfe2"), Phrase.ofKey("sre.auto.4033a088f6b9"), Phrase.ofKey("sre.auto.54fd72ff34c3"), Phrase.ofKey("sre.auto.42e4f83c116b"),
            Phrase.ofKey("sre.auto.e6c849cbebb1"), Phrase.ofKey("sre.auto.e6c64b9630d5"), Phrase.ofKey("sre.auto.838c3145c0fc"), Phrase.ofKey("sre.auto.e89bd98011b5"));
    private static final List<Phrase> COMMON = List.of(
            Phrase.ofLiteral("6"), Phrase.ofLiteral("？"), Phrase.ofKey("sre.auto.eb36a53dd108"), Phrase.ofKey("sre.auto.b0940f930a4c"), Phrase.ofKey("sre.auto.f190b23b405a"), Phrase.ofKey("sre.auto.f55d80cde837"), Phrase.ofKey("sre.auto.b5e29179acea"), Phrase.ofKey("sre.auto.546fa8b97c83"), Phrase.ofKey("sre.auto.c1d746929a55"), Phrase.ofKey("sre.auto.d5b347ba776c"),
            Phrase.ofKey("sre.auto.ff251c34b3d1"), Phrase.ofKey("sre.auto.b9f4b5a85a79"), Phrase.ofKey("sre.auto.3ff57b9b98ce"), Phrase.ofKey("sre.auto.4e0c71afa9e3"), Phrase.ofKey("sre.auto.b0e7c1a5cf75"), Phrase.ofKey("sre.auto.b09cdb31a2ba"), Phrase.ofKey("sre.auto.60fc8fe6ab93"), Phrase.ofKey("sre.auto.031d9a273406"),
            Phrase.ofKey("sre.auto.b0d84f68ff9c"), Phrase.ofKey("sre.auto.8762359b7481"), Phrase.ofKey("sre.auto.a9b5c8778c3d"), Phrase.ofKey("sre.auto.0d3503b25b57"), Phrase.ofKey("sre.auto.fc004aa367ba"), Phrase.ofKey("sre.auto.d8dc96ea9971"), Phrase.ofKey("sre.auto.0ebf1fce31bf"), Phrase.ofKey("sre.auto.9e23f5f79902"),
            Phrase.ofKey("sre.auto.845ae13d3262"), Phrase.ofKey("sre.auto.b4980b97bb76"), Phrase.ofKey("sre.auto.c8a04fdb6dd4"), Phrase.ofKey("sre.auto.2da7257022dd"), Phrase.ofKey("sre.auto.7004c2e6d702"), Phrase.ofKey("sre.auto.206db372cb38"), Phrase.ofKey("sre.auto.9128d29466a2"), Phrase.ofKey("sre.auto.6fe5eeec6e09"), Phrase.ofKey("sre.auto.f90af0b7729c"),
            Phrase.ofKey("sre.auto.c3991c91b24c"), Phrase.ofKey("sre.auto.3a3948bf5ccc"), Phrase.ofKey("sre.auto.8645e019aafb"), Phrase.ofKey("sre.auto.df6f434d8244"), Phrase.ofKey("sre.auto.c9d466d32845"), Phrase.ofKey("sre.auto.eb629b2480e5"), Phrase.ofKey("sre.auto.b3075f8b9f33"), Phrase.ofKey("sre.auto.e81661be7434"),
            Phrase.ofKey("sre.auto.16a1d46ddd16"), Phrase.ofKey("sre.auto.f2f1699767ec"), Phrase.ofKey("sre.auto.96dda14b8ac4"), Phrase.ofKey("sre.auto.25c243f88070"), Phrase.ofKey("sre.auto.27899951f500"), Phrase.ofKey("sre.auto.05a3955e14ec"), Phrase.ofKey("sre.auto.b84ac611be57"), Phrase.ofKey("sre.auto.4736790f81b0"), Phrase.ofKey("sre.auto.623ba5269d85"),
            Phrase.ofKey("sre.auto.d0e20a6dcc87"), Phrase.ofKey("sre.auto.b0aa436a9956"), Phrase.ofKey("sre.auto.1c12b67a6d03"), Phrase.ofKey("sre.auto.67e3389e8e3b"), Phrase.ofKey("sre.auto.3b2f93b07c84"), Phrase.ofKey("sre.auto.f5abec1211ed"), Phrase.ofKey("sre.auto.0424ac2f12f8"), Phrase.ofKey("sre.auto.fa7c48c17b3c"), Phrase.ofKey("sre.auto.ac2c8f13c6e6"), Phrase.ofKey("sre.auto.2d5aef4f2443"), Phrase.ofKey("sre.auto.eaa9c5c2f1ef"),
            Phrase.ofKey("sre.auto.2a0fbaf046cb"), Phrase.ofKey("sre.auto.7271d083cb16"), Phrase.ofKey("sre.auto.97950225538e"), Phrase.ofKey("sre.auto.b451a17923de"), Phrase.ofKey("sre.auto.bdc2d9c37fae"), Phrase.ofKey("sre.auto.5fca7dfa226f"), Phrase.ofKey("sre.auto.f41484398503"), Phrase.ofKey("sre.auto.d58da1e24c78"), Phrase.ofKey("sre.auto.37dd42daa85d"), Phrase.ofKey("sre.auto.2d09cb03ed64"),
            Phrase.ofKey("sre.auto.5368f618dc01"), Phrase.ofKey("sre.auto.6a3689457283"), Phrase.ofKey("sre.auto.895afcaff6a6"), Phrase.ofKey("sre.auto.fdd1a57dc539"), Phrase.ofKey("sre.auto.db66bcfcaf9e"), Phrase.ofKey("sre.auto.b26240b978b0"), Phrase.ofKey("sre.auto.59ae3b899879"),
            Phrase.ofKey("sre.auto.f8dd0bda2731"), Phrase.ofKey("sre.auto.3fbfeadc2637"), Phrase.ofKey("sre.auto.978d3915d787"), Phrase.ofKey("sre.auto.6e1c6757ce63"), Phrase.ofKey("sre.auto.4f52e545029c"), Phrase.ofKey("sre.auto.873b16966ef2"), Phrase.ofKey("sre.auto.6bb37688e168"),
            Phrase.ofKey("sre.auto.62a559f3fa77"), Phrase.ofKey("sre.auto.163a284640de"), Phrase.ofKey("sre.auto.dc5d7454122e"), Phrase.ofKey("sre.auto.1112f61dc7eb"), Phrase.ofKey("sre.auto.553c3d4656d3"), Phrase.ofKey("sre.auto.b42e8dda59c7"), Phrase.ofKey("sre.auto.050f18ff8324"), Phrase.ofKey("sre.auto.ab83ac16bfe2"),
            Phrase.ofKey("sre.auto.94d9ad9ffc76"), Phrase.ofKey("sre.auto.34e7d2829866"), Phrase.ofKey("sre.auto.d3e31f00a265"), Phrase.ofKey("sre.auto.192ebfa9fa36"), Phrase.ofKey("sre.auto.41f0d54f6964"), Phrase.ofKey("sre.auto.e5e1ef347aae"), Phrase.ofKey("sre.auto.78e5c76b71ab"), Phrase.ofKey("sre.auto.9c887503df64"),
            Phrase.ofKey("sre.auto.bb48cc0c7904"), Phrase.ofKey("sre.auto.0cbbe8cd542c"), Phrase.ofKey("sre.auto.527992efd97b"), Phrase.ofKey("sre.auto.d500f3f58dfe"), Phrase.ofKey("sre.auto.3930ad667d00"), Phrase.ofKey("sre.auto.439e5b7c50d5"), Phrase.ofKey("sre.auto.78cddf2031cd"), Phrase.ofKey("sre.auto.eb24d89d70ca"),
            Phrase.ofKey("sre.auto.2a2c4feb019f"), Phrase.ofKey("sre.auto.b45d8a577476"), Phrase.ofKey("sre.auto.aab4b270fbe3"), Phrase.ofKey("sre.auto.09b3a1839a18"), Phrase.ofKey("sre.auto.50ebc8d4e791"), Phrase.ofKey("sre.auto.88a0e38cc558"), Phrase.ofKey("sre.auto.427908ca204b"), Phrase.ofKey("sre.auto.22bd1a246b10"),
            Phrase.ofKey("sre.auto.8ef3559045e5"), Phrase.ofKey("sre.auto.2a60bb879184"), Phrase.ofKey("sre.auto.4f7a0b520a44"), Phrase.ofKey("sre.auto.d205d1e72d0c"), Phrase.ofKey("sre.auto.006078a76a86"), Phrase.ofKey("sre.auto.f03b8997a318"), Phrase.ofKey("sre.auto.cbf25ddcae76"),
            Phrase.ofKey("sre.auto.b131bc8719cc"), Phrase.ofKey("sre.auto.61126498cea6"), Phrase.ofKey("sre.auto.93ea6466bf2c"), Phrase.ofKey("sre.auto.1cccdc041c0b"), Phrase.ofKey("sre.auto.72dcf2a18e0e"), Phrase.ofKey("sre.auto.a55f2712d52a"), Phrase.ofKey("sre.auto.f435f98a9491"), Phrase.ofKey("sre.auto.af9da3345683"));

    private FakeSteveDialogue() {
    }

    public static int commonPhraseCount() {
        return COMMON.size();
    }

    /** 无需翻译的一组日常台词；返回未解析的组件，由客户端按自身语言渲染。 */
    public static Component commonPhrase(int index) {
        return COMMON.get(Math.floorMod(index, COMMON.size())).component();
    }

    /** 被问及职业时的台词；同样交给客户端渲染。 */
    public static Component directedRoleReply(int index) {
        return DIRECTED_ROLE_REPLIES.get(Math.floorMod(index, DIRECTED_ROLE_REPLIES.size())).component();
    }

    public static boolean isDirectedRoleQuestion(String message) {
        if (message == null) {
            return false;
        }
        String normalized = message.toLowerCase(Locale.ROOT).replace(" ", "");
        return normalized.contains("什么职业") || normalized.contains("啥职业")
                || normalized.contains("什么身份") || normalized.contains("啥身份")
                || normalized.contains("干什么的") || normalized.contains("哪边的")
                || normalized.contains("whatrole") || normalized.contains("yourrole");
    }

    /** 一条伪人台词：翻译键（客户端按自身语言渲染）或语言无关的字面量（如「6」「？」）。 */
    private record Phrase(String key, String literal) {
        static Phrase ofKey(String key) {
            return new Phrase(key, null);
        }

        static Phrase ofLiteral(String literal) {
            return new Phrase(null, literal);
        }

        Component component() {
            return key != null ? Component.translatable(key) : Component.literal(literal == null ? "" : literal);
        }
    }
}
