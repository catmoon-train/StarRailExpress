package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** 角色战衣附着于玩家原骨架；预览复用同一批几何体，不修改玩家皮肤。 */
final class AgentRenderer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("starrailexpress",
            "textures/entity/disguise/disguise_skin_white.png");
    private static final EnumMap<Agent, Suit> MODELS = new EnumMap<>(Agent.class);
    private static final int INK = 0xff182233, STEEL = 0xff42566e, SILVER = 0xffd6e5f0, TEAM = 0;
    private static final int ALLY = TeamSight.BLUE, FOE = 0xffff283e;
    private enum Joint { HEAD, BODY, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG }
    private record Panel(ModelPart model, int tint, boolean glow) {}

    private AgentRenderer(PlayerRenderer parent) { super(parent); }
    static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerRenderer player) helper.register(new AgentRenderer(player));
        });
    }
    @Override public void render(PoseStack ps, MultiBufferSource out, int light, AbstractClientPlayer player,
                                 float swing, float stride, float partial, float age, float yaw, float pitch) {
        var local = Minecraft.getInstance().player;
        if (!BreachClient.active() || local == null || player.isSpectator() || player.isInvisible()) return;
        var data = BreachClient.lineup.getCompound(player.getStringUUID());
        if (!data.getBoolean("locked")) return;
        int team = BreachClient.lineup.getCompound(local.getStringUUID()).getInt("team");
        Agent agent = Agent.values()[data.getInt("agent")];
        var suit = MODELS.computeIfAbsent(agent, Suit::new);
        boolean enemy = data.getInt("team") != team;
        suit.draw(ps, out, light, getParentModel(), enemy ? FOE : ALLY, false);
        if (enemy) suit.draw(ps, out, LightTexture.FULL_BRIGHT, getParentModel(), 0x52ff142c, false);
    }

    static void preview(GuiGraphics g, Agent agent, int x, int y, float size, float yaw, boolean portrait) {
        PoseStack ps = g.pose();
        ps.pushPose();
        try {
            ps.translate(x, y, 120);
            ps.scale(size, size, -size);
            ps.mulPose(Axis.XP.rotationDegrees(-7));
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            ps.translate(0, portrait ? .25 : -.46, 0);
            MODELS.computeIfAbsent(agent, Suit::new).draw(ps, g.bufferSource(), LightTexture.FULL_BRIGHT, null, ALLY, portrait);
        } finally { ps.popPose(); }
    }

    static void previews(GuiGraphics g, Runnable draw) {
        g.flush();
        Lighting.setupForEntityInInventory();
        try { draw.run(); g.flush(); }
        finally { Lighting.setupFor3DItems(); }
    }

    private static final class Suit {
        private final EnumMap<Joint, List<Panel>> parts = new EnumMap<>(Joint.class);
        private final int accent;
        private Joint joint;
        Suit(Agent agent) {
            accent = agent.color;
            // 哑光外壳与自发光条分色，远看也能区分同定位角色。
            int shell = switch (agent) {
                case JETSTREAM -> 0xff29637a;
                case ECHO -> 0xff384b87;
                case FROST -> 0xff9bbad1;
                case BLOOM -> 0xff39786e;
                case VOLT -> 0xff925321;
                case MIRAGE -> 0xff523e74;
                case ANCHOR -> 0xff873f35;
                case PULSE -> 0xff414372;
                case LATTICE -> 0xff803e65;
                case VORTEX -> 0xff683c88;
            };
            joint = Joint.HEAD;
            box(INK, 0,-4,0, 9.2f,9.2f,9.2f);
            box(shell, 0,-7.4f,0, 9.5f,2.8f,9.5f);
            box(0xff081725, 0,-4.6f,-4.6f, 9.35f,3.4f,.8f);
            visor(agent);
            box(STEEL, 0,-1.6f,-4.8f, 4.1f,2.5f,1);
            box(TEAM, 0,-1.6f,-5.35f, 2,.5f,.25f);
            for (int s : new int[]{-1, 1}) {
                box(SILVER, 3.65f*s,-2.1f,-4.7f, 1.3f,1.8f,.7f);
                box(accent, 4.6f*s,-4,0, .7f,2.7f,2.3f);
            }
            joint = Joint.BODY;
            box(INK,0,6,0, 8.7f,12.7f,4.8f);
            box(shell,0,3,-2.4f, 8.9f,5.5f,1);
            box(TEAM,0,2.2f,-3, 5,.7f,.4f);
            fin(INK,0,4.2f,-3, 2,2,.4f,.7854f);
            fin(accent,0,4.2f,-3.25f, 1.2f,1.2f,.28f,.7854f);
            for (int i=0;i<3;i++) box(STEEL,0,6.4f+i,-2.48f, 6-i,.65f,.45f);
            box(STEEL,0,10,0, 9.1f,1.5f,5.5f);
            box(SILVER,0,10,-2.9f, 2,1.7f,.5f);
            box(TEAM,0,3,2.65f, 6,1,.6f);
            for (int s : new int[]{-1, 1}) {
                joint = Joint.BODY;
                fin(STEEL,s*3.42f,.96f,-2.97f, 1.35f,3,.55f,-s*.48f);
                box(shell,s*3,10.45f,-2.84f, 2.2f,2.6f,.82f);
                box(INK,s*3,10,-3.32f, 1.85f,.45f,.25f);
                joint = s > 0 ? Joint.LEFT_ARM : Joint.RIGHT_ARM;
                box(INK,s,4,0, 4.8f,12.6f,4.8f);
                box(shell,s,-.4f,0, 5.2f,4.1f,5.2f);
                box(TEAM,s,1,0, 5.3f,.8f,5.3f);
                box(STEEL,s,5,0, 4.95f,3.35f,5);
                box(accent,s,6.8f,0, 5,.74f,5.1f);
                box(shell,s,8.5f,-2.4f, 3.35f,1.8f,.55f);
                joint = s > 0 ? Joint.LEFT_LEG : Joint.RIGHT_LEG;
                box(INK,0,6,0, 4.4f,12.4f,4.7f);
                box(STEEL,0,6,-2.4f, 3.7f,3,.7f);
                box(shell,0,6,-2.84f, 2.9f,2,.4f);
                box(STEEL,s*2.24f,2,0, .58f,3.5f,3.25f);
                box(accent,0,9.5f,0, 4.55f,.7f,5);
                box(STEEL,0,11,0, 4.55f,2.4f,5.2f);
            }
            signature(agent);
        }
        // 头像与场内共用面甲，保留下颌的队色识别灯。
        private void visor(Agent agent) {
            switch (agent) {
                case ECHO -> {
                    box(STEEL,-1.75f,-4.55f,-5.1f, 3.6f,3,.6f);
                    box(accent,-1.75f,-4.55f,-5.5f, 2.55f,2.2f,.42f);
                    box(INK,-1.75f,-4.55f,-5.78f, 1.22f,1.1f,.25f);
                    for (int i=0;i<3;i++) box(accent,1.1f+i,-4.55f,-5.12f, .55f,2.1f-i*.55f,.45f);
                }
                case MIRAGE -> {
                    box(accent,0,-4.44f,-5.13f, 6.9f,.4f,.42f);
                    fin(SILVER,0,-5.45f,-5.32f, 1.56f,1.56f,.5f,.7854f);
                    fin(accent,0,-5.45f,-5.64f, 1,1,.22f,.7854f);
                }
                case PULSE -> {
                    int[] wave = {1,2,4,2,1,3,5,2,1};
                    for (int i=0;i<wave.length;i++) box(accent,(i-4)*.88f,-4.6f,-5.16f, .58f,wave[i]*.5f,.4f);
                }
                case VORTEX -> {
                    for (int i=0;i<8;i++) {
                        float a = i*.7854f;
                        fin(accent,1.5f*(float)Math.sin(a),-4.6f-1.5f*(float)Math.cos(a),-5.2f, 1.25f,.51f,.42f,a);
                    }
                    box(SILVER,0,-4.6f,-5.32f, .85f,.85f,.5f);
                }
                default -> {
                    for (int s : new int[]{-1,1}) switch (agent) {
                        case JETSTREAM -> {
                            fin(accent,2*s,-4.6f,-5.2f, 3.95f,.84f,.45f,-s*.32f);
                            fin(SILVER,3.4f*s,-4.97f,-5.47f, .68f,1.38f,.28f,-s*.32f);
                        }
                        case FROST -> {
                            fin(accent,2*s,-4.7f,-5.13f, 3.6f,1.66f,.42f,-s*.14f);
                            fin(SILVER,1.75f*s,-4.7f,-5.44f, .55f,2.16f,.28f,s*.38f);
                        }
                        case BLOOM -> {
                            box(accent,2*s,-4.45f,-5.16f, 2.5f,1.95f,.4f);
                            box(INK,2*s,-4.04f,-5.46f, 1.23f,1.24f,.28f);
                        }
                        case VOLT -> {
                            fin(accent,2.56f*s,-4.95f,-5.18f, 2.82f,.95f,.4f,-s*.4f);
                            fin(accent,1.14f*s,-4.1f,-5.23f, 1.5f,.84f,.43f,-s*.92f);
                        }
                        case ANCHOR -> {
                            box(accent,2*s,-4.64f,-5.15f, 3.37f,.7f,.4f);
                            for (int i=0;i<3;i++) box(INK,s*(1.7f+i),-4.64f,-5.44f, .3f,1.7f,.28f);
                        }
                        case LATTICE -> {
                            fin(accent,2*s,-4.5f,-5.16f, 3.22f,.57f,.41f,s*.61f);
                            fin(accent,2*s,-4.5f,-5.21f, 3.22f,.57f,.45f,-s*.61f);
                        }
                    }
                }
            }
        }
        private void signature(Agent agent) {
            for (int s : new int[]{-1,1}) {
                joint = Joint.HEAD;
                switch (agent) {
                    case JETSTREAM -> {
                        fin(accent,s*4,-8,2, 1,5,2,-.55f*s);
                        fin(SILVER,s*4.85f,-5,1, .72f,1.5f,8,-.23f*s);
                        joint = s>0?Joint.LEFT_ARM:Joint.RIGHT_ARM;
                        for (int i=0;i<2;i++) fin(accent,s,3.95f+i*1.28f,-2.62f, 3,.53f,.36f,-s*.35f);
                        joint = Joint.BODY;
                        fin(SILVER,s*5,3,3.6f, 1.6f,10,1.6f,.56f*s);
                        fin(accent,s*5,5,3.5f, .8f,8,1.8f,.56f*s);
                    }
                    case ECHO -> {
                        box(SILVER,s*5,-4,0, 1.6f,4,4);
                        box(accent,s*5.9f,-4,0, .5f,2.8f,2.8f);
                        box(INK,s*5,-8,1, .6f,s>0?7:4,.6f);
                        box(accent,s*5,s>0?-11.5f:-10,1, 1,1,1);
                        joint = Joint.BODY;
                        box(STEEL,s*2.4f,5,3.14f, 3,8,1.4f);
                        for (int i=0;i<3;i++) box(accent,s*2.4f,5+i*1.2f,3.96f, 2.36f-i*.58f,.55f,.38f);
                    }
                    case FROST -> {
                        fin(SILVER,s*2,-9,0, 2,4,6,.28f*s);
                        fin(accent,s*2.1f,-9.24f,-3.08f, .65f,3.34f,.42f,.28f*s);
                        joint = s>0?Joint.LEFT_ARM:Joint.RIGHT_ARM;
                        fin(SILVER,s*2.9f,-1,0, 1.55f,5.2f,5.48f,.33f*s);
                        joint = Joint.BODY;
                        for (int i=0;i<3;i++) fin(i==1?SILVER:accent,s*(3+i),2+i,3.5f, 1.2f,8-i,1.5f,.35f*s);
                    }
                    case BLOOM -> {
                        fin(accent,s*2,-9,1, 2,4,2,.85f*s);
                        fin(SILVER,s*3.82f,-7.95f,-3, 1.48f,3.6f,2.15f,1.05f*s);
                        box(accent,s*3.91f,-2,-5.18f, .9f,.92f,.45f);
                        joint = Joint.BODY;
                        box(SILVER,s*3,6,3.5f, 2,8,2);
                        box(accent,s*3,6,4.5f, 1.5f,5,1);
                        box(accent,s*3,4,-3, 2.4f,.7f,.4f);
                        box(accent,s*3,4,-3, .7f,2.4f,.4f);
                    }
                    case VOLT -> {
                        for (int i=0;i<3;i++) fin(i==1?SILVER:accent,s,-9-i*.4f,3-i*2, 1,3,1.5f,s*.28f);
                        joint = Joint.BODY;
                        fin(accent,s*2.88f,5.3f,-3, .58f,4.15f,.4f,.42f*s);
                        fin(SILVER,s*2.65f,8,-2.83f, .72f,2.58f,.4f,-.6f*s);
                        joint = s>0?Joint.LEFT_LEG:Joint.RIGHT_LEG;
                        fin(accent,s*2,8,2, 1,6,1.2f,s*.3f);
                    }
                    case MIRAGE -> {
                        box(0xff392950,s*4.5f,-4,1, 1.45f,10,8);
                        box(accent,s*2,-7,-5, 3.8f,.5f,.6f);
                        fin(0xff674683,s*3.5f,-1.62f,-5.2f, 2.6f,3.67f,.5f,s*.44f);
                        fin(accent,s*4.24f,-1.55f,-5.58f, .42f,3.35f,.32f,s*.44f);
                        joint = Joint.BODY;
                        fin(0xff453659,s*2.6f,10,3.6f, 4.6f,18,1,-s*.11f);
                        fin(accent,s*4.5f,10,4, .6f,17,.6f,-s*.11f);
                    }
                    case ANCHOR -> {
                        box(SILVER,s*3,-7.4f,0, 1.4f,3.6f,10);
                        box(STEEL,s*3.38f,-1.94f,-5.09f, 2,2.83f,1.2f);
                        for (int i=0;i<2;i++) box(INK,s*3.38f,-2.5f+i,-5.78f, 1.52f,.48f,.32f);
                        joint = s>0?Joint.LEFT_ARM:Joint.RIGHT_ARM;
                        box(STEEL,s*1.4f,0,0, 6,6,6);
                        box(accent,s*4.5f,0,0, .6f,5,5);
                        box(TEAM,s*1.4f,0,-3, 4,1,.6f);
                    }
                    case PULSE -> {
                        for (int i=0;i<3;i++) box(i==1?accent:STEEL,s*(4.96f+i*.51f),-4.74f,0, .6f,5-i,3.8f-i);
                        joint = Joint.BODY;
                        for (int i=0;i<4;i++) box(i%2==0?accent:SILVER,s*3,2+i*2,3.5f, 3,1,2);
                    }
                    case LATTICE -> {
                        box(STEEL,s*2.8f,-7,0, 6,1,12);
                        box(accent,s*2.8f,-7.6f,0, 5.6f,.4f,10);
                        box(SILVER,s*5.19f,-4.64f,-3.2f, .32f,4.28f,.32f);
                        fin(accent,s*5.19f,-2.28f,-3.2f, 1.21f,1.21f,.68f,.7854f);
                        joint = Joint.BODY;
                        fin(accent,s*1.8f,6,3.5f, 1,11,1,-s*.45f);
                        fin(SILVER,s*1.8f,6,3.6f, 1,11,1,s*.45f);
                    }
                    case VORTEX -> {
                        joint = Joint.BODY;
                        for (int i=0;i<8;i++) {
                            double angle = (i+.5)*Math.PI/8;
                            fin(i%2==0?accent:SILVER,(float)Math.sin(angle)*s*7,1-(float)Math.cos(angle)*7,4,
                                    2.55f,1.2f,1,(float)angle*s);
                        }
                        joint = Joint.HEAD;
                        fin(accent,s*2,-8.5f,-4.8f,1,3,1,-s*.7f);
                        fin(SILVER,s*3.25f,-6.56f,-5.07f, 3.16f,.58f,.5f,s*.37f);
                        joint = s>0?Joint.LEFT_ARM:Joint.RIGHT_ARM;
                        for (int i=0;i<2;i++) fin(accent,s,3.14f+i*1.53f,0, 5.16f,.45f,5.25f,s*.16f);
                    }
                }
            }
        }
        private void box(int tint,float x,float y,float z,float w,float h,float d) { fin(tint,x,y,z,w,h,d,0); }
        private void fin(int tint,float x,float y,float z,float w,float h,float d,float roll) {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("panel", CubeListBuilder.create().texOffs(0,0)
                    .addBox(-w/2,-h/2,-d/2,w,h,d), PartPose.offsetAndRotation(x,y,z,0,0,roll));
            ModelPart part = LayerDefinition.create(mesh,64,64).bakeRoot().getChild("panel");
            parts.computeIfAbsent(joint,k -> new ArrayList<>()).add(new Panel(part,tint,tint==TEAM || tint==accent));
        }
        void draw(PoseStack ps, MultiBufferSource out, int light, PlayerModel<AbstractClientPlayer> model,
                  int team, boolean portrait) {
            // 红色叠层只用普通深度测试的自发光材质，不进原版穿墙描边通道。
            boolean highlight = (team >>> 24) != 255;
            VertexConsumer vertices = out.getBuffer(highlight ? RenderType.entityTranslucentEmissive(WHITE, false)
                    : RenderType.entityCutoutNoCull(WHITE));
            for (var entry : parts.entrySet()) {
                Joint bone = entry.getKey();
                if (portrait && bone != Joint.HEAD) continue;
                ps.pushPose();
                if (model != null) {
                    ModelPart joint = switch (bone) {
                        case HEAD -> model.head;
                        case BODY -> model.body;
                        case LEFT_ARM -> model.leftArm;
                        case RIGHT_ARM -> model.rightArm;
                        case LEFT_LEG -> model.leftLeg;
                        case RIGHT_LEG -> model.rightLeg;
                    };
                    joint.translateAndRotate(ps);
                    // 局内头部由 ModelPart 变换缩放，不能再乘一次。
                } else switch (bone) {
                    case LEFT_ARM, RIGHT_ARM -> {
                        int sign = bone == Joint.LEFT_ARM ? 1 : -1;
                        ps.translate(sign*5f/16,2f/16,0);
                        ps.mulPose(Axis.ZP.rotationDegrees(-sign*9));
                    }
                    case LEFT_LEG, RIGHT_LEG -> ps.translate(bone==Joint.LEFT_LEG?.13:-.13,.75,0);
                    default -> { }
                }
                if (model == null && bone == Joint.HEAD && !portrait) {
                    float scale = org.agmas.noellesroles.game.modes.breach.BreachNet.HEAD_SCALE;
                    ps.scale(scale, scale, scale);
                }
                for (var part : entry.getValue()) part.model.render(ps, vertices, part.glow ? LightTexture.FULL_BRIGHT : light,
                        OverlayTexture.NO_OVERLAY, highlight || part.tint == TEAM ? team : part.tint);
                ps.popPose();
            }
        }
    }
}
