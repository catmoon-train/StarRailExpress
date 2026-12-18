package org.agmas.noellesroles.wheelchair;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.Noellesroles;
import java.util.Map;
import static org.agmas.noellesroles.wheelchair.ChairData.*;

public record ChairGuide(Map<ResourceLocation, ModuleDefinition> modules, Map<String, SlotSpec> slots, int installed, Map<String,SlotSpec> fourWheelSlots, Map<String,SlotSpec> bicycleSlots) implements CustomPacketPayload {
    public ChairGuide(Map<ResourceLocation,ModuleDefinition> modules, Map<String,SlotSpec> slots) {
        this(modules,slots,0,Map.of(),Map.of());
    }
    public static final Type<ChairGuide> ID = new Type<>(Noellesroles.id("chair_guide"));
    private static final Codec<ChairGuide> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.unboundedMap(ResourceLocation.CODEC, ModuleDefinition.CODEC).fieldOf("modules").forGetter(ChairGuide::modules),
        Codec.unboundedMap(Codec.STRING, SlotSpec.CODEC).fieldOf("slots").forGetter(ChairGuide::slots),
        Codec.INT.optionalFieldOf("installed",0).forGetter(ChairGuide::installed),
        Codec.unboundedMap(Codec.STRING,SlotSpec.CODEC).optionalFieldOf("four_wheel_slots",Map.of()).forGetter(ChairGuide::fourWheelSlots),
        Codec.unboundedMap(Codec.STRING,SlotSpec.CODEC).optionalFieldOf("bicycle_slots",Map.of()).forGetter(ChairGuide::bicycleSlots)
    ).apply(i, ChairGuide::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChairGuide> STREAM = ByteBufCodecs.fromCodec(CODEC).cast();
    public Type<ChairGuide> type() { return ID; }
    public static ChairGuide client = new ChairGuide(Map.of(), Map.of());
    public static Component name(String name) { return Component.translatableWithFallback("chair.slot." + name, name); }
}
