package org.agmas.noellesroles.game.modes.echo.map;
import io.wifi.utils.SreI18n;

import org.agmas.noellesroles.game.modes.echo.rules.EchoRosterPolicy;

import java.util.*;
import java.util.function.Function;

/** 只校验结构和几何约束；真实世界碰撞与路线需单独检查。 */
public final class EchoMapValidator {
    private EchoMapValidator() { }

    /** 按阵营出生点计算连续可支持的人数上限；不代替结构/世界校验。 */
    public static int spawnCapacity(EchoMapConfig map) {
        int capacity = EchoRosterPolicy.MIN_PLAYERS - 1;
        for (int count = EchoRosterPolicy.MIN_PLAYERS; count <= EchoRosterPolicy.MAX_PLAYERS; count++) {
            var profile = EchoRosterPolicy.forPlayerCount(count);
            if (map.carrierSpawns().size() < profile.carriers()
                    || map.interceptorSpawns().size() < profile.interceptors()) break;
            capacity = count;
        }
        return capacity;
    }

    /** 保存/绑定至少检查最低人数档；旧图只检查到自身出生点容量。 */
    public static int validationPlayerLimit(EchoMapConfig map) {
        return Math.max(EchoRosterPolicy.MIN_PLAYERS, spawnCapacity(map));
    }

    public static List<String> validate(EchoMapConfig map, int count) {
        var profile = EchoRosterPolicy.forPlayerCount(count);
        List<String> errors = new ArrayList<>();
        unique(map.beacons(), EchoMapConfig.Beacon::id, "beacons", errors);
        unique(map.crystalNodes(), EchoMapConfig.Node::id, "crystalNodes", errors);
        unique(map.altars(), EchoMapConfig.Point::id, "altars", errors);
        unique(map.supplyCrates(), EchoMapConfig.Crate::id, "supplyCrates", errors);
        unique(map.blackCrystalNodes(), EchoMapConfig.Point::id, "blackCrystalNodes", errors);
        unique(map.blackDropoffs(), EchoMapConfig.Point::id, "blackDropoffs", errors);
        unique(map.coreGate().doors(), EchoMapConfig.Door::id, "coreGate.doors", errors);
        require(map.carrierSpawns().size() >= Math.max(8, profile.carriers()) && map.carrierSpawns().size() <= 128, SreI18n.tr("sre.auto.207fd367f4dd"), errors);
        require(map.interceptorSpawns().size() >= Math.max(2, profile.interceptors()) && map.interceptorSpawns().size() <= 128, SreI18n.tr("sre.auto.f727cfe4fa6e"), errors);
        // brokerSpawns仅保留旧文件兼容；中立复用carrier池，不增加旧图人数限制。
        require(map.brokerSpawns().size() <= 128, SreI18n.tr("sre.auto.f7bdd2263a03"), errors);
        require(map.altars().size() == 3, SreI18n.tr("sre.auto.9fc37c9415aa"), errors);
        require(map.coreGate().doors().size() >= 2, SreI18n.tr("sre.auto.918b6b3b8183"), errors);
        require(map.blackCrystalNodes().size() >= 2 && map.blackDropoffs().size() >= 2, SreI18n.tr("sre.auto.5038f465f193"), errors);
        var beacons = map.beacons().stream().filter(p -> p.minPlayers() <= count).toList();
        require(beacons.size() == profile.beacons(), SreI18n.tr("sre.auto.997e60542d5a"), errors);
        require(beacons.stream().filter(p -> p.region().equals("core")).count() == 1, SreI18n.tr("sre.auto.65cd51ca886d"), errors);
        for (var beacon : beacons) require(map.coreArea().contains(beacon.pos()) == beacon.region().equals("core"), "beacons."+beacon.id()+SreI18n.tr("sre.auto.e63bb322b160"), errors);
        var nodes = map.crystalNodes().stream().filter(p -> p.minPlayers() <= count).toList();
        require(nodes.size() >= (count <= 7 ? 4 : 6), SreI18n.tr("sre.auto.0bae6b011c7f"), errors);
        for (var node : nodes) openPoint(map, node.pos(), "crystalNodes."+node.id(), errors);
        var crates = map.supplyCrates().stream().filter(p -> p.minPlayers() <= count).toList();
        long common = crates.stream().filter(p -> p.quality().equals("COMMON") && p.repeatable()).count();
        long black = crates.stream().filter(p -> p.quality().equals("BLACK_MARKET") && !p.repeatable()).count();
        require(common >= (count <= 7 ? 6 : count == 8 ? 8 : 10), SreI18n.tr("sre.auto.abf5b2ce41c8"), errors);
        require(black >= 2, SreI18n.tr("sre.auto.367c94efcd63"), errors);
        for (var crate : crates) {
            if (crate.quality().equals("COMMON")) {
                require(crate.repeatable(), SreI18n.tr("sre.auto.f5dcda73c7d8")+crate.id(), errors);
                openPoint(map,crate.pos(),"supplyCrates."+crate.id(),errors);
            } else {
                require(!crate.repeatable() && map.coreArea().contains(crate.pos()), SreI18n.tr("sre.auto.24e90fc68e25")+crate.id(), errors);
                require(!blocked(map,crate.pos()),SreI18n.tr("sre.auto.95acbd4cd634")+crate.id(),errors);
            }
        }
        for (var point : map.altars()) openPoint(map,point.pos(),"altars."+point.id(),errors);
        for (var point : map.blackCrystalNodes()) openPoint(map,point.pos(),"blackCrystalNodes."+point.id(),errors);
        for (var point : map.blackDropoffs()) openPoint(map,point.pos(),"blackDropoffs."+point.id(),errors);
        openPoint(map,map.brokerExit().pos(),"brokerExit",errors);
        List<EchoMapConfig.Spawn> others = new ArrayList<>(map.carrierSpawns());
        for (var spawn : others) openPoint(map,spawn.pos(),"spawn",errors);
        for (var wolf : map.interceptorSpawns()) {
            openPoint(map,wolf.pos(),"interceptorSpawn",errors);
            for (var other : others) require(wolf.pos().distanceTo(other.pos()) >= 24, SreI18n.tr("sre.auto.fa667e5c790b"),errors);
        }
        List<EchoMapConfig.Spawn> spawns = new ArrayList<>(others);
        spawns.addAll(map.interceptorSpawns());
        for (int a = 0; a < spawns.size(); a++) for (int b = a + 1; b < spawns.size(); b++) {
            var first = spawns.get(a);
            var second = spawns.get(b);
            require(Math.abs(first.x() - second.x()) >= 0.6 || Math.abs(first.z() - second.z()) >= 0.6
                    || Math.abs(first.y() - second.y()) >= 1.8, SreI18n.tr("sre.auto.9ce2d42d861f"), errors);
        }
        pairDistance(beacons.stream().map(EchoMapConfig.Beacon::pos).toList(),24,"beacons",errors);
        pairDistance(map.altars().stream().map(EchoMapConfig.Point::pos).toList(),20,"altars",errors);
        List<EchoMapConfig.Box> doorBoxes = new ArrayList<>();
        for (var door : map.coreGate().doors()) doorBoxes.add(door.volume());
        doorBoxes.add(map.evacuation().doorVolume());
        require(doorBoxes.stream().allMatch(EchoMapConfig.Box::integral),SreI18n.tr("sre.auto.9cd02307eb19"),errors);
        require(doorBoxes.stream().mapToDouble(EchoMapConfig.Box::volume).sum() <= 1024,SreI18n.tr("sre.auto.83bc773a90ed"),errors);
        for (int a=0;a<doorBoxes.size();a++) for(int b=a+1;b<doorBoxes.size();b++) {
            require(!doorBoxes.get(a).intersects(doorBoxes.get(b)),SreI18n.tr("sre.auto.79f0832c4c50"),errors);
        }
        for (var door : map.coreGate().doors()) require(!door.volume().intersects(map.evacuation().zone()),SreI18n.tr("sre.auto.677cb7be5941"),errors);
        require(!map.evacuation().doorVolume().intersects(map.evacuation().zone()),SreI18n.tr("sre.auto.eed62cfffbd4"),errors);
        var free = map.coreGate().freeExit();
        require(map.coreArea().contains(free.controlPos()),SreI18n.tr("sre.auto.58d33d3a50f0"),errors);
        openPoint(map,free.outsideSafe().pos(),"freeExit.outsideSafe",errors);
        openPoint(map,map.evacuation().outsideSafe().pos(),"evacuation.outsideSafe",errors);
        openPoint(map,map.evacuation().exitDropAnchor(),"evacuation.exitDropAnchor",errors);
        return List.copyOf(errors);
    }

    private static boolean blocked(EchoMapConfig map, EchoMapConfig.Vec pos) {
        return map.evacuation().zone().contains(pos) || map.evacuation().doorVolume().contains(pos)
                || map.coreGate().doors().stream().anyMatch(d -> d.volume().contains(pos));
    }
    private static void openPoint(EchoMapConfig map, EchoMapConfig.Vec point, String field, List<String> errors) {
        require(!map.coreArea().contains(point) && !blocked(map,point),field+SreI18n.tr("sre.auto.508625951592"),errors);
    }
    private static void pairDistance(List<EchoMapConfig.Vec> points, int minimum, String field, List<String> errors) {
        for(int a=0;a<points.size();a++) for(int b=a+1;b<points.size();b++) {
            require(points.get(a).distanceTo(points.get(b))>=minimum,field+SreI18n.tr("sre.auto.8bc14f010ad7"),errors);
        }
    }
    private static <T> void unique(List<T> entries, Function<T,String> id, String field, List<String> errors) {
        require(entries.size()<=128,field+SreI18n.tr("sre.auto.dfa1f9e10df8"),errors);
        Set<String> seen = new HashSet<>();
        for(T entry:entries) require(seen.add(id.apply(entry)),field+SreI18n.tr("sre.auto.2d651bb6ed6a")+id.apply(entry),errors);
    }
    private static void require(boolean valid, String message, List<String> errors) { if(!valid) errors.add(message); }
}
