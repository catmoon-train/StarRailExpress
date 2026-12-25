package org.agmas.noellesroles.vehicle;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.CompoundTagArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardVehicles;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.vehicle.pump.FuelPump;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

public final class Vehicles {
    public static final EntityType<VehicleEntity> CARRIAGE = EntityType.Builder.of(VehicleEntity::new, MobCategory.MISC)
            .sized(2.4f, 3.32f).clientTrackingRange(12).updateInterval(1).noSave().noSummon().build("train_carriage");
    public static final EntityType<VehicleEntity> CAR = EntityType.Builder.of(VehicleEntity::new, MobCategory.MISC)
            .sized(1.92f, 1.81f).clientTrackingRange(12).updateInterval(1).build("road_vehicle");
    public static final EntityType<TankShell> SHELL = EntityType.Builder.<TankShell>of(TankShell::new, MobCategory.MISC)
            .sized(.25f, .25f).clientTrackingRange(10).updateInterval(1).noSave().build("tank_shell");
    public static final Item AMMO = new Item(new Item.Properties().stacksTo(16));
    public static final EntityType<MechRocket> ROCKET = EntityType.Builder.<MechRocket>of(MechRocket::new, MobCategory.MISC)
            .sized(.24f, .24f).clientTrackingRange(10).updateInterval(1).noSave().build("mech_rocket");
    public static final Item ROCKET_ITEM = new Item(new Item.Properties().stacksTo(16));
    public static final Item EDITOR = new Editor();
    public static final Item LOCK = new Item(new Item.Properties().stacksTo(1));
    public static final Item LOCK_KEY = new Item(new Item.Properties().stacksTo(1));
    public static final Item CARD = new Card();
    public static final Map<String, SoundEvent> SOUNDS = new HashMap<>();

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("road_vehicle"), CAR);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("train_carriage"), CARRIAGE);
        Registry.register(BuiltInRegistries.BLOCK, Noellesroles.id("train_rail"), TrainRails.RAIL);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("tank_shell"), SHELL);
        Registry.register(BuiltInRegistries.ITEM, Noellesroles.id("tank_shell"), AMMO);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("mech_rocket"), ROCKET);
        Registry.register(BuiltInRegistries.ITEM, Noellesroles.id("mech_rocket"), ROCKET_ITEM);
        Registry.register(BuiltInRegistries.ITEM, Noellesroles.id("vehicle_editor"), EDITOR);
        Registry.register(BuiltInRegistries.ITEM, Noellesroles.id("vehicle_card"), CARD);
        Registry.register(BuiltInRegistries.ITEM, Noellesroles.id("vehicle_lock"), LOCK);
        Registry.register(BuiltInRegistries.ITEM, Noellesroles.id("vehicle_lock_key"), LOCK_KEY);
        for (String name : NRSounds.vehicleSoundNames()) {
            SOUNDS.put(name, NRSounds.vehicleSound(name));
        }
        ItemGroupEvents.modifyEntriesEvent(ModSceneBlocks.SCENE_CREATIVE_GROUP).register(entries -> {
            entries.accept(EDITOR);
            entries.accept(LOCK);
            entries.accept(FuelPump.ITEM);
            entries.accept(AMMO);
            for (VehicleModel model : VehicleModel.values()) entries.accept(card(new VehicleSpec(model)));
        });
        FuelPump.register();
        VehicleRounds.register();
        org.agmas.noellesroles.vehicle.track.RaceTrack.register();
        VehicleNetwork.register();
        VehicleCombat.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
                Commands.literal("sre:vehicle").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("editor").executes(c -> {
                            VehicleNetwork.open(c.getSource().getPlayerOrException(), null);
                            return 1;
                        }))
                        .then(Commands.literal("spawn").then(Commands.argument("spec", CompoundTagArgument.compoundTag()).executes(c -> {
                            var source = c.getSource();
                            float yaw = source.getRotation().y;
                            Vec3 pos = source.getPosition();
                            var data = CompoundTagArgument.getCompoundTag(c, "spec");
                            VehicleSpec spec = VehicleSpec.read(data);
                            if (data.contains("model") && !spec.model().id.equals(data.getString("model"))) {
                                source.sendFailure(Component.translatable("vehicle.unknown_model"));
                                return 0;
                            }
                            if (source.getEntity() instanceof Player) {
                                double distance = spec.model().flying() ? 6.5 : Math.max(3.5, spec.model().length / 2 + 1);
                                pos = pos.add(Vec3.directionFromRotation(0, yaw).scale(distance + spec.carriages() * TrainPath.SPACING));
                            }
                            if (spawnVehicle(source.getLevel(), pos, yaw, spec)) return 1;
                            source.sendFailure(Component.translatable("vehicle.space"));
                            return 0;
                        })))
                        .then(Commands.literal("bio").then(Commands.argument("preset", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        java.util.Arrays.stream(BiohazardVehicles.Preset.values()).map(p -> p.id), builder))
                                .executes(c -> {
                                    var source = c.getSource();
                                    var preset = BiohazardVehicles.Preset.byId(StringArgumentType.getString(c, "preset"));
                                    if (preset == null) {
                                        source.sendFailure(Component.translatable("commands.noellesroles.biohazard.unknown_vehicle"));
                                        return 0;
                                    }
                                    float yaw = source.getRotation().y;
                                    Vec3 pos = source.getPosition();
                                    if (source.getEntity() instanceof Player) {
                                        double distance = preset.model.flying() ? 6.5 : Math.max(3.5, preset.model.length / 2 + 1);
                                        pos = pos.add(Vec3.directionFromRotation(0, yaw).scale(distance));
                                    }
                                    if (!BiohazardVehicles.spawnPreset(source.getLevel(), pos, yaw, preset)) {
                                        source.sendFailure(Component.translatable("vehicle.space"));
                                        return 0;
                                    }
                                    Vec3 finalPos = pos;
                                    source.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.vehicle_spawned",
                                            Component.translatable("vehicle.biohazard." + preset.id),
                                            (int) Math.floor(finalPos.x), (int) Math.floor(finalPos.y), (int) Math.floor(finalPos.z)), true);
                                    return 1;
                                })))
                        .then(Commands.literal("biocard").then(Commands.argument("preset", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        java.util.Arrays.stream(BiohazardVehicles.Preset.values()).map(p -> p.id), builder))
                                .executes(c -> {
                                    var source = c.getSource();
                                    var target = source.getPlayerOrException();
                                    return giveBioCard(source, target, StringArgumentType.getString(c, "preset"));
                                })
                                .then(Commands.argument("target", EntityArgument.player()).executes(c -> {
                                    var source = c.getSource();
                                    return giveBioCard(source, EntityArgument.getPlayer(c, "target"), StringArgumentType.getString(c, "preset"));
                                }))))));
    }

    private static int giveBioCard(net.minecraft.commands.CommandSourceStack source, ServerPlayer target, String id) {
        var preset = BiohazardVehicles.Preset.byId(id);
        if (preset == null) {
            source.sendFailure(Component.translatable("commands.noellesroles.biohazard.unknown_vehicle"));
            return 0;
        }
        target.addItem(preset.card());
        source.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.vehicle_card_given",
                Component.translatable("vehicle.biohazard." + preset.id), target.getScoreboardName()), true);
        return 1;
    }

    public static boolean spawnVehicle(ServerLevel level, Vec3 pos, float yaw, VehicleSpec spec) {
        if (spec.model().aquatic()) {
            double surface = BoatWater.surface(level, pos.add(0, 1, 0), 4);
            if (!Double.isFinite(surface)) return false;
            pos = new Vec3(pos.x, surface - (spec.model() == VehicleModel.SUBMARINE ? SubmarineControl.DRAFT : BoatWater.DRAFT), pos.z);
        }
        VehicleEntity car = new VehicleEntity(CAR, level);
        car.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        car.configure(spec);
        VehicleRounds.stampNew(level, car);
        return VehicleCollision.fits(car, spec.model()) && TrainConsist.fits(car, spec)
                && level.addFreshEntity(car);
    }

    public static ItemStack card(VehicleSpec spec) {
        ItemStack stack = new ItemStack(CARD);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(spec.save()));
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable("vehicle." + spec.model().id));
        return stack;
    }

    private static class Editor extends Item {
        Editor() { super(new Properties().stacksTo(1)); }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer sp && player.isCreative()) VehicleNetwork.open(sp, null);
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
    }

    private static class Card extends Item implements io.wifi.starrailexpress.util.AdventureUsable {
        Card() { super(new Properties().stacksTo(1)); }
        private VehicleSpec spec(ItemStack stack) {
            return VehicleSpec.read(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            var config = spec(stack);
            if (!config.model().aquatic() || player.isSpectator()) return InteractionResultHolder.pass(stack);
            var hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.ANY);
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK
                    || !level.getFluidState(hit.getBlockPos()).is(net.minecraft.tags.FluidTags.WATER)) return InteractionResultHolder.pass(stack);
            if (level instanceof ServerLevel server) {
                var bio = BiohazardSessions.active(server);
                if (bio != null && (!(player instanceof ServerPlayer sp) || !bio.canOperateBioVehicle(sp.getUUID(), config.model()))) {
                    player.displayClientMessage(Component.translatable("message.noellesroles.biohazard.need_vehicle_upgrade"), true);
                    return InteractionResultHolder.fail(stack);
                }
                if (!spawnVehicle(server, hit.getLocation(), player.getYRot(), config)) {
                    player.displayClientMessage(Component.translatable("vehicle.space"), true);
                    return InteractionResultHolder.fail(stack);
                }
                stack.consume(1, player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        @Override public InteractionResult useOn(UseOnContext context) {
            if (spec(context.getItemInHand()).model().aquatic()) return InteractionResult.PASS;
            Player player = context.getPlayer();
            if (player == null || player.isSpectator()) return InteractionResult.PASS;
            if (context.getLevel() instanceof ServerLevel level) {
                VehicleSpec config = spec(context.getItemInHand());
                var bio = BiohazardSessions.active(level);
                if (bio != null && (!(player instanceof ServerPlayer sp) || !bio.canOperateBioVehicle(sp.getUUID(), config.model()))) {
                    player.displayClientMessage(Component.translatable("message.noellesroles.biohazard.need_vehicle_upgrade"), true);
                    return InteractionResult.FAIL;
                }
                Vec3 pos = context.getClickLocation().add(0, .01, 0);
                if (config.carriages() > 0) {
                    // 玩家放车以最后一节为落点，不能把三十多格的编组铺在放车人身上。
                    Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
                    double gap = Math.max(0, 3.2 - pos.subtract(player.position()).dot(forward));
                    pos = pos.add(forward.scale(config.carriages() * TrainPath.SPACING + gap));
                }
                if (!spawnVehicle(level, pos, player.getYRot(), config)) {
                    player.displayClientMessage(Component.translatable("vehicle.space"), true);
                    return InteractionResult.FAIL;
                }
                context.getItemInHand().consume(1, player);
            }
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            VehicleSpec s = spec(stack);
            lines.add(Component.translatable("vehicle.card", s.get(SEATS), s.get(SPEED), s.get(HEALTH)));
            if (s.model().mech()) for (int slot = 0; slot < 2; slot++) {
                lines.add(Component.translatable(slot == 0 ? "vehicle.mech.left" : "vehicle.mech.right")
                        .append(" · ").append(Component.translatable("vehicle.mech." + s.weapon(slot).id))
                        .append("  " + s.weaponDamage(slot) + " HP"));
            }
        }
    }
}
