package org.agmas.noellesroles.wheelchair.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.wheelchair.*;
import org.lwjgl.glfw.GLFW;

public final class ChairClient {
    public static final KeyMapping FOLLOW = new KeyMapping("key.noellesroles.chair_follow", GLFW.GLFW_KEY_LEFT_ALT, "key.categories.misc");
    private static final KeyMapping MANAGE = new KeyMapping("key.noellesroles.chair", GLFW.GLFW_KEY_KP_8, "key.categories.misc");
    private static final java.util.Map<net.minecraft.world.item.Item,ChairData.ModuleInstance> templates=new java.util.HashMap<>();
    public static net.minecraft.world.item.ItemStack catalogStack(net.minecraft.world.item.ItemStack stack) {
        var module=templates.get(stack.getItem());
        if (module==null) return stack;
        var copy=stack.copy();
        copy.set(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE,module);
        return copy;
    }
    public static void toggleBearing(ModularWheelchairEntity chair) {
        ClientPlayNetworking.send(new ChairManagement.Request(chair.getId(), 0, "bearing_toggle", "", ""));
    }

    private static boolean opening;
    private static net.minecraft.client.gui.screens.Screen pendingParent;

    public static void openFromInventory(net.minecraft.client.gui.screens.Screen parent, int menuSlotIndex) {
        opening = true;
        pendingParent = parent;
        ClientPlayNetworking.send(new ChairManagement.Request(-100 - menuSlotIndex, 0, "open", "", ""));
    }

    private static int findPlayerInventoryMenuSlot(net.minecraft.world.entity.player.Player player, net.minecraft.world.inventory.Slot slot) {
        if (slot instanceof CreativeModuleSlot || slot.container != player.getInventory()) return -1;
        var stack = slot.getItem();
        if (stack.isEmpty()) return -1;
        for (var owned : player.inventoryMenu.slots) {
            if (owned == slot || (owned.container == player.getInventory() && owned.getItem() == stack)) {
                return owned.index;
            }
        }
        return -1;
    }
    private record AimState(int part, byte tool, long cooldownEnd, boolean attached, int charge,
                            net.minecraft.world.item.ItemStack round, long loadStart) {}
    private static AimState aim;

    public static boolean isAiming() { return aim != null; }
    public static boolean aimInput(boolean fire) {
        if (!isAiming()) return false;
        ClientPlayNetworking.send(new ChairManagement.Request(aim.part(),0,fire ? "fire" : "leave_aim","",""));
        return true;
    }
    public static void register() {
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.screen != null || mc.options.hideGui || mc.level == null) return;
            if (isAiming()) {
                int x = g.guiWidth()/2, y = g.guiHeight()/2+14;
                net.minecraft.network.chat.Component status;
                int fill = -1;
                if (aim.tool() < 0) {
                    status = aim.round().isEmpty() ? net.minecraft.network.chat.Component.translatable("chair.cannon_empty")
                        : net.minecraft.network.chat.Component.translatable("chair.cannon_loaded",aim.round().getHoverName());
                    if (aim.loadStart() >= 0) {
                        long elapsed = mc.level.getGameTime() - aim.loadStart();
                        fill = (int)Math.clamp(elapsed,0L,(long)ChairCannon.LOAD_TICKS) * 64 / ChairCannon.LOAD_TICKS;
                    }
                } else {
                    long remain = aim.cooldownEnd() - mc.level.getGameTime();
                    int seconds = (int)Math.max(0, (remain + 19) / 20);
                    if (aim.tool() == org.agmas.noellesroles.wheelchair.ChairToolAim.GRAPPLE) {
                        status = aim.attached() ? net.minecraft.network.chat.Component.translatable("chair.grapple_attached")
                            : remain > 0 ? net.minecraft.network.chat.Component.translatable("chair.grapple_cd", seconds)
                            : net.minecraft.network.chat.Component.translatable("chair.grapple_ready");
                        if (aim.attached() && mc.level.getEntity(aim.part()) instanceof WheelchairModuleEntity part) {
                            var chair = part.chair();
                            if (chair != null && chair.ropeLength() > 0) {
                                status = net.minecraft.network.chat.Component.translatable("chair.grapple_length",
                                    String.format(java.util.Locale.ROOT, "%.1f", chair.ropeLength()));
                            }
                        }
                    } else {
                        int cost = org.agmas.noellesroles.wheelchair.ChairShockGun.SHOT_COST;
                        fill = Math.clamp(aim.charge(), 0, cost) * 64 / cost;
                        status = aim.charge() < cost ? net.minecraft.network.chat.Component.translatable("chair.shock_no_charge", aim.charge())
                            : net.minecraft.network.chat.Component.translatable("chair.shock_ready", aim.charge());
                    }
                }
                g.drawCenteredString(mc.font,status,x,y,0xfff4dc);
                if (fill >= 0) {
                    g.fill(x-32,y+12,x+32,y+16,0xff403b36);
                    g.fill(x-32,y+12,x-32+fill,y+16,0xffffcc68);
                }
                return;
            }
            if (mc.hitResult instanceof EntityHitResult hit
                    && hit.getEntity() instanceof WheelchairModuleEntity part) {
                g.drawCenteredString(mc.font,part.description(),g.guiWidth()/2,g.guiHeight()/2+14,0xfff4dc);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ChairCannon.Aim.ID,(msg,ctx) -> aim = msg.part() < 0 ? null
            : new AimState(msg.part(), (byte)-1, -1L, false, 0, msg.round(), msg.loadStart()));
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.wheelchair.ChairToolAim.State.ID,(msg,ctx) ->
            aim = msg.part() < 0 ? null : new AimState(msg.part(), msg.tool(), msg.cooldownEnd(),
                msg.attached(), msg.charge(), net.minecraft.world.item.ItemStack.EMPTY, -1L));
        ClientPlayNetworking.registerGlobalReceiver(CreativeModuleDefaults.Update.ID,(message,ctx) ->
            templates.put(message.stack().getItem(),message.stack().get(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE)));
        KeyBindingHelper.registerKeyBinding(MANAGE);
        KeyBindingHelper.registerKeyBinding(FOLLOW);
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc,screen,width,height) -> {
            if (screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
                    || screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) {
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((current, mouseX, mouseY, button) -> {
                    if (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT || mc.player == null) return true;
                    if (!(current instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container)
                            || !container.getMenu().getCarried().isEmpty()) return true;
                    var slot = ((org.agmas.noellesroles.mixin.ChairHoveredSlotAccessor) current).chairHoveredSlot();
                    if (slot == null || !slot.hasItem() || !(slot.getItem().getItem() instanceof ModularChairItem)) return true;
                    int menuSlot = findPlayerInventoryMenuSlot(mc.player, slot);
                    if (menuSlot < 0) return true;
                    mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    openFromInventory(current, menuSlot);
                    return false;
                });
            }
            if (!(screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen)) return;
            net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen).register((current,key,scan,mods) -> {
                if (!MANAGE.matches(key,scan) || mc.player == null || !mc.player.isCreative()) return true;
                var slot=((org.agmas.noellesroles.mixin.ChairHoveredSlotAccessor)current).chairHoveredSlot();
                if (slot == null || !slot.getItem().has(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE)) return true;
                boolean catalog=slot instanceof CreativeModuleSlot && CreativeModuleSlot.isCatalogTab();
                var stack=slot.getItem();
                int inventorySlot=-1;
                if (!catalog) {
                    for (var owned : mc.player.inventoryMenu.slots) {
                        if (owned.container==mc.player.getInventory() && owned.getItem()==stack) {
                            inventorySlot=owned.index;
                            break;
                        }
                    }
                    if (inventorySlot<0) return true;
                }
                mc.setScreen(new ChairScreen(current,stack,catalog,inventorySlot));
                return false;
            });
        });
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player,level,hand,target,hit) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (level.isClientSide && !player.isSpectator() && target instanceof WheelchairModuleEntity part && part.occupied()
                && com.mojang.blaze3d.platform.InputConstants.isKeyDown(mc.getWindow().getWindow(),GLFW.GLFW_KEY_R)) {
                mc.setScreen(new RotationScreen(part));
                return net.minecraft.world.InteractionResult.FAIL;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        ClientPlayNetworking.registerGlobalReceiver(ChairGuide.ID, (guide, ctx) -> ChairGuide.client = guide);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            templates.clear();
            aim = null;
            ChairGuide.client = new ChairGuide(java.util.Map.of(), java.util.Map.of());
        });
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (mc.player != null && mc.player.getVehicle() instanceof ModularWheelchairEntity chair
                    && chair.getControllingPassenger() == mc.player) {
                long window = mc.getWindow().getWindow();
                boolean ctrl = com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                    || com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
                chair.setFlightInput(mc.screen == null && mc.options.keyJump.isDown(), mc.screen == null && ctrl);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (MANAGE.consumeClick()) {
                if (mc.screen == null && mc.player != null
                    && mc.hitResult instanceof EntityHitResult hit
                    && (hit.getEntity() instanceof ModularWheelchairEntity || hit.getEntity() instanceof WheelchairModuleEntity)) {
                    opening = true;
                    pendingParent = null;
                    ClientPlayNetworking.send(new ChairManagement.Request(hit.getEntity().getId(), 0, "open", "", ""));
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ChairManagement.View.ID, (packet, ctx) -> {
            var view = joinView(packet);
            if (view == null) return;
            var mc = ctx.client();
            if (mc.screen instanceof ChairScreen screen && screen.entity == view.entity()) {
                if (view.json().isEmpty()) mc.setScreen(screen.parentScreen());
                else screen.update(view);
            } else if (opening && !view.json().isEmpty() && (pendingParent == null ? mc.screen == null : mc.screen == pendingParent)) {
                var parent = pendingParent;
                pendingParent = null;
                mc.setScreen(new ChairScreen(parent, view));
            }
            opening = false;
            if (view.json().isEmpty()) pendingParent = null;
        });
    }

    private static StringBuilder chunks;
    private static int nextPart, chunkEntity, chunkRevision;

    private static ChairManagement.View joinView(ChairManagement.View packet) {
        if (packet.part() == 0) {
            chunks = null;
            if (!packet.more()) return packet;
            chunks = new StringBuilder();
            nextPart = 0;
            chunkEntity = packet.entity();
            chunkRevision = packet.revision();
        }
        if (chunks == null || packet.part() != nextPart || chunkEntity != packet.entity()
                || chunkRevision != packet.revision()) {
            chunks = null;
            return null;
        }
        chunks.append(packet.json());
        nextPart++;
        if (packet.more()) return null;
        var result = new ChairManagement.View(chunkEntity, chunkRevision, packet.editable(), chunks.toString());
        chunks = null;
        return result;
    }
}
