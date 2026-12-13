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
import io.wifi.utils.SreI18n;

import java.util.List;
import java.util.Locale;

/** Short, deliberately ordinary lines used sparingly while the body is disguised. */
public final class FakeSteveDialogue {
    private static final List<String> DIRECTED_ROLE_REPLIES = List.of(
            SreI18n.tr("sre.auto.ffb749be63b3"), SreI18n.tr("sre.auto.b42e8dda59c7"), SreI18n.tr("sre.auto.050f18ff8324"), SreI18n.tr("sre.auto.7ba392742dd5"), SreI18n.tr("sre.auto.1e9c72c4b675"),
            SreI18n.tr("sre.auto.4cb39f70690d"), SreI18n.tr("sre.auto.ab83ac16bfe2"), SreI18n.tr("sre.auto.4033a088f6b9"), SreI18n.tr("sre.auto.54fd72ff34c3"), SreI18n.tr("sre.auto.42e4f83c116b"),
            SreI18n.tr("sre.auto.e6c849cbebb1"), SreI18n.tr("sre.auto.e6c64b9630d5"), SreI18n.tr("sre.auto.838c3145c0fc"), SreI18n.tr("sre.auto.e89bd98011b5"));
    private static final List<String> COMMON = List.of(
            "6", "？", SreI18n.tr("sre.auto.eb36a53dd108"), SreI18n.tr("sre.auto.b0940f930a4c"), SreI18n.tr("sre.auto.f190b23b405a"), SreI18n.tr("sre.auto.f55d80cde837"), SreI18n.tr("sre.auto.b5e29179acea"), SreI18n.tr("sre.auto.546fa8b97c83"), SreI18n.tr("sre.auto.c1d746929a55"), SreI18n.tr("sre.auto.d5b347ba776c"),
            SreI18n.tr("sre.auto.ff251c34b3d1"), SreI18n.tr("sre.auto.b9f4b5a85a79"), SreI18n.tr("sre.auto.3ff57b9b98ce"), SreI18n.tr("sre.auto.4e0c71afa9e3"), SreI18n.tr("sre.auto.b0e7c1a5cf75"), SreI18n.tr("sre.auto.b09cdb31a2ba"), SreI18n.tr("sre.auto.60fc8fe6ab93"), SreI18n.tr("sre.auto.031d9a273406"),
            SreI18n.tr("sre.auto.b0d84f68ff9c"), SreI18n.tr("sre.auto.8762359b7481"), SreI18n.tr("sre.auto.a9b5c8778c3d"), SreI18n.tr("sre.auto.0d3503b25b57"), SreI18n.tr("sre.auto.fc004aa367ba"), SreI18n.tr("sre.auto.d8dc96ea9971"), SreI18n.tr("sre.auto.0ebf1fce31bf"), SreI18n.tr("sre.auto.9e23f5f79902"),
            SreI18n.tr("sre.auto.845ae13d3262"), SreI18n.tr("sre.auto.b4980b97bb76"), SreI18n.tr("sre.auto.c8a04fdb6dd4"), SreI18n.tr("sre.auto.2da7257022dd"), SreI18n.tr("sre.auto.7004c2e6d702"), SreI18n.tr("sre.auto.206db372cb38"), SreI18n.tr("sre.auto.9128d29466a2"), SreI18n.tr("sre.auto.6fe5eeec6e09"), SreI18n.tr("sre.auto.f90af0b7729c"),
            SreI18n.tr("sre.auto.c3991c91b24c"), SreI18n.tr("sre.auto.3a3948bf5ccc"), SreI18n.tr("sre.auto.8645e019aafb"), SreI18n.tr("sre.auto.df6f434d8244"), SreI18n.tr("sre.auto.c9d466d32845"), SreI18n.tr("sre.auto.eb629b2480e5"), SreI18n.tr("sre.auto.b3075f8b9f33"), SreI18n.tr("sre.auto.e81661be7434"),
            SreI18n.tr("sre.auto.16a1d46ddd16"), SreI18n.tr("sre.auto.f2f1699767ec"), SreI18n.tr("sre.auto.96dda14b8ac4"), SreI18n.tr("sre.auto.25c243f88070"), SreI18n.tr("sre.auto.27899951f500"), SreI18n.tr("sre.auto.05a3955e14ec"), SreI18n.tr("sre.auto.b84ac611be57"), SreI18n.tr("sre.auto.4736790f81b0"), SreI18n.tr("sre.auto.623ba5269d85"),
            SreI18n.tr("sre.auto.d0e20a6dcc87"), SreI18n.tr("sre.auto.b0aa436a9956"), SreI18n.tr("sre.auto.1c12b67a6d03"), SreI18n.tr("sre.auto.67e3389e8e3b"), SreI18n.tr("sre.auto.3b2f93b07c84"), SreI18n.tr("sre.auto.f5abec1211ed"), SreI18n.tr("sre.auto.0424ac2f12f8"), SreI18n.tr("sre.auto.fa7c48c17b3c"), SreI18n.tr("sre.auto.ac2c8f13c6e6"), SreI18n.tr("sre.auto.2d5aef4f2443"), SreI18n.tr("sre.auto.eaa9c5c2f1ef"),
            SreI18n.tr("sre.auto.2a0fbaf046cb"), SreI18n.tr("sre.auto.7271d083cb16"), SreI18n.tr("sre.auto.97950225538e"), SreI18n.tr("sre.auto.b451a17923de"), SreI18n.tr("sre.auto.bdc2d9c37fae"), SreI18n.tr("sre.auto.5fca7dfa226f"), SreI18n.tr("sre.auto.f41484398503"), SreI18n.tr("sre.auto.d58da1e24c78"), SreI18n.tr("sre.auto.37dd42daa85d"), SreI18n.tr("sre.auto.2d09cb03ed64"),
            SreI18n.tr("sre.auto.5368f618dc01"), SreI18n.tr("sre.auto.6a3689457283"), SreI18n.tr("sre.auto.895afcaff6a6"), SreI18n.tr("sre.auto.fdd1a57dc539"), SreI18n.tr("sre.auto.db66bcfcaf9e"), SreI18n.tr("sre.auto.b26240b978b0"), SreI18n.tr("sre.auto.59ae3b899879"),
            SreI18n.tr("sre.auto.f8dd0bda2731"), SreI18n.tr("sre.auto.3fbfeadc2637"), SreI18n.tr("sre.auto.978d3915d787"), SreI18n.tr("sre.auto.6e1c6757ce63"), SreI18n.tr("sre.auto.4f52e545029c"), SreI18n.tr("sre.auto.873b16966ef2"), SreI18n.tr("sre.auto.6bb37688e168"),
            SreI18n.tr("sre.auto.62a559f3fa77"), SreI18n.tr("sre.auto.163a284640de"), SreI18n.tr("sre.auto.dc5d7454122e"), SreI18n.tr("sre.auto.1112f61dc7eb"), SreI18n.tr("sre.auto.553c3d4656d3"), SreI18n.tr("sre.auto.b42e8dda59c7"), SreI18n.tr("sre.auto.050f18ff8324"), SreI18n.tr("sre.auto.ab83ac16bfe2"),
            SreI18n.tr("sre.auto.94d9ad9ffc76"), SreI18n.tr("sre.auto.34e7d2829866"), SreI18n.tr("sre.auto.d3e31f00a265"), SreI18n.tr("sre.auto.192ebfa9fa36"), SreI18n.tr("sre.auto.41f0d54f6964"), SreI18n.tr("sre.auto.e5e1ef347aae"), SreI18n.tr("sre.auto.78e5c76b71ab"), SreI18n.tr("sre.auto.9c887503df64"),
            SreI18n.tr("sre.auto.bb48cc0c7904"), SreI18n.tr("sre.auto.0cbbe8cd542c"), SreI18n.tr("sre.auto.527992efd97b"), SreI18n.tr("sre.auto.d500f3f58dfe"), SreI18n.tr("sre.auto.3930ad667d00"), SreI18n.tr("sre.auto.439e5b7c50d5"), SreI18n.tr("sre.auto.78cddf2031cd"), SreI18n.tr("sre.auto.eb24d89d70ca"),
            SreI18n.tr("sre.auto.2a2c4feb019f"), SreI18n.tr("sre.auto.b45d8a577476"), SreI18n.tr("sre.auto.aab4b270fbe3"), SreI18n.tr("sre.auto.09b3a1839a18"), SreI18n.tr("sre.auto.50ebc8d4e791"), SreI18n.tr("sre.auto.88a0e38cc558"), SreI18n.tr("sre.auto.427908ca204b"), SreI18n.tr("sre.auto.22bd1a246b10"),
            SreI18n.tr("sre.auto.8ef3559045e5"), SreI18n.tr("sre.auto.2a60bb879184"), SreI18n.tr("sre.auto.4f7a0b520a44"), SreI18n.tr("sre.auto.d205d1e72d0c"), SreI18n.tr("sre.auto.006078a76a86"), SreI18n.tr("sre.auto.f03b8997a318"), SreI18n.tr("sre.auto.cbf25ddcae76"),
            SreI18n.tr("sre.auto.b131bc8719cc"), SreI18n.tr("sre.auto.61126498cea6"), SreI18n.tr("sre.auto.93ea6466bf2c"), SreI18n.tr("sre.auto.1cccdc041c0b"), SreI18n.tr("sre.auto.72dcf2a18e0e"), SreI18n.tr("sre.auto.a55f2712d52a"), SreI18n.tr("sre.auto.f435f98a9491"), SreI18n.tr("sre.auto.af9da3345683"));

    private FakeSteveDialogue() {
    }

    public static int commonPhraseCount() {
        return COMMON.size();
    }

    public static String commonPhrase(int index) {
        return COMMON.get(Math.floorMod(index, COMMON.size()));
    }

    public static String directedRoleReply(int index) {
        return DIRECTED_ROLE_REPLIES.get(Math.floorMod(index, DIRECTED_ROLE_REPLIES.size()));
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
}
