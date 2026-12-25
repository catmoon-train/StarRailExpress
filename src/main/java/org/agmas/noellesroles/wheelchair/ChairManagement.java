package org.agmas.noellesroles.wheelchair;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import org.agmas.noellesroles.init.ModItems;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import static org.agmas.noellesroles.wheelchair.ChairData.*;

public final class ChairManagement {
    public record Request(int entity, int revision, String action, String slot, String value) implements CustomPacketPayload {
        public static final Type<Request> ID = new Type<>(Noellesroles.id("chair_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.entity); b.writeVarInt(p.revision); b.writeUtf(p.action, 16); b.writeUtf(p.slot, 48); b.writeUtf(p.value, 4096); },
            b -> new Request(b.readVarInt(), b.readVarInt(), b.readUtf(16), b.readUtf(48), b.readUtf(4096)));
        public Type<Request> type() { return ID; }
    }

    public record View(int entity, int revision, boolean editable, String json, int part, boolean more) implements CustomPacketPayload {
        public View(int entity, int revision, boolean editable, String json) {
            this(entity, revision, editable, json, 0, false);
        }
        public static final Type<View> ID = new Type<>(Noellesroles.id("chair_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.entity); b.writeVarInt(p.revision); b.writeBoolean(p.editable); b.writeUtf(p.json, 262144); b.writeVarInt(p.part); b.writeBoolean(p.more); },
            b -> new View(b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readUtf(262144), b.readVarInt(), b.readBoolean()));
        public Type<View> type() { return ID; }
    }

    private static final int ITEM_ENTITY_OFFSET = -100;

    private static final class GuiWork {
        final String slotId;
        final boolean installing;
        final int moduleInvSlot;
        final ItemStack expectedStack;
        final String moduleType;
        final Gate gate;
        final ModuleInteractionCondition condition;
        final ModuleInteractionCondition.Context ctx;
        int elapsed;
        int lastSyncedTick;

        GuiWork(String slotId, boolean installing, int moduleInvSlot, ItemStack expectedStack, String moduleType,
                Gate gate, ModuleInteractionCondition condition, ModuleInteractionCondition.Context ctx) {
            this.slotId = slotId;
            this.installing = installing;
            this.moduleInvSlot = moduleInvSlot;
            this.expectedStack = expectedStack;
            this.moduleType = moduleType;
            this.gate = gate;
            this.condition = condition;
            this.ctx = ctx;
        }
    }

    private static final class Session {
        final @Nullable UUID chairUuid;
        private ItemStack editedStack;
        final int menuSlot;
        final int chairContainerSlot;
        final int viewEntityId;
        final @Nullable ChairAssemblyState itemState;
        @Nullable GuiWork work;

        Session(UUID chairUuid, int viewEntityId) {
            this.chairUuid = chairUuid;
            this.menuSlot = -1;
            this.chairContainerSlot = -1;
            this.viewEntityId = viewEntityId;
            this.itemState = null;
        }

        Session(int menuSlot, int chairContainerSlot, ChairAssemblyState itemState) {
            this.chairUuid = null;
            this.menuSlot = menuSlot;
            this.chairContainerSlot = chairContainerSlot;
            this.viewEntityId = ITEM_ENTITY_OFFSET - menuSlot;
            this.itemState = itemState;
        }

        boolean isItemMode() { return itemState != null; }

        @Nullable ModularWheelchairEntity resolveEntity(ServerPlayer p) {
            if (chairUuid == null) return null;
            var e = p.serverLevel().getEntity(chairUuid);
            return e instanceof ModularWheelchairEntity chair && chair.isAlive() ? chair : null;
        }

        @Nullable ItemStack resolveChairStack(ServerPlayer p) {
            if (!isItemMode() || menuSlot < 0 || menuSlot >= p.inventoryMenu.slots.size()) return null;
            Slot slot = p.inventoryMenu.getSlot(menuSlot);
            if (slot.container != p.getInventory()) return null;
            ItemStack stack = slot.getItem();
            return stack == editedStack && stack.getItem() instanceof ModularChairItem ? stack : null;
        }

        boolean isValid(ServerPlayer p) {
            if (!p.isAlive() || p.hasDisconnected()) return false;
            if (isItemMode()) {
                return !p.isSpectator() && resolveChairStack(p) != null;
            }
            var chair = resolveEntity(p);
            return chair != null && p.distanceToSqr(chair) <= 64;
        }

        boolean isEditable(ServerPlayer p) {
            if (p.isSpectator()) return false;
            if (p.isCreative()) return true;
            if (isItemMode()) {
                ItemStack stack = resolveChairStack(p);
                return stack != null && WheelchairLockItem.allows(p, stack.get(ModDataComponentTypes.WHEELCHAIR_LOCK));
            }
            var chair = resolveEntity(p);
            return chair != null && WheelchairLockItem.allows(p, chair.getVehicleLock());
        }

        int revision(ServerPlayer p) {
            if (isItemMode()) return itemState.revision();
            var chair = resolveEntity(p);
            return chair == null ? -1 : chair.revision;
        }

        Map<String, SlotSpec> slots(ServerPlayer p) {
            if (isItemMode()) return itemState.slots;
            var chair = resolveEntity(p);
            return chair == null ? Map.of() : chair.slots;
        }

        Map<String, ModuleInstance> modules(ServerPlayer p) {
            if (isItemMode()) return itemState.modules;
            var chair = resolveEntity(p);
            return chair == null ? Map.of() : chair.modules;
        }

        int slotLimit(ServerPlayer p) {
            if (isItemMode()) return itemState.slotLimit();
            var chair = resolveEntity(p);
            return chair == null ? WheelchairAssembly.DEFAULT_SLOT_LIMIT : chair.slotLimit();
        }

        ChairFrame frame(ServerPlayer p) {
            if (isItemMode()) return itemState.frame();
            var chair = resolveEntity(p);
            return chair == null ? ChairFrame.STANDARD : chair.frame();
        }

        boolean hasChildren(ServerPlayer p, String path) {
            if (isItemMode()) return itemState.hasChildren(path);
            var chair = resolveEntity(p);
            return chair != null && chair.hasChildren(path);
        }

        SlotSpec oriented(ServerPlayer p, String id) {
            if (isItemMode()) return itemState.oriented(id);
            var chair = resolveEntity(p);
            return chair.oriented(id);
        }

        void rotate(ServerPlayer p, String id, float angle) {
            if (isItemMode()) itemState.rotate(id, angle);
            else resolveEntity(p).rotate(id, angle);
        }

        void setSlotLimit(ServerPlayer p, int limit) {
            if (isItemMode()) itemState.setSlotLimit(limit);
            else resolveEntity(p).setSlotLimit(limit);
        }

        boolean canInstall(ServerPlayer p, String id, ModuleInstance module, boolean ignoreRules) {
            var state = isItemMode() ? itemState : resolveEntity(p).assemblyState;
            return state.canInstall(id, module, ignoreRules, p.isCreative());
        }

        boolean installTree(ServerPlayer p, String id, ModuleInstance root, ItemStack stack, boolean ignoreRules) {
            var state = isItemMode() ? itemState : resolveEntity(p).assemblyState;
            return state.installTree(id, root, stack, ignoreRules, p.isCreative());
        }

        void replaceModule(ServerPlayer p, String id, @Nullable ModuleInstance next, boolean ignoreRules) {
            if (isItemMode()) itemState.replaceModule(id, next, ignoreRules);
            else resolveEntity(p).replaceModule(id, next, ignoreRules);
        }

        ItemStack removeTree(ServerPlayer p, String id) {
            if (isItemMode()) return itemState.removeTree(id);
            return resolveEntity(p).removeTree(id);
        }

        void removeTreeSilent(ServerPlayer p, String id) {
            if (isItemMode()) itemState.removeTreeSilent(id);
            else resolveEntity(p).removeTreeSilent(id);
        }

        ItemStack copyTree(ServerPlayer p, String id) {
            if (isItemMode()) return itemState.copyTree(id);
            return resolveEntity(p).copyTree(id);
        }

        void updateSlot(ServerPlayer p, String id, SlotSpec spec, boolean ignoreRules) {
            if (isItemMode()) itemState.updateSlot(id, spec, ignoreRules);
            else resolveEntity(p).updateSlot(id, spec, ignoreRules);
        }

        void deleteSlot(ServerPlayer p, String id) {
            if (isItemMode()) {
                itemState.slots.remove(id);
                itemState.bumpRevision();
            } else {
                var chair = resolveEntity(p);
                chair.slots.remove(id);
                chair.changed(id);
            }
        }

        void commitAndSyncItem(ServerPlayer p) {
            if (isItemMode()) {
                ItemStack stack = resolveChairStack(p);
                if (stack != null) {
                    itemState.writeToStack(stack);
                    p.inventoryMenu.broadcastChanges();
                }
            }
        }
    }

    private static final Map<ServerPlayer, Session> sessions = new WeakHashMap<>();

    public static void register() {
        ChairCannon.register();
        ChairToolAim.register();
        ChairGrapple.register();
        ChairShockGun.register();
        CreativeModuleDefaults.register();
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var stack = player.getItemInHand(hand);
            if (!player.getAbilities().mayBuild && !player.isSpectator() && (stack.getItem() instanceof ModularChairItem || stack.getItem() instanceof org.agmas.noellesroles.content.item.WheelchairItem))
                return stack.getItem().useOn(new net.minecraft.world.item.context.UseOnContext(player, hand, hit));
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            if (!player.getAbilities().mayBuild && !player.isSpectator() && player.isShiftKeyDown()
                    && hand == InteractionHand.MAIN_HAND
                    && target instanceof org.agmas.noellesroles.content.entity.WheelchairEntity chair && chair.getPassengers().isEmpty())
                return chair.mobInteract(player, hand);
            return net.minecraft.world.InteractionResult.PASS;
        });
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(ChairCatalog.INSTANCE);
        PayloadTypeRegistry.playS2C().register(ChairGuide.ID, ChairGuide.STREAM);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) ->
            ServerPlayNetworking.send(player, ChairCatalog.INSTANCE.guide()));
        PayloadTypeRegistry.playC2S().register(Request.ID, Request.CODEC);
        PayloadTypeRegistry.playS2C().register(View.ID, View.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.ID, (req, ctx) -> handle(ctx.player(), req));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Session s = sessions.remove(handler.player);
            if (s != null && s.work != null) s.work.condition.cancel(s.work.ctx);
        });
        ServerTickEvents.END_SERVER_TICK.register(ChairManagement::tickGuiWork);
    }

    private static void tickGuiWork(MinecraftServer server) {
        if (sessions.isEmpty()) return;
        for (var entry : List.copyOf(sessions.entrySet())) {
            ServerPlayer p = entry.getKey();
            Session s = entry.getValue();
            if (p.server != server || s.work == null) continue;
            GuiWork w = s.work;
            if (!s.isValid(p) || !s.isEditable(p) || !hasRequiredTool(p, w.gate)
                    || p.hasEffect(ModEffects.INTERACT_BANED)) {
                cancelWork(p, s, true);
                continue;
            }
            var slots = s.slots(p);
            var modules = s.modules(p);
            if (!slots.containsKey(w.slotId)) {
                cancelWork(p, s, true);
                continue;
            }
            if (w.installing) {
                if (modules.containsKey(w.slotId) || w.moduleInvSlot < 0 || w.moduleInvSlot >= p.getInventory().getContainerSize()
                        || w.moduleInvSlot == s.chairContainerSlot) {
                    cancelWork(p, s, true);
                    continue;
                }
                ItemStack current = p.getInventory().getItem(w.moduleInvSlot);
                var mod = current.get(ModDataComponentTypes.CHAIR_MODULE);
                if (!ItemStack.matches(current, w.expectedStack) || mod == null || !s.canInstall(p, w.slotId, mod, false)) {
                    cancelWork(p, s, true);
                    continue;
                }
            } else {
                if (!modules.containsKey(w.slotId) || s.hasChildren(p, w.slotId)) {
                    cancelWork(p, s, true);
                    continue;
                }
            }

            w.elapsed++;
            var res = w.condition.tick(w.ctx, w.elapsed);
            if (res == ModuleInteractionCondition.Result.WAIT) {
                if (w.elapsed - w.lastSyncedTick >= 2) {
                    w.lastSyncedTick = w.elapsed;
                    sendView(p, s, null);
                }
                continue;
            }
            if (res == ModuleInteractionCondition.Result.CANCEL) {
                cancelWork(p, s, true);
                continue;
            }
            // 完成安装或拆卸并二次复核物品，防止读条期间切换/丢弃物品导致刷物品。
            s.work = null;
            if (w.installing) {
                ItemStack source = p.getInventory().getItem(w.moduleInvSlot);
                var mod = source.get(ModDataComponentTypes.CHAIR_MODULE);
                if (mod != null && ItemStack.matches(source, w.expectedStack) && s.installTree(p, w.slotId, mod, source, false)) {
                    source.consume(1, p);
                    if (s.isItemMode()) s.commitAndSyncItem(p);
                    else p.inventoryMenu.broadcastChanges();
                    ModularWheelchairEntity.tell(p, "done");
                } else {
                    ModularWheelchairEntity.tell(p, "invalid");
                }
            } else {
                if (s.modules(p).containsKey(w.slotId) && !s.hasChildren(p, w.slotId)) {
                    ItemStack removed = s.removeTree(p, w.slotId);
                    p.getInventory().placeItemBackInInventory(removed);
                    if (s.isItemMode()) s.commitAndSyncItem(p);
                    else p.inventoryMenu.broadcastChanges();
                    ModularWheelchairEntity.tell(p, "done");
                } else {
                    ModularWheelchairEntity.tell(p, "invalid");
                }
            }
            sendView(p, s, null);
        }
    }

    private static void cancelWork(ServerPlayer p, Session s, boolean notifyClient) {
        if (s.work != null) {
            s.work.condition.cancel(s.work.ctx);
            s.work = null;
        }
        if (notifyClient) {
            if (s.isValid(p)) sendView(p, s, null);
            else {
                sessions.remove(p);
                ServerPlayNetworking.send(p, new View(s.viewEntityId, -1, false, ""));
            }
        }
    }

    private static boolean hasRequiredTool(ServerPlayer p, Gate gate) {
        if (p.isCreative() || gate.tool().isEmpty()) return true;
        ResourceLocation toolId = gate.tool().get();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(toolId)) return true;
        }
        return false;
    }

    private static void handle(ServerPlayer p, Request req) {
        // 禁止右键交互（交互封印）：管理界面（小键盘 8 与背包内右键轮椅物品）、
        // 模块开火、轴承切换都走自定义包与屏幕点击，客户端左右键封印拦不到，必须服务端拒绝。
        if (p.hasEffect(ModEffects.INTERACT_BANED)) {
            // 回一个空视图，让客户端收起管理界面并清掉 ChairClient 的 opening 状态。
            ServerPlayNetworking.send(p, new View(req.entity, -1, false, ""));
            ModularWheelchairEntity.tell(p, "interact_baned");
            return;
        }
        if ("bearing_toggle".equals(req.action)) {
            if (p.getVehicle() instanceof ModularWheelchairEntity chair && chair.getId() == req.entity)
                chair.toggleBearing(p);
            return;
        }
        if (req.action.equals("fire") || req.action.equals("leave_aim")) {
            boolean fire = req.action.equals("fire");
            var target = p.level().getEntity(req.entity);
            String behavior = "";
            if (target instanceof WheelchairModuleEntity part && part.chair() != null) {
                var module = part.chair().modules.get(part.slot());
                var def = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
                behavior = def == null ? "" : def.behavior();
            }
            switch (behavior) {
                case "grapple" -> ChairGrapple.input(p, req.entity, fire);
                case "shock_gun" -> ChairShockGun.input(p, req.entity, fire);
                default -> ChairCannon.input(p, req.entity, fire);
            }
            return;
        }
        if ("catalog_default".equals(req.action)) {
            if (p.isCreative()) {
                try { CreativeModuleDefaults.edit(p, JsonParser.parseString(req.value).getAsJsonObject()); }
                catch (RuntimeException invalid) { ModularWheelchairEntity.tell(p, "invalid"); }
            }
            return;
        }
        if ("rotate".equals(req.action)) {
            var target = p.level().getEntity(req.entity);
            var chair = target instanceof WheelchairModuleEntity part ? part.chair() : target instanceof ModularWheelchairEntity c ? c : null;
            if (chair != null && chair.isAlive() && p.isAlive() && !p.isSpectator() && target instanceof WheelchairModuleEntity part
                    && p.canInteractWithEntity(part, 0) && p.hasLineOfSight(part)
                    && chair.modules.containsKey(part.slot()) && chair.requireLockAccess(p)) {
                try {
                    float angle = Float.parseFloat(req.value);
                    if (Float.isFinite(angle)) chair.rotate(part.slot(), Mth.wrapDegrees(angle));
                } catch (NumberFormatException ignored) {}
            }
            return;
        }

        // 约定 req.entity <= -100 表示打开背包槽位 (-100 - menuSlot) 中的轮椅物品。
        if ("open".equals(req.action)) {
            Session prev = sessions.remove(p);
            if (prev != null && prev.work != null) prev.work.condition.cancel(prev.work.ctx);

            if (req.entity <= ITEM_ENTITY_OFFSET) {
                int menuSlot = ITEM_ENTITY_OFFSET - req.entity;
                if (!p.isAlive() || p.isSpectator() || menuSlot < 0 || menuSlot >= p.inventoryMenu.slots.size()) {
                    ServerPlayNetworking.send(p, new View(req.entity, -1, false, ""));
                    return;
                }
                Slot slot = p.inventoryMenu.getSlot(menuSlot);
                ItemStack stack = slot.getItem();
                if (slot.container != p.getInventory() || !(stack.getItem() instanceof ModularChairItem)) {
                    ServerPlayNetworking.send(p, new View(req.entity, -1, false, ""));
                    return;
                }
                var lockId = stack.get(ModDataComponentTypes.WHEELCHAIR_LOCK);
                if (!p.isCreative() && !WheelchairLockItem.allows(p, lockId)) {
                    WheelchairLockItem.requireAccess(p, lockId);
                }
                Session session = new Session(menuSlot, slot.getContainerSlot(), ChairAssemblyState.fromStack(stack));
                session.editedStack = stack;
                sessions.put(p, session);
                sendView(p, session, null);
                return;
            }

            var target = p.level().getEntity(req.entity);
            var chair = target instanceof WheelchairModuleEntity part ? part.chair() : target instanceof ModularWheelchairEntity c ? c : null;
            if (chair == null || !chair.isAlive() || p.distanceToSqr(chair) > 64) {
                ServerPlayNetworking.send(p, new View(req.entity, -1, false, ""));
                return;
            }
            if (!p.isCreative() && !p.isSpectator() && !WheelchairLockItem.allows(p, chair.getVehicleLock())) {
                WheelchairLockItem.requireAccess(p, chair.getVehicleLock());
            }
            Session session = new Session(chair.getUUID(), chair.getId());
            sessions.put(p, session);
            String selectedModule = target instanceof WheelchairModuleEntity part && chair.modules.containsKey(part.slot()) ? part.slot() : null;
            sendView(p, session, selectedModule);
            return;
        }

        Session session = sessions.get(p);
        if (session == null || session.viewEntityId != req.entity || !session.isValid(p)) {
            if (session != null && session.work != null) session.work.condition.cancel(session.work.ctx);
            sessions.remove(p);
            ServerPlayNetworking.send(p, new View(req.entity, -1, false, ""));
            return;
        }
        if ("close".equals(req.action)) {
            if (session.work != null) session.work.condition.cancel(session.work.ctx);
            sessions.remove(p);
            return;
        }
        if ("cancel_work".equals(req.action)) {
            cancelWork(p, session, true);
            return;
        }
        if ("refresh".equals(req.action)) {
            sendView(p, session, null);
            return;
        }

        if (!session.isEditable(p)) {
            if (!p.isSpectator()) ModularWheelchairEntity.tell(p, "lock.required", "");
            sendView(p, session, null);
            return;
        }
        if (req.revision != session.revision(p)) {
            ModularWheelchairEntity.tell(p, "stale");
            sendView(p, session, null);
            return;
        }
        try {
            if ("pack".equals(req.action)) {
                var chair = session.resolveEntity(p);
                if (chair == null) throw new IllegalArgumentException();
                if (chair.packVehicle(p)) {
                    sessions.remove(p);
                    ServerPlayNetworking.send(p, new View(req.entity, -1, false, ""));
                    return;
                }
            } else {
                edit(p, session, req);
            }
        } catch (RuntimeException invalid) {
            ModularWheelchairEntity.tell(p, "invalid");
        }
        sendView(p, session, null);
    }

    private static void sendView(ServerPlayer p, Session session, @Nullable String selectedModule) {
        JsonObject data = new JsonObject();
        JsonObject slots = new JsonObject();
        var slotMap = session.slots(p);
        var modMap = session.modules(p);
        // 每个模块的重量只向祖先累加一次，避免每个挂点都扫描整车。
        var weights = new HashMap<String, Long>();
        modMap.forEach((path, module) -> {
            var definition = ChairCatalog.INSTANCE.definitions.get(module.type());
            long weight = definition == null ? 1001 : definition.weight();
            for (String key = path; !key.isEmpty(); key = ChairAssemblyState.parent(key))
                weights.merge(key, weight, Long::sum);
        });
        slotMap.forEach((key, slot) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("weight", weights.getOrDefault(key, 0L));
            entry.add("spec", SlotSpec.CODEC.encodeStart(JsonOps.INSTANCE, slot).getOrThrow());
            var m = modMap.get(key);
            if (m != null) {
                entry.addProperty("rotation", m.rotation());
                entry.addProperty("module", m.type().toString());
                entry.addProperty("charge", m.charge());
                entry.addProperty("cargo", m.cargo().size());
                entry.addProperty("enabled", m.enabled());
                entry.addProperty("connected", m.connected());
                var definition = ChairCatalog.INSTANCE.definitions.get(m.type());
                if (definition != null) entry.add("properties", new Gson().toJsonTree(m.properties(definition)));
                if (definition != null && definition.behavior().equals("cargo")) entry.addProperty("capacity", m.capacity(definition));
            }
            slots.add(key, entry);
        });
        data.addProperty("slotLimit", session.slotLimit(p));
        data.addProperty("frame", session.frame(p).name());
        data.addProperty("creative", p.isCreative());
        data.addProperty("fromInventory", session.isItemMode());
        UUID lockId = null;
        if (session.isItemMode()) {
            ItemStack stack = session.resolveChairStack(p);
            if (stack != null) lockId = stack.get(ModDataComponentTypes.WHEELCHAIR_LOCK);
        } else if (session.resolveEntity(p) != null) {
            lockId = session.resolveEntity(p).getVehicleLock();
        }
        data.addProperty("lock", lockId == null ? "" : WheelchairLockItem.label(lockId));
        data.add("slots", slots);
        if (selectedModule != null) {
            data.addProperty("selectedModule", selectedModule);
        }

        JsonObject catalog = new JsonObject();
        ChairCatalog.INSTANCE.definitions.forEach((key, def) ->
                catalog.add(key.toString(), ModuleDefinition.CODEC.encodeStart(JsonOps.INSTANCE, def).getOrThrow()));
        data.add("catalog", catalog);

        JsonArray invModules = new JsonArray();
        JsonArray ownedTools = new JsonArray();
        Set<String> toolSet = new LinkedHashSet<>();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (i == session.chairContainerSlot) continue;
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            if (toolSet.add(itemId)) ownedTools.add(itemId);
            var mod = stack.get(ModDataComponentTypes.CHAIR_MODULE);
            if (mod != null) {
                var def = ChairCatalog.INSTANCE.definitions.get(mod.type());
                JsonObject mObj = new JsonObject();
                mObj.addProperty("invIndex", i);
                mObj.addProperty("module", mod.type().toString());
                mObj.addProperty("charge", mod.charge());
                mObj.addProperty("cargo", mod.cargo().size());
                mObj.addProperty("enabled", mod.enabled());
                mObj.addProperty("rotation", mod.rotation());
                mObj.addProperty("connected", mod.connected());
                if (def != null) mObj.add("properties", new Gson().toJsonTree(mod.properties(def)));
                mObj.addProperty("hasTree", stack.has(ModDataComponentTypes.CHAIR_ASSEMBLY));
                invModules.add(mObj);
            }
        }
        data.add("inventoryModules", invModules);
        data.add("ownedTools", ownedTools);

        if (session.work != null) {
            JsonObject workObj = new JsonObject();
            workObj.addProperty("slot", session.work.slotId);
            workObj.addProperty("installing", session.work.installing);
            workObj.addProperty("module", session.work.moduleType);
            workObj.addProperty("elapsed", session.work.elapsed);
            workObj.addProperty("total", Math.max(1, session.work.gate.ticks()));
            data.add("work", workObj);
        }

        String json = data.toString();
        int revision = session.revision(p);
        boolean editable = session.isEditable(p);
        // 同一连接按序传送，分片时不切断 UTF-16 代理对。
        for (int start = 0, part = 0; start < json.length(); part++) {
            int end = Math.min(start + 262144, json.length());
            if (Character.isHighSurrogate(json.charAt(end - 1))) end--;
            ServerPlayNetworking.send(p, new View(session.viewEntityId, revision, editable,
                    json.substring(start, end), part, end < json.length()));
            start = end;
        }
    }

    static boolean isWorkingOn(ModularWheelchairEntity chair) {
        return sessions.values().stream().anyMatch(s -> s.work != null && chair.getUUID().equals(s.chairUuid));
    }

    private static void editLock(ServerPlayer p, Session session, boolean clear) {
        if (session.work != null || (clear && !p.isCreative())) throw new IllegalArgumentException();
        var chair = session.resolveEntity(p);
        var target = session.resolveChairStack(p);
        if (chair == null && target == null) throw new IllegalArgumentException();
        var current = chair != null ? chair.getVehicleLock() : target.get(ModDataComponentTypes.WHEELCHAIR_LOCK);
        if (clear != (current != null)) {
            ModularWheelchairEntity.tell(p, "stale");
            return;
        }
        UUID id = null;
        if (!clear) {
            var inv = p.getInventory();
            ItemStack lock = ItemStack.EMPTY;
            if (p.isCreative()) {
                if (inv.getFreeSlot() < 0) {
                    ModularWheelchairEntity.tell(p, "lock.full");
                    return;
                }
                lock = new ItemStack(ModItems.WHEELCHAIR_LOCK);
            } else {
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    var candidate = inv.getItem(i);
                    if (candidate.is(ModItems.WHEELCHAIR_LOCK) && !candidate.has(ModDataComponentTypes.WHEELCHAIR_LOCK)) {
                        lock = candidate;
                        break;
                    }
                }
                if (lock.isEmpty()) {
                    ModularWheelchairEntity.tell(p, "lock.missing");
                    return;
                }
            }
            id = UUID.randomUUID();
            lock.set(ModDataComponentTypes.WHEELCHAIR_LOCK, id);
            if (p.isCreative()) inv.placeItemBackInInventory(lock);
        }
        if (chair != null) chair.setVehicleLock(id);
        else {
            if (clear) target.remove(ModDataComponentTypes.WHEELCHAIR_LOCK);
            else target.set(ModDataComponentTypes.WHEELCHAIR_LOCK, id);
            session.itemState.bumpRevision();
        }
        p.getInventory().setChanged();
        p.inventoryMenu.broadcastChanges();
        if (clear) ModularWheelchairEntity.tell(p, "lock.unlocked");
        else ModularWheelchairEntity.tell(p, "lock.locked", WheelchairLockItem.label(id));
    }

    private static void edit(ServerPlayer p, Session session, Request req) {
        if ("lock_bind".equals(req.action) || "lock_clear".equals(req.action)) {
            editLock(p, session, "lock_clear".equals(req.action));
            return;
        }
        if ("slot_limit".equals(req.action)) {
            if (!p.isCreative()) throw new IllegalArgumentException();
            session.setSlotLimit(p, Integer.parseInt(req.value));
            session.commitAndSyncItem(p);
            return;
        }
        String id = req.slot;
        if (!id.matches("[a-z0-9_-]+(/[a-z0-9_-]+)*")) throw new IllegalArgumentException();
        var slot = session.slots(p).get(id);
        var module = session.modules(p).get(id);

        switch (req.action) {
            case "rotate_slot" -> {
                if (module == null) throw new IllegalArgumentException();
                float angle = Float.parseFloat(req.value);
                if (!Float.isFinite(angle)) throw new IllegalArgumentException();
                session.rotate(p, id, Mth.wrapDegrees(angle));
                session.commitAndSyncItem(p);
                return;
            }
            case "install_inv" -> {
                if (slot == null || session.work != null) throw new IllegalArgumentException();
                boolean free = p.isCreative() && req.value.endsWith(":free");
                String rawIdx = free ? req.value.substring(0, req.value.length() - 5) : req.value;
                int invIdx = Integer.parseInt(rawIdx);
                if (invIdx < 0 || invIdx >= p.getInventory().getContainerSize() || invIdx == session.chairContainerSlot) {
                    throw new IllegalArgumentException();
                }
                ItemStack source = p.getInventory().getItem(invIdx);
                var inst = source.get(ModDataComponentTypes.CHAIR_MODULE);
                if (inst == null) throw new IllegalArgumentException();
                if (p.isCreative()) {
                    if (session.hasChildren(p, id)) throw new IllegalArgumentException();
                    var backupSlots = new TreeMap<>(session.slots(p));
                    var backupModules = new TreeMap<>(session.modules(p));
                    if (module != null) session.removeTreeSilent(p, id);
                    if (!session.installTree(p, id, inst, source, free)) {
                        session.slots(p).clear();
                        session.slots(p).putAll(backupSlots);
                        session.modules(p).clear();
                        session.modules(p).putAll(backupModules);
                        throw new IllegalArgumentException();
                    }
                    session.commitAndSyncItem(p);
                    return;
                }
                if (module != null || !session.canInstall(p, id, inst, false)) {
                    var def = ChairCatalog.INSTANCE.definitions.get(inst.type());
                    if (def != null && def.weight() > slot.load()) ModularWheelchairEntity.tell(p, "overweight", def.weight(), slot.load());
                    else ModularWheelchairEntity.tell(p, "incompatible", slot.name());
                    return;
                }
                Gate gate = slot.install();
                if (!hasRequiredTool(p, gate)) {
                    ModularWheelchairEntity.tell(p, "tool", gate.tool().map(Object::toString).orElse(""));
                    return;
                }
                var condition = ModuleInteractionCondition.Registry.find(gate.condition());
                if (condition == null) throw new IllegalArgumentException();
                var ctx = new ModuleInteractionCondition.Context(p, session.resolveEntity(p), id, InteractionHand.MAIN_HAND, gate);
                if (gate.ticks() <= 0 || condition.begin(ctx) == ModuleInteractionCondition.Result.COMPLETE) {
                    if (!session.installTree(p, id, inst, source, false)) throw new IllegalArgumentException();
                    source.consume(1, p);
                    if (session.isItemMode()) session.commitAndSyncItem(p);
                    else p.inventoryMenu.broadcastChanges();
                    ModularWheelchairEntity.tell(p, "done");
                    return;
                }
                session.work = new GuiWork(id, true, invIdx, source.copy(), inst.type().toString(), gate, condition, ctx);
                return;
            }
            case "remove" -> {
                if (module == null || session.work != null) throw new IllegalArgumentException();
                if (p.isCreative()) {
                    session.removeTreeSilent(p, id);
                    session.commitAndSyncItem(p);
                    return;
                }
                if (session.hasChildren(p, id)) {
                    ModularWheelchairEntity.tell(p, "children");
                    return;
                }
                Gate gate = slot.remove();
                if (!hasRequiredTool(p, gate)) {
                    ModularWheelchairEntity.tell(p, "tool", gate.tool().map(Object::toString).orElse(""));
                    return;
                }
                var condition = ModuleInteractionCondition.Registry.find(gate.condition());
                if (condition == null) throw new IllegalArgumentException();
                var ctx = new ModuleInteractionCondition.Context(p, session.resolveEntity(p), id, InteractionHand.MAIN_HAND, gate);
                if (gate.ticks() <= 0 || condition.begin(ctx) == ModuleInteractionCondition.Result.COMPLETE) {
                    ItemStack removed = session.removeTree(p, id);
                    p.getInventory().placeItemBackInInventory(removed);
                    if (session.isItemMode()) session.commitAndSyncItem(p);
                    else p.inventoryMenu.broadcastChanges();
                    ModularWheelchairEntity.tell(p, "done");
                    return;
                }
                session.work = new GuiWork(id, false, -1, ItemStack.EMPTY, module.type().toString(), gate, condition, ctx);
                return;
            }
        }

        // 以下动作仅允许创造模式使用。
        if (!p.isCreative()) throw new IllegalArgumentException();
        switch (req.action) {
            case "child_mount" -> {
                if (module == null) throw new IllegalArgumentException();
                var change = JsonParser.parseString(req.value).getAsJsonObject();
                String key = change.get("key").getAsString();
                String path = id + "/" + key;
                if (!key.matches("[a-z0-9_-]+") || path.length() > 48) throw new IllegalArgumentException();
                var local = SlotSpec.CODEC.parse(JsonOps.INSTANCE, change.get("spec")).getOrThrow();
                var world = ChairAssemblyState.atMount(local, session.oriented(p, id),
                        ChairCatalog.INSTANCE.definitions.get(module.type()).inheritRules());
                edit(p, session, new Request(req.entity, req.revision, "slot", path,
                        SlotSpec.CODEC.encodeStart(JsonOps.INSTANCE, world).getOrThrow().toString()));
                return;
            }
            case "slot" -> {
                var spec = SlotSpec.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(req.value)).getOrThrow();
                if ((slot == null && session.slots(p).size() >= session.slotLimit(p)) || spec.name().length() > 64
                        || !(spec.position().lengthSqr() <= 16)
                        || ModuleInteractionCondition.Registry.find(spec.install().condition()) == null
                        || ModuleInteractionCondition.Registry.find(spec.remove().condition()) == null) {
                    throw new IllegalArgumentException();
                }
                session.updateSlot(p, id, spec, true);
            }
            case "delete" -> {
                if (module != null || slot == null) throw new IllegalArgumentException();
                session.deleteSlot(p, id);
            }
            case "install", "free_install" -> {
                boolean ignore = "free_install".equals(req.action);
                var type = ResourceLocation.parse(req.value);
                var def = ChairCatalog.INSTANCE.definitions.get(type);
                if (slot == null || def == null || session.hasChildren(p, id)) throw new IllegalArgumentException();
                if (module != null && module.type().equals(type)) return;
                int initialCharge = def.behavior().equals("battery") ? def.capacity()
                        : def.behavior().equals("shock_gun") ? 100 : 0;
                var nextInstance = new ModuleInstance(type, initialCharge, false, List.of());
                if (!session.canInstall(p, id, nextInstance, ignore)) throw new IllegalArgumentException();
                session.replaceModule(p, id, nextInstance, ignore);
            }
            case "extract" -> {
                if (module == null) throw new IllegalArgumentException();
                p.getInventory().placeItemBackInInventory(session.copyTree(p, id));
                p.inventoryMenu.broadcastChanges();
            }
            case "properties" -> {
                if (module == null) throw new IllegalArgumentException();
                var values = new LinkedHashMap<String, Float>();
                JsonParser.parseString(req.value).getAsJsonObject().entrySet()
                        .forEach(e -> values.put(e.getKey(), e.getValue().getAsFloat()));
                var edited = module.editProperties(ChairCatalog.INSTANCE.definitions.get(module.type()), values);
                if (module.rotation() != edited.rotation()) session.rotate(p, id, edited.rotation());
                session.modules(p).put(id, edited);
                if (!session.isItemMode()) session.resolveEntity(p).changed(id);
                else session.itemState.bumpRevision();
            }
            default -> throw new IllegalArgumentException();
        }
        session.commitAndSyncItem(p);
    }
}
