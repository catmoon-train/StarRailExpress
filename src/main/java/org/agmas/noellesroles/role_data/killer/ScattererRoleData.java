package org.agmas.noellesroles.role_data.killer;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.anticheat.ClickAntiCheat;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants.DeathReasons;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.morph.MorphApi;
import io.wifi.starrailexpress.training.TrainingRules;
import net.exmo.sre.meeting.MeetingManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.effects.StatusAilmentHandler;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererMotion;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererVisuals;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.ScattererSyncS2CPayload;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/** 散相客的本体、常驻变形、残响与留形扣状态，仅由服务端推进。 */
public final class ScattererRoleData extends SimpleRoleData {
    public static final ResourceLocation SKILL = SRE.id("scatterer_reform");
    public static final ResourceLocation REFORM = Noellesroles.id("scatterer_reform");
    public static final ResourceLocation POSSESSED = Noellesroles.id("scatterer_possessed");
    public static final int SHADOW_TICKS = 400;
    public static final int POSSESSION_TICKS = 69;
    public static final int ECHO_DELAY_TICKS = 60;
    public static final int ECHO_REPLAY_TICKS = 200;
    public static final int FORM_SELF = 0;
    public static final int FORM_SILVERFISH = 1;
    public static final int FORM_PIG = 2;
    public static final int FORM_RABBIT = 3;
    public static final int FORM_CORPSE = 4;
    public static final int FORM_PLAYER = 5;
    private static final String COPY = "sre_scatterer_copy";
    private static final Map<UUID, ScattererRoleData> POSSESSIONS = new HashMap<>();
    private static final Map<ServerLevel, Map<UUID, Purchase>> PURCHASES = new WeakHashMap<>();
    private static final int[] DURATIONS = {120, 160, 200, 240};
    private static final int[] COOLDOWNS = {600, 540, 480, 440};
    public enum Phase { HUMAN, TRANSITION, SCATTER, REFORMING, COLLAPSED, SHADOW }
    private record PoseFrame(Vec3 pos, float yaw, float pitch, int flags) {}
    private static final class Purchase { int count; long nextCore; }
    private Phase phase = Phase.HUMAN;
    private static final int REFORM_TICKS = 12;
    private boolean escapeOnly;
    private long deadline, readyAt, inputAt = -100, lastHit = -100, nextPossess;
    private int totalDuration = 1;
    public int corePurchasedCount;
    private int form, hits, lastSeq, buttons, pendingJump;
    private float side, forward, yaw, pitch;
    private ScattererMotion.State motionState;
    private Vec3 anchor, safe, reformPoint, corpseAnchor;
    private ServerLevel activeLevel;
    private boolean morph, oldGravity;
    private UUID borrowedTarget;
    private final Map<UUID, String> unlocked = new LinkedHashMap<>();
    private final PoseFrame[] history = new PoseFrame[ECHO_DELAY_TICKS + 1];
    private long echoEnds;
    private UUID echoModel;
    private boolean echoWasPlaying;
    private ServerPlayer possessed;
    private Vec3 targetOrigin;
    private long possessionEnd;
    private float targetYaw, targetPitch;
    private int clientCoreCooldownTicks, clientEchoRemainingTicks, clientEchoDelayTicks;

    public ScattererRoleData(RoleDataContext context) { super(context); }

    public static ScattererRoleData get(Player player) {
        return RoleData.getNullable(ScattererRoleData.class, player);
    }

    public static int matchSize(Player player) {
        return Math.max(0, SREGameWorldComponent.KEY.get(player.level()).getPlayerCount());
    }
    public static int corePrice(int count) { return ScattererNeedleRules.price(count); }
    public static int coreCooldown(int count) { return ScattererNeedleRules.cooldownSeconds(count); }
    public static int coreLimit(int count) { return ScattererNeedleRules.purchaseLimit(count); }
    public Map<UUID, String> getUnlocked() { return Collections.unmodifiableMap(unlocked); }
    public Phase phase() { return phase; }
    public boolean escapeOnly() { return escapeOnly; }
    public boolean moving() { return phase != Phase.HUMAN; }
    public boolean shadow() { return phase == Phase.SHADOW; }
    public int activeForm() { return form; }
    public boolean isCorpseInHuman() { return phase == Phase.HUMAN && form == FORM_CORPSE; }
    public int displayedForm() { return form; }
    public @Nullable UUID displayedFace() { return form == FORM_PLAYER ? borrowedTarget : null; }
    public boolean canChooseForm() { return phase == Phase.HUMAN || phase == Phase.SCATTER || phase == Phase.TRANSITION; }
    public int clientCoreCooldownTicks() { return clientCoreCooldownTicks; }
    public int clientEchoRemainingTicks() { return clientEchoRemainingTicks; }
    public int clientEchoDelayTicks() { return clientEchoDelayTicks; }
    public static double landingRange(Player p) { return 5.5 + tier(p); }

    public void tickClientCounters() {
        if (clientCoreCooldownTicks > 0) clientCoreCooldownTicks--;
        if (clientEchoRemainingTicks > 0) clientEchoRemainingTicks--;
        if (clientEchoDelayTicks > 0) clientEchoDelayTicks--;
    }

    public int hitboxForm() {
        return switch (phase) {
            case TRANSITION, SCATTER, REFORMING, COLLAPSED -> 0;
            case HUMAN -> (form >= FORM_SILVERFISH && form <= FORM_CORPSE) ? form : -1;
            case SHADOW -> -1;
        };
    }

    public static boolean possessed(Player player) { return POSSESSIONS.containsKey(player.getUUID()); }
    private static boolean active(Player player) {
        return SREGameWorldComponent.KEY.get(player.level()).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && GameUtils.isPlayerAliveAndSurvival(player);
    }
    private static boolean canAct(ServerPlayer player) {
        return active(player) && !MeetingManager.isActive() && !GameUtils.isTimeFrozen(player.level())
                && !ClickAntiCheat.isLocked(player) && !possessed(player) && !player.isPassenger()
                && !player.hasEffect(ModEffects.USED_BANED) && !StatusAilmentHandler.isIntellectLocked(player);
    }
    private static long now(Player player) { return player.level().getGameTime(); }
    public static int tierForCount(int playerCount) {
        return ScattererNeedleRules.tierForCount(playerCount);
    }

    public static int killCooldownTicks(int playerCount) {
        return ScattererNeedleRules.killCooldownTicks(playerCount);
    }

    private static int tier(Player player) {
        return tierForCount(matchSize(player));
    }
    private static Purchase purchases(ServerPlayer p) {
        return PURCHASES.computeIfAbsent(p.serverLevel(), k -> new HashMap<>())
                .computeIfAbsent(p.getUUID(), k -> new Purchase());
    }
    public boolean canBuyCore(Player p) {
        int count = p instanceof ServerPlayer server ? purchases(server).count : corePurchasedCount;
        return count < coreLimit(matchSize(p));
    }
    public void recordCorePurchase(ServerPlayer p) { corePurchasedCount = ++purchases(p).count; sync(); }

    public static void registerGlobalEvents() {
        OnGameEnd.EVENT.register((level, game) -> {
            PURCHASES.remove(level);
            for (ServerPlayer sp : level.players()) {
                var d = get(sp);
                if (d != null) d.resetCompletely(sp);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer viewer = handler.player;
            for (ServerPlayer other : viewer.serverLevel().players()) {
                if (other == viewer || !active(other)) continue;
                var d = get(other);
                if (d != null) d.syncVisualToViewer(viewer, other);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer sp = handler.player;
            var d = get(sp);
            if (d != null) d.resetCompletely(sp);
            var captor = POSSESSIONS.remove(sp.getUUID());
            if (captor != null) captor.releaseTarget(false);
        });
        // 会议期间玩家 CCA 被冻结，serverTick 里的会议分支执行不到，必须在会议开始事件里把散相状态收回原态。
        MeetingStartEvent.EVENT.register((serverLevel, reporter) -> {
            for (ServerPlayer sp : serverLevel.players()) {
                var d = get(sp);
                if (d != null) d.restoreScatterOnMeeting(sp);
            }
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (killer instanceof ServerPlayer sp) {
                ScattererRoleData data = get(sp);
                if (data != null && victim != sp) {
                    data.unlocked.put(victim.getUUID(), victim.getGameProfile().getName());
                    data.applyKillCooldown(sp);
                    if (REFORM.equals(reason) && data.phase == Phase.HUMAN && active(sp)
                            && SREGameWorldComponent.KEY.get(sp.level()).isRole(sp, ModRoles.SCATTERER)) {
                        data.escapeOnly = true;
                        data.corpseAnchor = null;
                        int duration = DURATIONS[tier(sp)];
                        data.enter(sp, Phase.SCATTER, duration);
                        ScattererVisuals.send(sp, 1, sp.position(), duration);
                    } else {
                        data.sync();
                    }
                }
            }
            var fallen = get(victim);
            if (fallen != null && victim instanceof ServerPlayer sp) fallen.resetCompletely(sp);
            var captor = POSSESSIONS.get(victim.getUUID());
            if (captor != null) captor.releaseTarget(false);
        });
        GameplayExtensionEvents.ALLOW_KILL_ENTRY.register((victim, body, killer, reason, forced) -> {
            if (forced || ruleDeath(reason) || !(victim instanceof ServerPlayer sp) || killer == null || killer == sp) return true;
            var data = get(sp);
            if (data == null || !active(sp)) return true;
            if (data.shadow()) { data.shadowHit(sp); return false; }
            if (data.phase == Phase.COLLAPSED) return false;
            if (data.phase == Phase.SCATTER || data.phase == Phase.REFORMING) return !data.tryCollapse(sp);
            return true;
        });
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            if (!(victim instanceof ServerPlayer sp) || killer == null || killer == sp || GameUtils.isForcedDeathInProgress()) return true;
            var data = get(sp);
            return data == null || !active(sp) || data.allowFatal(sp, killer, reason);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer sp) || !active(sp) || amount <= 0
                    || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
            var data = get(sp);
            if (data == null) return true;
            if (data.moving() && source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) return false;
            if (!(source.getEntity() instanceof Player attacker) || attacker == sp) return true;
            if (data.shadow()) { data.shadowHit(sp); return false; }
            if (data.phase == Phase.COLLAPSED) return false;
            if (data.phase == Phase.SCATTER || data.phase == Phase.REFORMING) return !data.tryCollapse(sp);
            if (amount < sp.getHealth() + sp.getAbsorptionAmount()) return true;
            boolean gun = source.getDirectEntity() != attacker && source.is(DamageTypeTags.IS_PROJECTILE);
            return data.allowFatal(sp, attacker, gun ? DeathReasons.ARROW : DeathReasons.GENERAL_ATTACK);
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
            if (possessed(sp)) return InteractionResult.FAIL;
            var data = get(sp);
            if (data != null && data.shadow()) {
                if (entity instanceof ServerPlayer target) data.possess(sp, target);
                return InteractionResult.FAIL;
            }
            return data != null && data.restrictsItems() ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            var target = entity instanceof ServerPlayer sp ? get(sp) : null;
            if (!level.isClientSide && player instanceof ServerPlayer observer && target != null
                    && target.isCorpseInHuman() && entity.distanceToSqr(player) <= 9 && canAct(observer)) {
                target.requestForm(0, null);
                return InteractionResult.FAIL;
            }
            return blockUse(player, player.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((p, level, hand, hit) -> blockUse(p, p.getItemInHand(hand)) || isCopy(p.getItemInHand(hand))
                ? InteractionResult.FAIL : InteractionResult.PASS);
        UseItemCallback.EVENT.register((p, level, hand) -> blockUse(p, p.getItemInHand(hand))
                ? InteractionResultHolder.fail(p.getItemInHand(hand)) : InteractionResultHolder.pass(p.getItemInHand(hand)));
        AttackBlockCallback.EVENT.register((p, level, hand, pos, dir) -> blockUse(p, ItemStack.EMPTY)
                ? InteractionResult.FAIL : InteractionResult.PASS);
        ItemGameplayEvents.ALLOW_KNIFE_ATTACK.register((p, target) -> allowWeapon(p, TMMItems.KNIFE.getDefaultInstance()));
        ItemGameplayEvents.ALLOW_GUN_FIRE.register((p, target) -> allowWeapon(p, p.getMainHandItem()));
        ItemGameplayEvents.BEFORE_ROLE_DROP.register((p, removed) -> isCopy(removed) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    private boolean restrictsItems() {
        return moving() || (phase == Phase.HUMAN && form >= FORM_SILVERFISH && form <= FORM_CORPSE);
    }

    private static boolean blockUse(Player player, ItemStack stack) {
        if (player.level().isClientSide) return false;
        if (possessed(player)) return true;
        var d = get(player);
        if (d == null) return isCopy(stack);
        return d.restrictsItems() && !(d.phase == Phase.SCATTER
                && (stack.is(ModItems.SCATTER_DECOY) || stack.is(ModItems.SCATTER_BURST)));
    }

    private static boolean allowWeapon(Player player, ItemStack stack) {
        var d = get(player);
        return !possessed(player) && (d == null || !d.restrictsItems()) && (!isCopy(stack) || (d != null && d.form == FORM_PLAYER));
    }

    public static boolean isCopy(ItemStack stack) {
        CustomData tag = stack.get(DataComponents.CUSTOM_DATA);
        return tag != null && tag.contains(COPY);
    }

    private static void removeCopy(ServerPlayer p) {
        if (isCopy(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (isCopy(p.getInventory().getItem(i))) p.getInventory().setItem(i, ItemStack.EMPTY);
        }
        p.getInventory().setChanged();
    }

    private static boolean ruleDeath(ResourceLocation reason) {
        return reason.equals(DeathReasons.EXECUTE) || reason.equals(DeathReasons.GOD_COMMAND)
                || reason.equals(DeathReasons.DISCONNECT) || reason.equals(DeathReasons.DEATH_AFK)
                || reason.equals(DeathReasons.FELL_OUT_OF_TRAIN) || reason.equals(DeathReasons.CODE_DEATH);
    }

    private boolean allowFatal(ServerPlayer p, Player attacker, ResourceLocation reason) {
        if (moving() && phase != Phase.TRANSITION || ruleDeath(reason)
                || reason.equals(DeathReasons.GUN_SHOT) || reason.equals(DeathReasons.REVOLVER)
                || reason.equals(DeathReasons.DERRINGER) || reason.equals(DeathReasons.SNIPER_RIFLE)
                || reason.equals(DeathReasons.ZERO_ONE_FIVE) || reason.equals(DeathReasons.ARROW)) return true;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (!stack.is(ModItems.SCATTER_CORE) || isCopy(stack)) continue;
            if (!tryCollapse(p)) return true;
            stack.shrink(1);
            p.getInventory().setChanged();
            return false;
        }
        return true;
    }

    public boolean useSkill(ServerPlayer p) {
        if (!canAct(p)) return false;
        if (phase == Phase.HUMAN) {
            if (now(p) < readyAt || GameUtils.getTicksFromGameStart(p.level()) < 400) return false;
            Vec3 startPos = ScattererMotion.resolveStartPos(p);
            if (startPos == null) return false;
            if (startPos.distanceToSqr(p.position()) > 1e-6) sendPosition(p, startPos, p.getYRot(), p.getXRot());
            corpseAnchor = null;
            int duration = DURATIONS[tier(p)];
            enter(p, Phase.SCATTER, duration);
            ScattererVisuals.send(p, 1, startPos, duration);
            return true;
        }
        if (phase != Phase.SCATTER) return false;
        if (escapeOnly || p.isShiftKeyDown()) {
            finish(p, true, COOLDOWNS[tier(p)], true);
            return true;
        }
        Vec3 point = ScattererMotion.findLanding(p, yaw, pitch, landingRange(p));
        if (point == null) {
            p.displayClientMessage(Component.translatable("message.noellesroles.scatterer.invalid_landing")
                    .withStyle(ChatFormatting.YELLOW), true);
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.35F, 0.7F);
            return false;
        }
        reformPoint = point;
        phase = Phase.REFORMING;
        totalDuration = REFORM_TICKS;
        deadline = now(p) + REFORM_TICKS;
        p.stopUsingItem();
        warn(p, point, 2);
        sync();
        sendSync(p, now(p));
        return true;
    }

    public boolean useEcho(ServerPlayer p) {
        if (!canAct(p) || phase == Phase.COLLAPSED || shadow() || echoModel != null) return false;
        List<UUID> choices = unlocked.isEmpty() ? SREGameWorldComponent.KEY.get(p.level()).getRoles().keySet().stream()
                .filter(id -> !id.equals(p.getUUID())).toList() : new ArrayList<>(unlocked.keySet());
        if (choices.isEmpty()) return false;
        echoModel = choices.get(p.getRandom().nextInt(choices.size()));
        echoEnds = now(p) + ECHO_DELAY_TICKS + ECHO_REPLAY_TICKS;
        echoWasPlaying = false;
        SREAbilityPlayerComponent.KEY.get(p).selectSkill(0, RoleSkill.getSelectableDefinitions(ModRoles.SCATTERER, p));
        sync();
        return true;
    }

    public boolean useDecoy(ServerPlayer p) {
        if (!canAct(p) || phase != Phase.SCATTER) return false;
        Vec3 point = ScattererMotion.findLanding(p, yaw, pitch, landingRange(p));
        if (point == null) {
            p.displayClientMessage(Component.translatable("message.noellesroles.scatterer.invalid_landing")
                    .withStyle(ChatFormatting.YELLOW), true);
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.35F, 0.7F);
            return false;
        }
        warn(p, point, 3);
        return true;
    }

    public boolean beginBurst(ServerPlayer p) {
        if (!canAct(p) || (phase != Phase.HUMAN && phase != Phase.SCATTER) || !ScattererMotion.standing(p, p.position())) return false;
        var psycho = SREPlayerPsychoComponent.KEY.get(p);
        if (psycho.getPsychoTicks() > 0) return false;
        if (moving()) finish(p, false, COOLDOWNS[tier(p)], true);
        if (!psycho.startPsycho_time(SHADOW_TICKS, 1, false)) return false;
        corpseAnchor = null;
        enter(p, Phase.SHADOW, SHADOW_TICKS);
        hits = 0;
        lastHit = -100;
        nextPossess = 0;
        ScattererVisuals.send(p, 6, p.position(), SHADOW_TICKS);
        ScattererVisuals.send(p, 13, anchor, SHADOW_TICKS);
        return true;
    }

    private void shadowHit(ServerPlayer p) {
        if (now(p) == lastHit) return;
        lastHit = now(p);
        if (++hits >= 2 || SREPlayerPsychoComponent.KEY.get(p).getArmour() == 0) finish(p, true, 0, true);
        else SREPlayerPsychoComponent.KEY.get(p).setArmour(0);
    }

    public void tryPossessByAim(ServerPlayer p) {
        if (!canAct(p) || !shadow() || possessed != null || now(p) < nextPossess || deadline - now(p) < POSSESSION_TICKS) return;
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        ServerPlayer target = ScattererMotion.findPossessTarget(p, look, 3.4,
                other -> other instanceof ServerPlayer sp && enemy(p, sp) && !possessed(sp));
        if (target != null) possess(p, target);
    }

    private void possess(ServerPlayer p, ServerPlayer target) {
        if (!canAct(p) || possessed != null || now(p) < nextPossess || deadline - now(p) < POSSESSION_TICKS
                || p.distanceToSqr(target) > 12.25 || !enemy(p, target) || possessed(target)
                || !AllowPlayerControlled.EVENT.invoker().allowControlled(p, target)) return;
        target.stopRiding();
        target.stopUsingItem();
        target.closeContainer();
        possessed = target;
        targetOrigin = target.position();
        targetYaw = target.getYRot();
        targetPitch = target.getXRot();
        possessionEnd = now(p) + POSSESSION_TICKS;
        POSSESSIONS.put(target.getUUID(), this);
        ScattererVisuals.send(target, 7, targetOrigin, POSSESSION_TICKS);
        if (ScattererMotion.inside(p, targetOrigin)) movePreservingLook(p, targetOrigin);
        motionState = ScattererMotion.State.at(targetOrigin);
        ScattererVisuals.send(p, 15, targetOrigin, POSSESSION_TICKS + 10);
    }

    private void releaseTarget(boolean restore) {
        if (possessed == null) return;
        ServerPlayer target = possessed;
        possessed = null;
        POSSESSIONS.remove(target.getUUID(), this);
        if (restore && active(target)) target.connection.teleport(target.getX(), target.getY(), target.getZ(), targetYaw, targetPitch);
        ScattererVisuals.send(target, 8, target.position(), 0);
        if (player instanceof ServerPlayer owner && owner.level() == target.level() && shadow() && now(owner) < deadline) {
            ScattererVisuals.send(owner, 6, owner.position(), (int) (deadline - now(owner)));
        }
    }

    private void tickPossession(ServerPlayer p, long tick) {
        if (possessed == null) return;
        ServerPlayer target = possessed;
        if (!enemy(p, target) || target.isRemoved() || p.getServer().getPlayerList().getPlayer(target.getUUID()) != target) { releaseTarget(false); return; }
        if (tick >= possessionEnd) {
            Vec3 origin = targetOrigin;
            releaseTarget(true);
            nextPossess = tick + 10;
            ScattererVisuals.send(p, 4, origin, 28, 2);
            GameUtils.killPlayer(target, true, p, POSSESSED);
            return;
        }
        if (target.position().distanceToSqr(targetOrigin) > 0.0016) {
            movePreservingLook(target, targetOrigin);
        }
    }

    private static boolean enemy(ServerPlayer p, ServerPlayer target) {
        return p != target && target.level() == p.level() && active(target)
                && !SREGameWorldComponent.KEY.get(p.level()).isKillerTeam(target) && TrainingRules.canInteract(p, target);
    }

    public void requestForm(int requested, @Nullable UUID target) {
        if (!(player instanceof ServerPlayer p) || !canAct(p) || !canChooseForm() || requested < FORM_SELF || requested > FORM_PLAYER
                || requested == FORM_PLAYER && (target == null || !unlocked.containsKey(target))) return;
        if (requested == form && (requested != FORM_PLAYER || Objects.equals(target, borrowedTarget))) return;

        if (phase == Phase.HUMAN) {
            if (requested == FORM_SELF || requested == FORM_PLAYER) {
                Vec3 standPos = ScattererMotion.resolveStandingPos(p);
                if (standPos == null) {
                    notifyNoSpace(p);
                    return;
                }
                if (standPos.distanceToSqr(p.position()) > 1e-6) {
                    sendPosition(p, standPos, p.getYRot(), p.getXRot());
                }
            } else if (!ScattererMotion.canFit(p, requested)) {
                notifyNoSpace(p);
                return;
            }
            int prevForm = form;
            applyResidentMorphState(p, requested, target);
            p.refreshDimensions();
            sync();
            broadcastResidentVisual(p, prevForm != 0);
            return;
        }

        // 体素游离或前摇期间仅更新常驻形态偏好与伪装皮肤，不中断当前体素团演出。
        applyResidentMorphState(p, requested, target);
        sync();
    }

    private static void notifyNoSpace(ServerPlayer p) {
        p.displayClientMessage(Component.translatable("message.noellesroles.scatterer.no_space_to_morph")
                .withStyle(ChatFormatting.YELLOW), true);
        p.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.35F, 0.7F);
    }

    private void applyResidentMorphState(ServerPlayer p, int requested, @Nullable UUID target) {
        clearBorrow(p);
        form = requested;
        borrowedTarget = requested == FORM_PLAYER ? target : null;
        corpseAnchor = (phase == Phase.HUMAN && requested == FORM_CORPSE) ? p.position() : null;
        if (borrowedTarget != null) {
            morph = MorphApi.morphToPlayer(p, borrowedTarget);
            if (!morph) {
                form = 0;
                borrowedTarget = null;
            }
        }
    }

    private void clearBorrow(ServerPlayer p) {
        if (morph) { MorphApi.clearMorph(p); morph = false; }
        borrowedTarget = null;
        if (form == FORM_PLAYER) removeCopy(p);
        form = FORM_SELF;
        corpseAnchor = null;
    }

    private void broadcastResidentVisual(ServerPlayer p, boolean transitionOnZero) {
        switch (form) {
            case FORM_SILVERFISH -> ScattererVisuals.send(p, 10, p.position(), 0, 0);
            case FORM_PIG -> ScattererVisuals.send(p, 11, p.position(), 0, 0);
            case FORM_RABBIT -> ScattererVisuals.send(p, 11, p.position(), 0, 1);
            case FORM_CORPSE -> ScattererVisuals.send(p, 9, p.position(), 0, 0);
            case FORM_PLAYER -> ScattererVisuals.send(p, 12, p.position(), 14, 0);
            default -> {
                if (transitionOnZero) ScattererVisuals.send(p, 12, p.position(), 14, 1);
                else ScattererVisuals.send(p, 0, p.position(), 0);
            }
        }
    }

    private void syncVisualToViewer(ServerPlayer viewer, ServerPlayer owner) {
        long tick = now(owner);
        int rem = Math.max(1, (int) (deadline - tick));
        switch (phase) {
            case TRANSITION -> ScattererVisuals.sendToViewer(viewer, owner, 14, owner.position(), rem, 0);
            case SCATTER, REFORMING -> ScattererVisuals.sendToViewer(viewer, owner, 1, owner.position(), rem, 0);
            case COLLAPSED -> ScattererVisuals.sendToViewer(viewer, owner, 5, owner.position(), rem, 0);
            case SHADOW -> {
                ScattererVisuals.sendToViewer(viewer, owner, 6, owner.position(), rem, 0);
                if (anchor != null) ScattererVisuals.sendToViewer(viewer, owner, 13, anchor, rem, 0);
            }
            case HUMAN -> {
                if (form == FORM_SILVERFISH) ScattererVisuals.sendToViewer(viewer, owner, 10, owner.position(), 0, 0);
                else if (form == FORM_PIG) ScattererVisuals.sendToViewer(viewer, owner, 11, owner.position(), 0, 0);
                else if (form == FORM_RABBIT) ScattererVisuals.sendToViewer(viewer, owner, 11, owner.position(), 0, 1);
                else if (form == FORM_CORPSE) ScattererVisuals.sendToViewer(viewer, owner, 9, owner.position(), 0, 0);
            }
        }
    }

    private void enter(ServerPlayer p, Phase next, int duration) {
        phase = next;
        totalDuration = Math.max(1, duration);
        activeLevel = p.serverLevel();
        deadline = now(p) + duration;
        anchor = safe = p.position();
        oldGravity = p.isNoGravity();
        yaw = p.getYRot();
        pitch = p.getXRot();
        forward = side = 0;
        lastSeq = buttons = pendingJump = 0;
        inputAt = -100;
        motionState = ScattererMotion.State.at(p.position());
        p.setNoGravity(true);
        p.setDeltaMovement(Vec3.ZERO);
        p.stopUsingItem();
        p.refreshDimensions();
        sync();
        sendSync(p, now(p));
    }

    private boolean tryCollapse(ServerPlayer p) {
        Purchase purchase = purchases(p);
        long tick = now(p);
        if (tick < purchase.nextCore) return false;
        purchase.nextCore = tick + coreCooldown(matchSize(p)) * 20L;
        corpseAnchor = null;
        if (moving()) {
            phase = Phase.COLLAPSED;
            escapeOnly = false;
            totalDuration = 600;
            deadline = now(p) + 600;
            motionState = ScattererMotion.State.at(p.position());
            p.setDeltaMovement(Vec3.ZERO);
            p.refreshDimensions();
            sync();
        } else enter(p, Phase.COLLAPSED, 600);
        p.stopUsingItem();
        ScattererVisuals.send(p, 5, p.position(), 600);
        return true;
    }

    private void resetCompletely(ServerPlayer p) {
        // 死亡后到本局结束之间 serverTick 每 tick 都会走到这里。若已经没有任何形态/状态需要清除，
        // 直接返回：否则每 tick 都会向全服广播一条「清除外观」包，并把 sync NBT 重发给客户端。
        boolean dirty = phase != Phase.HUMAN || form != FORM_SELF || morph || borrowedTarget != null
                || corpseAnchor != null || echoModel != null || possessed != null
                || hits != 0 || pendingJump != 0 || buttons != 0 || side != 0F || forward != 0F;
        readyAt = 0;
        escapeOnly = false;
        echoModel = null;
        echoWasPlaying = false;
        if (!dirty) return;
        finish(p, false, 0, false);
        clearBorrow(p);
        ScattererVisuals.send(p, 0, p.position(), 0);
        p.refreshDimensions();
        sync();
    }

    private boolean inScatterCycle() {
        return phase == Phase.TRANSITION || phase == Phase.SCATTER || phase == Phase.REFORMING;
    }

    private void applySkillCooldown(ServerPlayer p, int cooldownTicks) {
        long nowTick = now(p);
        if (cooldownTicks > 0) {
            readyAt = Math.max(readyAt, nowTick + cooldownTicks);
        }
        if (inScatterCycle() && !escapeOnly) return;
        int remaining = (int) Math.max(0L, readyAt - nowTick);
        if (remaining <= 0) return;
        var ability = SREAbilityPlayerComponent.KEY.get(p);
        if (remaining > ability.getSkillState(SKILL).cooldown) {
            ability.setSkillCooldown(SKILL, remaining);
        }
    }

    private void applyKillCooldown(ServerPlayer p) {
        if (!active(p) || !SREGameWorldComponent.KEY.get(p.level()).isRole(p, ModRoles.SCATTERER)) return;
        applySkillCooldown(p, killCooldownTicks(matchSize(p)));
    }

    private void finish(ServerPlayer p, boolean returnSafely, int cooldown, boolean keepResidentMorph) {
        boolean wasShadow = shadow();
        boolean changed = moving();
        releaseTarget(true);
        if (!changed) {
            if (!keepResidentMorph) {
                clearBorrow(p);
                ScattererVisuals.send(p, 0, p.position(), 0);
                p.refreshDimensions();
                sync();
            }
            return;
        }
        // 撤离期间击杀冷却已经在倒计时，手动收相和超时都不能重新起算。
        if (escapeOnly) cooldown = 0;
        escapeOnly = false;
        phase = Phase.HUMAN;
        totalDuration = 1;
        motionState = null;
        if (!keepResidentMorph) {
            clearBorrow(p);
        }
        p.setNoGravity(oldGravity);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        if (wasShadow) SREPlayerPsychoComponent.KEY.get(p).stopPsychoAndSync();
        if (returnSafely && activeLevel == p.serverLevel()) {
            Vec3 returnPos = wasShadow ? anchor : canStandInForm(p, p.position()) ? p.position() : safe;
            if (!canStandInForm(p, returnPos)) returnPos = recoverPosition(p, returnPos);
            if (returnPos != null) {
                if (wasShadow) movePreservingLook(p, returnPos);
                else sendPosition(p, returnPos, yaw, pitch);
            } else {
                GameUtils.teleportBackToRoom(p);
            }
        }
        activeLevel = null;
        applySkillCooldown(p, cooldown);
        if (keepResidentMorph) {
            if (form == FORM_CORPSE) corpseAnchor = p.position();
            if (returnSafely) broadcastResidentVisual(p, true);
        } else {
            ScattererVisuals.send(p, 0, p.position(), 0);
        }
        p.refreshDimensions();
        sync();
    }

    /**
     * 会议开始时把散相客从散相状态收回原态（人形）。
     *
     * <p>会议开始后玩家会先被传送到会议席位并叠加 {@code CCA_FREEZED}/{@code SKILL_FREEZED}，
     * 期间 {@link #serverTick()} 不再执行，原本写在其中的会议分支永远走不到，所以这里改用会议开始事件。
     * 收相不传送（玩家留在会议席位），常驻变形 / 扮演状态（{@code keepResidentMorph}）保持不变；
     * 坍塌状态与暂停时的既有处理一致，保留原样等其自然结束。</p>
     */
    private void restoreScatterOnMeeting(ServerPlayer p) {
        if (!moving() || !active(p)) return;
        if (!shadow() && phase == Phase.COLLAPSED) return;
        int cooldown = COOLDOWNS[tier(p)];
        if (shadow()) {
            // 夺身中先松手但不把目标传送回原位：会议已把双方安置到席位，不能把人拉出会场。
            releaseTarget(false);
            cooldown = 0;
        }
        finish(p, false, cooldown, true);
        // finish 在 keepResidentMorph 且不传送时不会重发外观，这里补一份常驻变形外观（默认形态即收相过渡）。
        broadcastResidentVisual(p, true);
    }

    private boolean canStandInForm(ServerPlayer p, Vec3 point) {
        if (point == null) return false;
        if (form >= FORM_SILVERFISH && form <= FORM_CORPSE) {
            return ScattererMotion.inside(p, point)
                    && !p.level().getBlockCollisions(p,
                            net.minecraft.world.entity.EntityDimensions.scalable(
                                    ScattererMotion.width(form), ScattererMotion.height(form)).makeBoundingBox(point).deflate(1e-5))
                    .iterator().hasNext();
        }
        return ScattererMotion.standing(p, point);
    }

    private Vec3 recoverPosition(ServerPlayer p, Vec3 point) {
        if (point == null) return null;
        for (int i = 1; i <= 2; i++) {
            for (Direction side : Direction.values()) {
                Vec3 probe = point.add(side.getStepX() * i, side.getStepY() * i, side.getStepZ() * i);
                if (canStandInForm(p, probe)) return probe;
            }
        }
        return null;
    }

    public void input(int seq, float localSide, float localForward, byte inputButtons, float lookYaw, float lookPitch) {
        if (player instanceof ServerPlayer p && moving() && !possessed(p) && Float.isFinite(lookYaw) && Float.isFinite(lookPitch)) {
            lastSeq = seq;
            inputAt = now(p);
            side = Float.isFinite(localSide) ? Mth.clamp(localSide, -1, 1) : 0;
            forward = Float.isFinite(localForward) ? Mth.clamp(localForward, -1, 1) : 0;
            buttons = inputButtons & 3;
            pendingJump |= (inputButtons & ScattererMotion.BUTTON_JUMP);
            yaw = Mth.wrapDegrees(lookYaw);
            pitch = Mth.clamp(lookPitch, -90, 90);
        }
    }

    private static void sendPosition(ServerPlayer p, Vec3 point, float yaw, float pitch) {
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        p.connection.teleport(point.x, point.y, point.z, yaw, pitch);
        p.setYHeadRot(yaw);
    }

    private static void movePreservingLook(ServerPlayer p, Vec3 point) {
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        p.connection.teleport(point.x, point.y, point.z, 0, 0,
                EnumSet.of(net.minecraft.world.entity.RelativeMovement.Y_ROT, net.minecraft.world.entity.RelativeMovement.X_ROT));
    }

    private void sendSync(ServerPlayer p, long tick) {
        Vec3 pos = motionState != null ? motionState.pos() : p.position();
        Vec3 vel = motionState != null ? motionState.vel() : Vec3.ZERO;
        byte surf = motionState != null && motionState.surface() != null ? (byte) motionState.surface().ordinal() : (byte) -1;
        int flags = 0;
        if (shadow() && SREPlayerPsychoComponent.KEY.get(p).getArmour() > 0) flags |= 1;
        if (shadow() && possessed != null) {
            flags |= 2;
            int elapsed = Mth.clamp((int) (POSSESSION_TICKS - (possessionEnd - tick)), 0, POSSESSION_TICKS);
            // 高六位存进度比例，避免 69 tick 的计时溢出。
            flags |= Math.round(elapsed * 63F / POSSESSION_TICKS) << 2;
        }
        short rem = (short) Mth.clamp((int) Math.max(0, deadline - tick), 0, Short.MAX_VALUE);
        short tot = (short) Mth.clamp(totalDuration, 1, Short.MAX_VALUE);
        ServerPlayNetworking.send(p, new ScattererSyncS2CPayload(
                lastSeq, pos.x, pos.y, pos.z,
                (float) vel.x, (float) vel.y, (float) vel.z,
                surf, (byte) flags, rem, tot));
    }

    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer p)) return;
        long tick = now(p);
        if (!active(p) || SREGameWorldComponent.KEY.get(p.level()).getRole(p) != ModRoles.SCATTERER
                || (activeLevel != null && p.level() != activeLevel)) {
            resetCompletely(p);
            return;
        }
        tickEcho(p, tick);
        org.agmas.noellesroles.init.RoleShopHandler.syncScattererCorePrice(p);
        var purchase = purchases(p);
        if (corePurchasedCount != purchase.count) { corePurchasedCount = purchase.count; sync(); }
        if (purchase.nextCore == tick) sync();

        if (!moving()) {
            if (isCorpseInHuman() && corpseAnchor != null) {
                double dx = p.getX() - corpseAnchor.x;
                double dz = p.getZ() - corpseAnchor.z;
                if (dx * dx + dz * dz > 0.0025) {
                    movePreservingLook(p, new Vec3(corpseAnchor.x, p.getY(), corpseAnchor.z));
                } else {
                    corpseAnchor = new Vec3(corpseAnchor.x, p.getY(), corpseAnchor.z);
                }
            }
            return;
        }
        if (MeetingManager.isActive() || GameUtils.isTimeFrozen(p.level())) {
            if (shadow()) finish(p, true, 0, true);
            else if (phase != Phase.COLLAPSED) finish(p, true, COOLDOWNS[tier(p)], true);
            return;
        }
        if (shadow()) tickPossession(p, tick);
        if (tick >= deadline) {
            if (phase == Phase.TRANSITION) {
                phase = Phase.SCATTER;
                totalDuration = DURATIONS[tier(p)];
                deadline = tick + totalDuration;
                p.refreshDimensions();
                sync();
                ScattererVisuals.send(p, 1, p.position(), totalDuration);
                sendSync(p, tick);
            } else if (phase == Phase.REFORMING) {
                doReform(p);
            } else {
                finish(p, true, phase == Phase.COLLAPSED ? 1200 : phase == Phase.SHADOW ? 0 : COOLDOWNS[tier(p)], true);
            }
            return;
        }
        if (shadow() && possessed != null) {
            Vec3 point = possessed.position();
            if (ScattererMotion.inside(p, point) && p.position().distanceToSqr(point) > 1e-6) movePreservingLook(p, point);
            motionState = ScattererMotion.State.at(p.position());
            p.setYHeadRot(yaw);
            p.setYBodyRot(yaw);
            sendSync(p, tick);
            return;
        }
        boolean canMove = tick - inputAt <= 5 && canAct(p);
        int stepButtons = canMove ? ((buttons & ~ScattererMotion.BUTTON_JUMP) | pendingJump) : 0;
        pendingJump = 0;

        if (phase == Phase.SCATTER || phase == Phase.COLLAPSED || shadow()) {
            if (motionState == null) motionState = ScattererMotion.State.at(p.position());
            var move = ScattererMotion.step(p, 0, shadow(), phase == Phase.COLLAPSED,
                    canMove ? side : 0, canMove ? forward : 0, stepButtons, yaw, pitch, motionState);
            motionState = move;
            if (!shadow() && canStandInForm(p, move.pos())) safe = move.pos();
            if (move.pos().distanceToSqr(p.position()) > 1e-8) {
                p.setPos(move.pos());
                p.setDeltaMovement(Vec3.ZERO);
                p.fallDistance = 0;
                p.connection.resetPosition();
                p.serverLevel().getChunkSource().move(p);
            }
            p.setYRot(yaw);
            p.setXRot(pitch);
            p.setYHeadRot(yaw);
            p.setYBodyRot(yaw);
            sendSync(p, tick);
        } else if (tick % 2 == 0) {
            sendSync(p, tick);
        }
    }

    private void tickEcho(ServerPlayer p, long tick) {
        PoseFrame current = new PoseFrame(p.position(), p.getYRot(), p.getXRot(),
                (p.isShiftKeyDown() ? 1 : 0) | (p.swinging ? 2 : 0) | (p.isSprinting() ? 4 : 0));
        if (history[0] == null) Arrays.fill(history, current);
        else history[Math.floorMod(tick, history.length)] = current;

        if (echoModel == null) return;
        if (tick >= echoEnds || MeetingManager.isActive()) {
            echoModel = null;
            echoWasPlaying = false;
            sync();
            return;
        }
        if (tick < echoEnds - ECHO_REPLAY_TICKS) return;
        if (!echoWasPlaying) {
            echoWasPlaying = true;
            sync();
        }
        PoseFrame frame = history[Math.floorMod(tick - ECHO_DELAY_TICKS, history.length)];
        if (frame == null || !ScattererMotion.inside(p, frame.pos())) return;
        ScattererVisuals.sendEcho(p, echoModel, frame.pos(), frame.yaw(), frame.pitch(), frame.flags());
    }

    private void doReform(ServerPlayer p) {
        Vec3 point = reformPoint;
        if (!canAct(p) || point == null || !canStandInForm(p, point)
                || !visible(p, p.getEyePosition(), point.add(0, .06, 0))) {
            finish(p, true, COOLDOWNS[tier(p)], true);
            return;
        }
        finish(p, false, COOLDOWNS[tier(p)], true);
        sendPosition(p, point, yaw, pitch);
        if (form == FORM_CORPSE) corpseAnchor = point;
        broadcastResidentVisual(p, true);
        p.playSound(SoundEvents.AMETHYST_BLOCK_BREAK, .9F, .72F);
        if (!p.getCooldowns().isOnCooldown(TMMItems.KNIFE)) p.getCooldowns().addCooldown(TMMItems.KNIFE, 120);
        AABB killBox = ScattererMotion.reformBox(point);
        ServerPlayer target = p.serverLevel().players().stream().filter(other -> enemy(p, other)
                && other.getBoundingBox().intersects(killBox)
                && visible(p, point.add(0, .5, 0), other.getBoundingBox().getCenter()))
                .min(Comparator.comparingDouble(other -> other.distanceToSqr(point))).orElse(null);
        ScattererVisuals.send(p, 4, point, target != null ? 28 : 18, target != null ? 1 : 0);
        if (target != null) GameUtils.killPlayer(target, true, p, REFORM);
    }

    private static boolean visible(ServerPlayer p, Vec3 start, Vec3 end) {
        return p.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }
    private static void warn(ServerPlayer p, Vec3 point, int mode) {
        ScattererVisuals.send(p, mode, point, mode == 2 ? REFORM_TICKS : 20);
        p.serverLevel().playSound(null, point.x, point.y, point.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, .53F);
    }

    public void beforeCorpse(ServerPlayer p) { removeCopy(p); }

    @Override public void clear() {
        if (player instanceof ServerPlayer p) {
            resetCompletely(p);
            echoModel = null;
        }
    }

    @Override public boolean shouldSyncWith(ServerPlayer viewer) { return player == viewer; }

    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("phase", phase.ordinal());
        tag.putBoolean("escapeOnly", escapeOnly);
        tag.putInt("form", form);
        tag.putInt("purchases", corePurchasedCount);
        if (borrowedTarget != null) tag.putUUID("activeFace", borrowedTarget);
        long tick = player != null && player.level() != null ? player.level().getGameTime() : 0L;
        int coreCd = player instanceof ServerPlayer sp ? (int) Math.max(0L, purchases(sp).nextCore - tick) : 0;
        int echoRem = echoModel != null ? (int) Math.max(0L, echoEnds - tick) : 0;
        int echoDelay = echoModel != null ? (int) Math.max(0L, (echoEnds - ECHO_REPLAY_TICKS) - tick) : 0;
        tag.putInt("coreCd", coreCd);
        tag.putInt("echoRem", echoRem);
        tag.putInt("echoDelay", echoDelay);
        ListTag list = new ListTag();
        unlocked.forEach((uuid, name) -> { CompoundTag row = new CompoundTag(); row.putUUID("id", uuid); row.putString("name", name); list.add(row); });
        tag.put("faces", list);
    }

    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (!player.level().isClientSide()) return;
        phase = Phase.values()[Mth.clamp(tag.getInt("phase"), 0, Phase.values().length - 1)];
        escapeOnly = tag.getBoolean("escapeOnly");
        form = Mth.clamp(tag.getInt("form"), FORM_SELF, FORM_PLAYER);
        corePurchasedCount = tag.getInt("purchases");
        borrowedTarget = form == FORM_PLAYER && tag.hasUUID("activeFace") ? tag.getUUID("activeFace") : null;
        clientCoreCooldownTicks = Math.max(0, tag.getInt("coreCd"));
        clientEchoRemainingTicks = Math.max(0, tag.getInt("echoRem"));
        clientEchoDelayTicks = Math.max(0, tag.getInt("echoDelay"));
        unlocked.clear();
        ListTag list = tag.getList("faces", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag row = list.getCompound(i);
            if (row.hasUUID("id")) unlocked.put(row.getUUID("id"), row.getString("name"));
        }
        player.refreshDimensions();
    }
}
