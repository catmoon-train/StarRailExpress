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
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.DoorCustomOpenItem;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants.DeathReasons;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.morph.MorphApi;
import io.wifi.starrailexpress.plush.PlushEquipmentIdentity;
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
import net.minecraft.core.registries.BuiltInRegistries;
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

/** 散相客的本体、借相、残响与留形扣状态，仅由服务端推进。 */
public final class ScattererRoleData extends SimpleRoleData {
    public static final ResourceLocation SKILL = SRE.id("scatterer_reform");
    public static final ResourceLocation REFORM = Noellesroles.id("scatterer_reform");
    public static final ResourceLocation POSSESSED = Noellesroles.id("scatterer_possessed");
    public static final int SHADOW_TICKS = 400;
    private static final int DELAY = 60;
    private static final String COPY = "sre_scatterer_copy";
    private static final Map<UUID, ScattererRoleData> POSSESSIONS = new HashMap<>();
    private static final Map<ServerLevel, Map<UUID, Purchase>> PURCHASES = new WeakHashMap<>();
    private static final int[] DURATIONS = {120, 160, 200, 240};
    private static final int[] COOLDOWNS = {600, 540, 480, 440};
    public enum Phase { HUMAN, TRANSITION, SCATTER, REFORMING, COLLAPSED, SHADOW }
    private record PoseFrame(Vec3 pos, float yaw, float pitch, int flags) {}
    private static final class Purchase { int count; long nextCore; }
    private Phase phase = Phase.HUMAN;
    private long deadline, readyAt, inputAt = -100, lastHit = -100, nextPossess;
    private int totalDuration = 1;
    public int corePurchasedCount;
    private int form, hits, lastSeq, buttons, pendingJump;
    private float side, forward, yaw, pitch;
    private ScattererMotion.State motionState;
    private Vec3 anchor, safe, reformPoint;
    private ServerLevel activeLevel;
    private boolean morph, oldGravity;
    private UUID borrowedTarget;
    private int preferredForm;
    private UUID preferredFace;
    private final Map<UUID, String> unlocked = new LinkedHashMap<>();
    private final Set<UUID> copiedBodies = new HashSet<>();
    private final PoseFrame[] history = new PoseFrame[DELAY + 1];
    private long echoEnds;
    private UUID echoModel;
    private ServerPlayer possessed;
    private Vec3 targetOrigin;
    private long possessionEnd;
    private float targetYaw, targetPitch;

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
    public boolean moving() { return phase != Phase.HUMAN; }
    public boolean shadow() { return phase == Phase.SHADOW; }
    public int activeForm() { return form; }
    public boolean isImmobileForm() { return phase == Phase.COLLAPSED || (phase == Phase.SCATTER && form == 3); }
    public int displayedForm() { return phase == Phase.HUMAN || phase == Phase.TRANSITION ? preferredForm : form; }
    public @Nullable UUID displayedFace() { return phase == Phase.HUMAN || phase == Phase.TRANSITION ? preferredFace : borrowedTarget; }
    public boolean canChooseForm() { return phase == Phase.HUMAN || phase == Phase.SCATTER || phase == Phase.TRANSITION; }
    public static double landingRange(Player p) { return 5.5 + tier(p); }

    public int hitboxForm() {
        return switch (phase) {
            case SCATTER -> form;
            case COLLAPSED, REFORMING -> 0;
            default -> -1;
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
    private static int tier(Player player) {
        int n = matchSize(player);
        return n >= 24 ? 3 : n >= 16 ? 2 : n >= 10 ? 1 : 0;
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
                if (d != null) d.finish(sp, false, 0);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer sp = handler.player;
            var d = get(sp);
            if (d != null) d.finish(sp, false, 0);
            var captor = POSSESSIONS.remove(sp.getUUID());
            if (captor != null) captor.releaseTarget(false);
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            ScattererRoleData data = killer instanceof ServerPlayer sp ? get(sp) : null;
            if (data != null && victim != killer) {
                data.unlocked.put(victim.getUUID(), victim.getGameProfile().getName());
                data.sync();
            }
            var fallen = get(victim);
            if (fallen != null && victim instanceof ServerPlayer sp) fallen.finish(sp, false, 0);
            var captor = POSSESSIONS.get(victim.getUUID());
            if (captor != null) captor.releaseTarget(false);
        });
        GameplayExtensionEvents.ALLOW_KILL_ENTRY.register((victim, body, killer, reason, forced) -> {
            if (forced || ruleDeath(reason) || !(victim instanceof ServerPlayer sp) || killer == null || killer == sp) return true;
            var data = get(sp);
            if (data == null || !active(sp)) return true;
            if (data.shadow()) { data.shadowHit(sp); return false; }
            if (data.phase == Phase.COLLAPSED) return false;
            if (data.phase == Phase.SCATTER || data.phase == Phase.REFORMING) { data.collapse(sp); return false; }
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
            if (data.phase == Phase.SCATTER || data.phase == Phase.REFORMING) { data.collapse(sp); return false; }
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
                    && target.phase == Phase.SCATTER && target.form == 3 && entity.distanceToSqr(player) <= 9 && canAct(observer)) {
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

    private boolean restrictsItems() { return moving() && !(phase == Phase.SCATTER && form == 4); }
    private static boolean blockUse(Player player, ItemStack stack) {
        if (player.level().isClientSide) return false;
        if (possessed(player)) return true;
        var d = get(player);
        if (d == null) return isCopy(stack);
        return d.restrictsItems() && !(d.phase == Phase.SCATTER && d.form != 3
                && (stack.is(ModItems.SCATTER_DECOY) || stack.is(ModItems.SCATTER_BURST)));
    }
    private static boolean allowWeapon(Player player, ItemStack stack) {
        var d = get(player);
        return !possessed(player) && (d == null || !d.restrictsItems()) && (!isCopy(stack) || d != null && d.form == 4);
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
        var purchase = purchases(p);
        if (now(p) < purchase.nextCore) return true;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (!stack.is(ModItems.SCATTER_CORE) || isCopy(stack)) continue;
            stack.shrink(1);
            p.getInventory().setChanged();
            purchase.nextCore = now(p) + coreCooldown(matchSize(p)) * 20L;
            collapse(p);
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
            enter(p, Phase.TRANSITION, 12);
            ScattererVisuals.send(p, 14, startPos, 12);
            return true;
        }
        if (phase != Phase.SCATTER) return false;
        if (p.isShiftKeyDown()) {
            finish(p, true, COOLDOWNS[tier(p)]);
            return true;
        }
        Vec3 point = ScattererMotion.findLanding(p, yaw, pitch, landingRange(p));
        if (point == null) {
            if (form == 3) {
                finish(p, true, COOLDOWNS[tier(p)]);
                return true;
            }
            p.displayClientMessage(Component.translatable("message.noellesroles.scatterer.invalid_landing")
                    .withStyle(ChatFormatting.YELLOW), true);
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.35F, 0.7F);
            return false;
        }
        reformPoint = point;
        phase = Phase.REFORMING;
        totalDuration = 20;
        deadline = now(p) + 20;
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
        echoEnds = now(p) + DELAY + 200;
        SREAbilityPlayerComponent.KEY.get(p).selectSkill(0, RoleSkill.getSelectableDefinitions(ModRoles.SCATTERER, p));
        return true;
    }

    public boolean useDecoy(ServerPlayer p) {
        if (!canAct(p) || phase != Phase.SCATTER || form == 3) return false;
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
        if (moving()) finish(p, false, COOLDOWNS[tier(p)]);
        if (!psycho.startPsycho_time(SHADOW_TICKS, 1, false)) return false;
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
        if (++hits >= 2 || SREPlayerPsychoComponent.KEY.get(p).getArmour() == 0) finish(p, true, 0);
        else SREPlayerPsychoComponent.KEY.get(p).setArmour(0);
    }

    public void tryPossessByAim(ServerPlayer p) {
        if (!canAct(p) || !shadow() || possessed != null || now(p) < nextPossess || deadline - now(p) < DELAY) return;
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        ServerPlayer target = ScattererMotion.findPossessTarget(p, look, 3.4,
                other -> other instanceof ServerPlayer sp && enemy(p, sp) && !possessed(sp));
        if (target != null) possess(p, target);
    }

    private void possess(ServerPlayer p, ServerPlayer target) {
        if (!canAct(p) || possessed != null || now(p) < nextPossess || deadline - now(p) < DELAY
                || p.distanceToSqr(target) > 12.25 || !enemy(p, target) || possessed(target)
                || !AllowPlayerControlled.EVENT.invoker().allowControlled(p, target)) return;
        target.stopRiding();
        target.stopUsingItem();
        target.closeContainer();
        possessed = target;
        targetOrigin = target.position();
        targetYaw = target.getYRot();
        targetPitch = target.getXRot();
        possessionEnd = now(p) + DELAY;
        POSSESSIONS.put(target.getUUID(), this);
        ScattererVisuals.send(target, 7, targetOrigin, DELAY);
        if (ScattererMotion.inside(p, targetOrigin)) movePreservingLook(p, targetOrigin);
        motionState = ScattererMotion.State.at(targetOrigin);
        ScattererVisuals.send(p, 15, targetOrigin, DELAY + 10);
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
        if (!(player instanceof ServerPlayer p) || !canAct(p) || !canChooseForm() || requested < 0 || requested > 4
                || requested == 4 && (target == null || !unlocked.containsKey(target))) return;
        if (phase != Phase.SCATTER) {
            preferredForm = requested;
            preferredFace = requested == 4 ? target : null;
            sync();
            return;
        }
        if (requested == form && Objects.equals(target, borrowedTarget)) return;
        if (requested == 4 ? !ScattererMotion.standing(p, p.position()) : !ScattererMotion.canFit(p, requested)) return;
        clearBorrow(p);
        form = requested;
        borrowedTarget = requested == 4 ? target : null;
        if (borrowedTarget != null) {
            morph = MorphApi.morphToPlayer(p, borrowedTarget);
            if (!morph) { form = 0; borrowedTarget = null; }
            else copyFromBody(p, borrowedTarget);
        }
        p.refreshDimensions();
        sync();
        sendForm(p);
    }

    private void copyFromBody(ServerPlayer p, UUID target) {
        for (var entity : p.serverLevel().getAllEntities()) {
            if (!(entity instanceof PlayerBodyEntity body) || body.isRemoved() || !target.equals(body.getPlayerUuid())
                    || copiedBodies.contains(body.getUUID())) continue;
            var inv = body.getComponent().getCorpseInventory();
            List<ItemStack> choices = new ArrayList<>();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = inv.getItem(i);
                String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
                if (stack.isEmpty() || isCopy(stack) || stack.is(TMMItems.LETTER) || stack.is(TMMItems.NOTE)
                        || stack.getItem() instanceof DoorCustomOpenItem || PlushEquipmentIdentity.isPlushItem(stack)
                        || path.contains("key") || path.contains("fumo") || path.contains("letter")
                        || stack.has(DataComponents.CONTAINER) || stack.has(DataComponents.BUNDLE_CONTENTS)) continue;
                choices.add(stack);
            }
            if (choices.isEmpty()) return;
            int selected = p.getInventory().selected;
            int slot = p.getMainHandItem().isEmpty() ? selected : p.getInventory().getFreeSlot();
            if (slot < 0) return;
            ItemStack copy = choices.get(p.getRandom().nextInt(choices.size())).copyWithCount(1);
            CustomData.update(DataComponents.CUSTOM_DATA, copy, tag -> tag.putBoolean(COPY, true));
            p.getInventory().setItem(slot, copy);
            if (slot != selected) {
                ItemStack original = p.getInventory().getItem(selected);
                p.getInventory().setItem(slot, original);
                p.getInventory().setItem(selected, copy);
            }
            p.getInventory().setChanged();
            copiedBodies.add(body.getUUID());
            return;
        }
    }

    private void clearBorrow(ServerPlayer p) {
        if (morph) { MorphApi.clearMorph(p); morph = false; }
        borrowedTarget = null;
        if (form == 4) removeCopy(p);
        form = 0;
    }
    private void sendForm(ServerPlayer p) {
        ScattererVisuals.send(p, switch (form) { case 1 -> 10; case 2 -> 11; case 3 -> 9; case 4 -> 12; default -> 1; },
                p.position(), (int) Math.max(1, deadline - now(p)));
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

    private void collapse(ServerPlayer p) {
        if (moving()) {
            clearBorrow(p);
            phase = Phase.COLLAPSED;
            totalDuration = 600;
            deadline = now(p) + 600;
            motionState = ScattererMotion.State.at(p.position());
            p.setDeltaMovement(Vec3.ZERO);
            p.refreshDimensions();
            sync();
        } else enter(p, Phase.COLLAPSED, 600);
        p.stopUsingItem();
        ScattererVisuals.send(p, 5, p.position(), 600);
    }

    private void finish(ServerPlayer p, boolean returnSafely, int cooldown) {
        boolean wasShadow = shadow();
        boolean changed = moving();
        releaseTarget(true);
        if (!changed) return;
        phase = Phase.HUMAN;
        totalDuration = 1;
        motionState = null;
        clearBorrow(p);
        p.setNoGravity(oldGravity);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        p.refreshDimensions();
        if (wasShadow) SREPlayerPsychoComponent.KEY.get(p).stopPsychoAndSync();
        if (returnSafely && activeLevel == p.serverLevel()) {
            Vec3 returnPos = wasShadow ? anchor : ScattererMotion.standing(p, p.position()) ? p.position() : safe;
            if (!ScattererMotion.standing(p, returnPos)) returnPos = recoverPosition(p, returnPos);
            if (returnPos != null) {
                if (wasShadow) movePreservingLook(p, returnPos);
                else sendPosition(p, returnPos, yaw, pitch);
            } else GameUtils.teleportBackToRoom(p);
        }
        activeLevel = null;
        if (cooldown > 0) {
            readyAt = Math.max(readyAt, now(p) + cooldown);
            SREAbilityPlayerComponent.KEY.get(p).setSkillCooldown(SKILL, cooldown);
        }
        ScattererVisuals.send(p, 0, p.position(), 0);
        sync();
    }

    private static Vec3 recoverPosition(ServerPlayer p, Vec3 point) {
        for (int i = 1; i <= 2; i++) {
            for (Direction side : Direction.values()) {
                Vec3 probe = point.add(side.getStepX() * i, side.getStepY() * i, side.getStepZ() * i);
                if (ScattererMotion.standing(p, probe)) return probe;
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
            int elapsed = Mth.clamp((int) (DELAY - (possessionEnd - tick)), 0, DELAY);
            flags |= (elapsed & 63) << 2;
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
                || (activeLevel != null && p.level() != activeLevel)) { finish(p, false, 0); echoModel = null; return; }
        tickEcho(p, tick);
        org.agmas.noellesroles.init.RoleShopHandler.syncScattererCorePrice(p);
        int bought = purchases(p).count;
        if (corePurchasedCount != bought) { corePurchasedCount = bought; sync(); }
        if (!moving()) return;
        if (MeetingManager.isActive() || GameUtils.isTimeFrozen(p.level())) {
            if (shadow()) finish(p, true, 0);
            else if (phase != Phase.COLLAPSED) finish(p, true, COOLDOWNS[tier(p)]);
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
                sendForm(p);
                if (preferredForm != 0) requestForm(preferredForm, preferredFace);
                sendSync(p, tick);
            } else if (phase == Phase.REFORMING) doReform(p);
            else finish(p, true, phase == Phase.COLLAPSED ? 1200 : phase == Phase.SHADOW ? 0 : COOLDOWNS[tier(p)]);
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

        if (phase == Phase.SCATTER && form == 3 && (stepButtons & ScattererMotion.BUTTON_JUMP) != 0 && canMove) {
            requestForm(0, null);
        }

        if (phase == Phase.SCATTER || phase == Phase.COLLAPSED || shadow()) {
            if (motionState == null) motionState = ScattererMotion.State.at(p.position());
            var move = ScattererMotion.step(p, form, shadow(), isImmobileForm(),
                    canMove ? side : 0, canMove ? forward : 0, stepButtons, yaw, pitch, motionState);
            motionState = move;
            if (!shadow() && ScattererMotion.standing(p, move.pos())) safe = move.pos();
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
        history[Math.floorMod(tick, history.length)] = new PoseFrame(p.position(), p.getYRot(), p.getXRot(),
                (p.isShiftKeyDown() ? 1 : 0) | (p.swinging ? 2 : 0) | (p.isSprinting() ? 4 : 0));
        if (echoModel == null) return;
        if (tick >= echoEnds || MeetingManager.isActive()) { echoModel = null; return; }
        if (tick < echoEnds - 200 || tick % 2 != 0) return;
        PoseFrame frame = history[Math.floorMod(tick - DELAY, history.length)];
        if (frame == null || !ScattererMotion.inside(p, frame.pos())) return;
        ScattererVisuals.sendEcho(p, echoModel, frame.pos(), frame.yaw(), frame.pitch(), frame.flags());
    }

    private void doReform(ServerPlayer p) {
        Vec3 point = reformPoint;
        if (!canAct(p) || point == null || !ScattererMotion.standing(p, point) || !visible(p, p.getEyePosition(), point.add(0, .06, 0))) {
            finish(p, true, COOLDOWNS[tier(p)]);
            return;
        }
        finish(p, false, COOLDOWNS[tier(p)]);
        sendPosition(p, point, yaw, pitch);
        p.playSound(SoundEvents.AMETHYST_BLOCK_BREAK, .9F, .72F);
        if (!p.getCooldowns().isOnCooldown(TMMItems.KNIFE)) p.getCooldowns().addCooldown(TMMItems.KNIFE, 120);
        ServerPlayer target = p.serverLevel().players().stream().filter(other -> enemy(p, other)
                && other.getBoundingBox().intersects(new AABB(point.x - .58, point.y, point.z - .58, point.x + .58, point.y + 1.7, point.z + .58))
                && visible(p, point.add(0, .5, 0), other.getBoundingBox().getCenter()))
                .min(Comparator.comparingDouble(other -> other.distanceToSqr(point))).orElse(null);
        ScattererVisuals.send(p, 4, point, target != null ? 28 : 18, target != null ? 1 : 0);
        if (target != null) GameUtils.killPlayer(target, true, p, REFORM);
    }

    private static boolean visible(ServerPlayer p, Vec3 start, Vec3 end) {
        return p.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }
    private static void warn(ServerPlayer p, Vec3 point, int mode) {
        ScattererVisuals.send(p, mode, point, 20);
        p.serverLevel().playSound(null, point.x, point.y, point.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, .53F);
    }

    public void beforeCorpse(ServerPlayer p) { removeCopy(p); }

    @Override public void clear() {
        if (player instanceof ServerPlayer p) { finish(p, true, 0); removeCopy(p); }
    }
    @Override public boolean shouldSyncWith(ServerPlayer viewer) { return player == viewer; }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("phase", phase.ordinal());
        tag.putInt("form", form);
        tag.putInt("preferredForm", preferredForm);
        tag.putInt("purchases", corePurchasedCount);
        UUID face = displayedFace();
        if (face != null) tag.putUUID("activeFace", face);
        ListTag list = new ListTag();
        unlocked.forEach((uuid, name) -> { CompoundTag row = new CompoundTag(); row.putUUID("id", uuid); row.putString("name", name); list.add(row); });
        tag.put("faces", list);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (!player.level().isClientSide()) return;
        phase = Phase.values()[Mth.clamp(tag.getInt("phase"), 0, Phase.values().length - 1)];
        form = Mth.clamp(tag.getInt("form"), 0, 4);
        preferredForm = Mth.clamp(tag.getInt("preferredForm"), 0, 4);
        corePurchasedCount = tag.getInt("purchases");
        UUID face = tag.hasUUID("activeFace") ? tag.getUUID("activeFace") : null;
        if (phase == Phase.HUMAN || phase == Phase.TRANSITION) {
            preferredFace = face;
            borrowedTarget = null;
        } else {
            borrowedTarget = face;
        }
        unlocked.clear();
        ListTag list = tag.getList("faces", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag row = list.getCompound(i);
            if (row.hasUUID("id")) unlocked.put(row.getUUID("id"), row.getString("name"));
        }
        player.refreshDimensions();
    }
}
