package io.wifi.starrailexpress.settlement.client;

import io.wifi.starrailexpress.settlement.SettlementSnapshot;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 漫画分镜的纯计算层：语义、镜头、排版共用同一时钟，不依赖客户端注册表。 */
public final class SettlementPresentation {
    public static final int POSTER_TICKS=118;
    public static final int ENTRANCE_START=POSTER_TICKS+26, ENTRANCE_TICKS=30, ENTRANCE_STAGGER=6;
    public static final int ENTRANCE_END=ENTRANCE_START+ENTRANCE_TICKS+ENTRANCE_STAGGER;
    public static final double ENTRANCE_HEIGHT=3.8;
    public static final int MAX_NAME_MARKERS=3, NAME_MARKER_WIDTH=78, NAME_MARKER_HEIGHT=12;
    public enum Action { STILL, PURCHASE, INTERACT, STRIKE, THROW, CAST, TRANSFORM }
    public enum Category { PURCHASE, INTERACTION, CONFLICT, CHANGE, STORY }
    public record Cue(int tick, UUID primary, UUID secondary, Category category) { }
    /** 海报结束后才推进舞台入场，供帷幕和扩展皮肤共用。 */
    public static double stageTime(double time) { return Math.max(0,time-POSTER_TICKS); }
    public static double curtainOpen(double time) { return smooth((time-POSTER_TICKS-8)/44); }
    public record Frame(double time, double detail, double hero, double impact, double orbit,
                        double roll, UUID primary, UUID secondary, Category category, boolean closing) { }
    public record Rect(double x, double y, double w, double h) {
        public double right() { return x + w; }
        public double bottom() { return y + h; }
        public double cx() { return x + w / 2; }
        public double cy() { return y + h / 2; }
        public boolean overlaps(Rect other) {
            return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
        }
        public Rect grow(double pad) { return new Rect(x - pad, y - pad, w + pad * 2, h + pad * 2); }
        public boolean contains(Rect r) { return r.x >= x && r.y >= y && r.right() <= right() && r.bottom() <= bottom(); }
    }
    public record Layout(int width, int height, float ui, Rect safe, Rect caption, Rect identity, Rect data, boolean stacked) { }
    public record HeroLayout(Rect portrait, Rect info, boolean stacked) { }
    public record HeroText(Rect award, Rect name, Rect role, Rect score, Rect breakdown, Rect victory,
                           float roleScale, float victoryScale, float scoreScale) { }
    public record Motion(double windup, double hit, double recover) { }
    public record Bounds(double x0, double y0, double z0, double x1, double y1, double z1) {
        public Bounds union(Bounds b) {
            return new Bounds(Math.min(x0, b.x0), Math.min(y0, b.y0), Math.min(z0, b.z0),
                    Math.max(x1, b.x1), Math.max(y1, b.y1), Math.max(z1, b.z1));
        }
        public Bounds blend(Bounds b, double t) {
            return new Bounds(lerp(t,x0,b.x0),lerp(t,y0,b.y0),lerp(t,z0,b.z0),
                    lerp(t,x1,b.x1),lerp(t,y1,b.y1),lerp(t,z1,b.z1));
        }
        public Vector3d center() { return new Vector3d((x0+x1)/2, (y0+y1)/2, (z0+z1)/2); }
        public List<Vector3d> corners() {
            List<Vector3d> result = new ArrayList<>(8);
            for (int i = 0; i < 8; i++) result.add(new Vector3d((i&1)==0?x0:x1,(i&2)==0?y0:y1,(i&4)==0?z0:z1));
            return result;
        }
    }
    public record Camera(Vector3d eye, Vector3d look, double fov, double roll) { }

    private SettlementPresentation() { }

    public static Action action(String type) {
        if (type == null) return Action.STILL;
        return switch (type) {
            case "STORE_BUY" -> Action.PURCHASE;
            case "TASK_COMPLETE", "DOOR_LOCK", "DOOR_UNLOCK", "DOOR_OPEN", "DOOR_CLOSE", "LOCKPICK_ATTEMPT",
                    "DOOR_PRY", "DOOR_SEAL", "BOMB_DEFUSE", "ITEM_USED" -> Action.INTERACT;
            case "PLAYER_KILL", "ARMOR_BREAK", "TRAP_TRIGGERED", "ROPE_PULL" -> Action.STRIKE;
            case "GRENADE_THROWN", "BOMB_DETONATE" -> Action.THROW;
            case "SKILL_RELEASE", "PLAYER_POISONED" -> Action.CAST;
            case "CHANGE_ROLE", "PLAYER_REVIVAL", "DISGUISE" -> Action.TRANSFORM;
            default -> Action.STILL;
        };
    }

    public static Category category(String type) {
        return switch (action(type)) {
            case PURCHASE -> Category.PURCHASE;
            case INTERACT -> Category.INTERACTION;
            case STRIKE, THROW, CAST -> Category.CONFLICT;
            case TRANSFORM -> Category.CHANGE;
            default -> Category.STORY;
        };
    }

    /** 只预编排关键镜头，所有事件仍按原时间线播放；镜头间隔至少 40 tick，且优先保底最帅高潮事件。 */
    public static List<Cue> cues(SettlementSnapshot snapshot) {
        List<Cue> result = new ArrayList<>();
        int climaxIdx = SettlementComic.selectFeature(snapshot, null).climaxEventIndex();
        int last = -1000;
        for (int i = 0; i < snapshot.events().size(); i++) {
            var event = snapshot.events().get(i);
            Category category = category(event.type());
            int tick = SettlementSnapshot.INTRO_TICKS + i * snapshot.eventTicks();
            if (category != Category.CONFLICT && category != Category.CHANGE) continue;
            boolean isClimax = i == climaxIdx;
            if (tick - last < 40) {
                if (!isClimax || result.isEmpty()) continue;
                int prevLast = result.size() >= 2 ? result.get(result.size() - 2).tick() : -1000;
                if (tick - prevLast < 40) continue;
                result.remove(result.size() - 1);
            }
            // 优先聚焦仍站立的胜者，后台目标最多作为第二构图点，不飞向空中的尸体。
            UUID primary = winner(snapshot, event.source()) ? event.source()
                    : winner(snapshot, event.target()) ? event.target() : snapshot.mvp();
            UUID secondary = winner(snapshot, event.target()) ? event.target() : null;
            if (primary == null) continue;
            result.add(new Cue(tick, primary, primary.equals(secondary) ? null : secondary, category));
            last = tick;
        }
        return List.copyOf(result);
    }

    private static boolean winner(SettlementSnapshot snapshot, UUID id) {
        return id != null && snapshot.actors().stream().anyMatch(a -> a.winner() && a.id().equals(id));
    }

    /** 职业信息只跟随当前事件两人；无参与者时回落焦点/MVP，不随总人数扩展。 */
    public static List<UUID> identityActors(SettlementSnapshot snapshot,Frame frame,SettlementSnapshot.Event event) {
        List<UUID> result=new ArrayList<>(2);
        if(event!=null) {
            addIdentity(result,snapshot,event.source(),2,false);
            addIdentity(result,snapshot,event.target(),2,false);
        }
        if(result.isEmpty()) {
            addIdentity(result,snapshot,frame.primary(),2,false);
            addIdentity(result,snapshot,frame.secondary(),2,false);
        }
        if(result.isEmpty()) addIdentity(result,snapshot,snapshot.mvp(),2,false);
        return List.copyOf(result);
    }

    /** 场上仅显示 MVP 与事件参与胜者的姓名，最多三个，不再逐人展示职业面板。 */
    public static List<UUID> nameActors(SettlementSnapshot snapshot,Frame frame,SettlementSnapshot.Event event) {
        if(frame.hero()>.01 || frame.closing()) return List.of();
        List<UUID> result=new ArrayList<>(MAX_NAME_MARKERS);
        addIdentity(result,snapshot,snapshot.mvp(),MAX_NAME_MARKERS,true);
        for(UUID id:identityActors(snapshot,frame,event)) addIdentity(result,snapshot,id,MAX_NAME_MARKERS,true);
        return List.copyOf(result);
    }

    private static void addIdentity(List<UUID> result,SettlementSnapshot snapshot,UUID id,int limit,boolean winnersOnly) {
        if(id==null || result.size()>=limit || result.contains(id)) return;
        if(snapshot.actors().stream().anyMatch(a -> a.id().equals(id) && (!winnersOnly || a.winner()))) result.add(id);
    }

    public static Frame frame(SettlementSnapshot snapshot, List<Cue> cues, double time) {
        boolean closing = time >= snapshot.durationTicks() - 80;
        double hero = smooth(time/14) * (1-smooth((time-POSTER_TICKS+16)/16));
        double detail = time < 320 ? hero : .94;
        UUID primary = snapshot.mvp(), secondary = null;
        Category category = Category.STORY;
        double impact = pulse(time,ENTRANCE_END,13)*.55 + pulse(time,18,16)*.90;
        double st = stageTime(time);
        double orbit = time < POSTER_TICKS ? -.14
                : time < SettlementSnapshot.INTRO_TICKS
                ? -.21 * (1 - smooth(st / 58)) + .055 * smooth((st - 28) / 36) * (1 - smooth((st - 132) / 56))
                : 0;
        double roll = -.018*hero;
        // 二分查找，不在每帧遍历大量回放。
        int low = 0, high = cues.size();
        while (low < high) { int mid = (low+high)>>>1; if (cues.get(mid).tick() <= time) low=mid+1; else high=mid; }
        if (time >= 320 && low > 0) {
            Cue cue = cues.get(low-1);
            double age = time-cue.tick();
            double active = 1-smooth((age-25)/14);
            if (active > 0) {
                primary = cue.primary(); secondary = cue.secondary(); category = cue.category();
                detail = lerp(easeOut((age-4)/6)*active, .94, 1);
                orbit = .15*((low&1)==0?1:-1)*easeOut(age/8)*active;
                impact = category == Category.CONFLICT ? pulse(time,cue.tick()+7,11)*.85 : 0;
                roll = orbit*.22;
            }
        }
        if (closing) { detail *= 1-smooth((time-snapshot.durationTicks()+80)/24); impact=0; roll=0; }
        return new Frame(time, detail, hero, impact, orbit, roll, primary, secondary, category, closing);
    }

    /** 海报使用单独构图，不受阵容人数影响；窄屏把文字移到下方。 */
    public static HeroLayout heroLayout(int width,int height) {
        boolean stacked=width/(double)Math.max(1,height)<1.4 || width<420;
        return stacked ? new HeroLayout(new Rect(width*.14,height*.045,width*.80,height*.60),
                new Rect(width*.07,height*.655,width*.86,height*.31),true)
                : new HeroLayout(new Rect(width*.43,height*.045,width*.56,height*.94),
                new Rect(width*.055,height*.25,width*.36,height*.64),false);
    }

    /** 最终分数独占大字轨道，明细放在分数下方，避免和姓名、职业挤在同一行。 */
    public static HeroText heroText(HeroLayout poster, float ui) {
        Rect r = poster.info();
        if (poster.stacked()) {
            Rect role = new Rect(r.x, r.y + r.h * .22, r.w, r.h * .13);
            Rect score = new Rect(r.x, r.y + r.h * .37, r.w, r.h * .28);
            Rect victory = new Rect(r.x, r.y + r.h * .86, r.w, r.h * .13);
            return new HeroText(new Rect(r.x, r.y, r.w, r.h * .10),
                    new Rect(r.x, r.y + r.h * .11, r.w, r.h * .10), role, score,
                    new Rect(r.x, r.y + r.h * .66, r.w, r.h * .18), victory,
                    (float) Math.min(1.12 * ui, role.h / 9), (float) Math.min(1.12 * ui, victory.h / 9),
                    (float) Math.min(3.2 * ui, score.h / 9));
        }
        Rect role = new Rect(r.x, r.y + r.h * .30, r.w, r.h * .10);
        Rect score = new Rect(r.x, r.y + r.h * .42, r.w, r.h * .24);
        Rect victory = new Rect(r.x, r.y + r.h * .90, r.w, r.h * .09);
        return new HeroText(new Rect(r.x, r.y, r.w, r.h * .12),
                new Rect(r.x, r.y + r.h * .15, r.w, r.h * .12), role, score,
                new Rect(r.x, r.y + r.h * .68, r.w, r.h * .18), victory,
                (float) Math.min(1.35 * ui, role.h / 9), (float) Math.min(1.25 * ui, victory.h / 9),
                (float) Math.min(4.6 * ui, score.h / 9));
    }

    /** 近景屏风只在纵向升起，位置不依赖当前焦点，切换人物不再拖动整块背板。 */
    public static double backdropRise(double detail) {
        return -3.75*(1-smooth((detail-.40)/.28));
    }

    /** 冲突手势先后拉、再快速到位并停一拍；不会把一个正弦波当成所有动作。 */
    public static Motion motion(Action action,double age) {
        boolean conflict=action==Action.STRIKE||action==Action.THROW||action==Action.CAST;
        if(!conflict) return new Motion(0,smooth(age/6)*(1-smooth((age-13)/9)),smooth((age-14)/8));
        return new Motion(smooth(age/4)*(1-smooth((age-6)/2)),
                easeOut((age-6)/3)*(1-smooth((age-13)/9)),smooth((age-14)/8));
    }

    public static double easeOut(double value) {double t=1-clamp(value,0,1);return 1-t*t*t;}

    /** 正文字号固定，旁白高度按行数增长并封顶，超出部分由调用方裁剪滚动。 */
    public static Layout layout(int width, int height, boolean hero, boolean replay, int lines) {
        float ui = (float) clamp(Math.min(width/720.0, height/405.0), .72, 1.5);
        double margin = Math.max(10, 22*ui), top = (hero||replay?32:62)*ui, footer = 22*ui;
        double captionW = Math.min(width-margin*2, 580*ui);
        double captionH = replay ? Math.min(height*.16, (24+Math.max(1, lines)*12)*ui) : 0;
        Rect caption = new Rect((width-captionW)/2, height-footer-captionH, captionW, captionH);
        double identityW=Math.min(width-margin*2,420*ui),identityH=18*ui;
        Rect identity=new Rect((width-identityW)/2,
                (replay?caption.y-5*ui:height-footer)-identityH,identityW,identityH);
        boolean stacked = width/(double)Math.max(1,height) < 1.4 || width < 420;
        double dataW = stacked ? Math.min(width-margin*2, 300*ui) : Math.min(width*.30, 220*ui);
        double dataH = (stacked ? 82 : 140)*ui;
        Rect data = new Rect(stacked ? (width-dataW)/2 : margin,
                stacked ? height-footer-dataH : height*.30, dataW, dataH);
        double safeLeft = hero && !stacked ? data.right()+18*ui : margin;
        double safeBottom = hero && stacked ? data.y-12*ui : hero ? height-footer-8*ui : identity.y-8*ui;
        return new Layout(width,height,ui,new Rect(safeLeft,top,width-margin-safeLeft,
                Math.max(30,safeBottom-top)),caption,identity,data,stacked);
    }

    /** 镜头和渲染共用吊线入场高度，避免按落地包围盒拍摄还在上空的人物。 */
    public static double winnerLift(double time, int order) {
        return ENTRANCE_HEIGHT*(1-smooth((time-ENTRANCE_START-Math.min(ENTRANCE_STAGGER,Math.max(0,order)))/ENTRANCE_TICKS));
    }

    public static Bounds winnerBounds(double x, double z, int order, double time) {
        double y = winnerLift(time, order);
        return new Bounds(x-.82,y,z-.65,x+.82,y+2.5,z+.65);
    }

    /** 以八个包围盒角点在机位基底中的范围拟合取景；道具、皇冠和双臂均由调用方纳入包围盒。 */
    public static Camera camera(Bounds bounds, Layout layout, Frame frame) {
        double aspect = layout.width/(double)layout.height;
        double pitch = lerp(frame.detail, .055, -.020), yaw = frame.orbit;
        Vector3d forward = new Vector3d(Math.sin(yaw)*Math.cos(pitch),-Math.sin(pitch),Math.cos(yaw)*Math.cos(pitch));
        Vector3d right = new Vector3d(forward).cross(0,1,0).normalize();
        Vector3d up = new Vector3d(right).cross(forward).normalize();
        Vector3d center = bounds.center();
        double extentX=0,extentY=0,depth=0;
        for (Vector3d corner : bounds.corners()) {
            Vector3d d=corner.sub(center);
            extentX=Math.max(extentX,Math.abs(d.dot(right)));
            extentY=Math.max(extentY,Math.abs(d.dot(up)));
            depth=Math.max(depth,Math.abs(d.dot(forward)));
        }
        // 取消大片职业面板预留，人物更充分填充实际安全画格。
        double safeW=layout.safe.w/layout.width*.90, safeH=layout.safe.h/layout.height*.86;
        double fov=lerp(frame.detail,40,30), tan=Math.tan(Math.toRadians(fov/2));
        double distance=Math.max(3.3,depth+Math.max(extentX/(tan*aspect*safeW),extentY/(tan*safeH)));
        double maxDistance=Math.min(14.0,(center.z+13.5)/forward.z);
        if (distance > maxDistance) {
            distance=maxDistance;
            tan=Math.max(extentX/(Math.max(.5,distance-depth)*aspect*safeW),extentY/(Math.max(.5,distance-depth)*safeH));
            fov=Math.min(128,Math.toDegrees(2*Math.atan(tan))); tan=Math.tan(Math.toRadians(fov/2));
        }
        double sx=(layout.safe.cx()/layout.width-.5)*2*distance*tan*aspect;
        double sy=(layout.safe.cy()/layout.height-.5)*2*distance*tan;
        Vector3d look=new Vector3d(center).fma(-sx,right).fma(sy,up);
        Vector3d eye=new Vector3d(look).fma(-distance,forward);
        if (eye.y < SettlementBackdropRenderer.FLOOR_Y + .25) {
            double minPitch = Math.asin(clamp((SettlementBackdropRenderer.FLOOR_Y + .25 - center.y) / Math.max(.5, distance), -.5, .5));
            pitch = Math.max(pitch, minPitch + .04);
            forward = new Vector3d(Math.sin(yaw)*Math.cos(pitch),-Math.sin(pitch),Math.cos(yaw)*Math.cos(pitch));
            right = new Vector3d(forward).cross(0,1,0).normalize();
            up = new Vector3d(right).cross(forward).normalize();
            extentX=0; extentY=0; depth=0;
            for (Vector3d corner : bounds.corners()) {
                Vector3d d=corner.sub(center);
                extentX=Math.max(extentX,Math.abs(d.dot(right)));
                extentY=Math.max(extentY,Math.abs(d.dot(up)));
                depth=Math.max(depth,Math.abs(d.dot(forward)));
            }
            tan = Math.tan(Math.toRadians(fov/2));
            distance = Math.max(3.3,depth+Math.max(extentX/(tan*aspect*safeW),extentY/(tan*safeH)));
            maxDistance = Math.min(14.0,(center.z+13.5)/forward.z);
            if (distance > maxDistance) {
                distance=maxDistance;
                tan=Math.max(extentX/(Math.max(.5,distance-depth)*aspect*safeW),extentY/(Math.max(.5,distance-depth)*safeH));
                fov=Math.min(128,Math.toDegrees(2*Math.atan(tan))); tan=Math.tan(Math.toRadians(fov/2));
            }
            sx=(layout.safe.cx()/layout.width-.5)*2*distance*tan*aspect;
            sy=(layout.safe.cy()/layout.height-.5)*2*distance*tan;
            look=new Vector3d(center).fma(-sx,right).fma(sy,up);
            eye=new Vector3d(look).fma(-distance,forward);
        }
        return new Camera(eye,look,fov,frame.roll);
    }

    /** 在脸部、其他名签及字幕之外寻找侧签位置；没有位置时让低优先级标签退出。 */
    public static Rect placeLabel(double anchorX, double anchorY, double width, double height,
                                  Rect screen, List<Rect> obstacles, double gap, boolean side) {
        for (int row=0;row<10;row++) {
            double dy=(row==0?0:((row+1)/2)*(row%2==1?-1:1))*(height+gap);
            double[] xs=side ? new double[]{anchorX+gap,anchorX-width-gap} : new double[]{anchorX-width/2,anchorX+gap,anchorX-width-gap};
            for (double x:xs) {
                Rect r=new Rect(clamp(x,screen.x,Math.max(screen.x,screen.right()-width)),anchorY-height/2+dy,width,height);
                if (screen.contains(r) && obstacles.stream().noneMatch(o -> r.grow(gap*.35).overlaps(o))) return r;
            }
        }
        return null;
    }

    public static double scroll(double age, double duration, double contentHeight, double visibleHeight) {
        return Math.max(0,contentHeight-visibleHeight)*smooth((age-3)/Math.max(1,duration-7));
    }
    public static double smooth(double t) { t=clamp(t,0,1);return t*t*(3-2*t); }
    public static double pulse(double time,double start,double duration) {return time<start?0:1-smooth((time-start)/duration);}
    public static double clamp(double v,double min,double max) {return Math.max(min,Math.min(max,v));}
    public static double lerp(double t,double a,double b) {return a+(b-a)*t;}
}
