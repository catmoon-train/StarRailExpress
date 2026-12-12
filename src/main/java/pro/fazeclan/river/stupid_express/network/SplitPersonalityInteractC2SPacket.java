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

package pro.fazeclan.river.stupid_express.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 副人格精确交互与背包操作代理包。
 */
public record SplitPersonalityInteractC2SPacket(
        int kindOrdinal,
        int handOrdinal,
        BlockPos blockPos,
        int directionOrdinal,
        double hitX,
        double hitY,
        double hitZ,
        boolean insideBlock,
        int entityId,
        boolean hasHitLocation,
        float yaw,
        float pitch,
        int slotId,
        int button,
        int clickTypeOrdinal) implements CustomPacketPayload {

    public enum Kind {
        USE_BLOCK,
        USE_ENTITY,
        USE_ITEM,
        INVENTORY_CLICK;

        public static Kind byOrdinal(int ordinal) {
            Kind[] values = values();
            return (ordinal < 0 || ordinal >= values.length) ? USE_ITEM : values[ordinal];
        }
    }

    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath("stupid_express", "split_personality_interact");
    public static final Type<SplitPersonalityInteractC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, SplitPersonalityInteractC2SPacket> CODEC =
            StreamCodec.ofMember(SplitPersonalityInteractC2SPacket::write, SplitPersonalityInteractC2SPacket::read);

    public static SplitPersonalityInteractC2SPacket useBlock(InteractionHand hand, BlockHitResult hit, float yaw, float pitch) {
        Vec3 loc = hit.getLocation();
        return new SplitPersonalityInteractC2SPacket(
                Kind.USE_BLOCK.ordinal(),
                hand.ordinal(),
                hit.getBlockPos(),
                hit.getDirection().ordinal(),
                loc.x, loc.y, loc.z,
                hit.isInside(),
                -1,
                false,
                yaw, pitch,
                -1, 0, 0);
    }

    public static SplitPersonalityInteractC2SPacket useEntity(int entityId, InteractionHand hand, Vec3 hitLocation,
            float yaw, float pitch) {
        return new SplitPersonalityInteractC2SPacket(
                Kind.USE_ENTITY.ordinal(),
                hand.ordinal(),
                BlockPos.ZERO,
                Direction.UP.ordinal(),
                hitLocation != null ? hitLocation.x : 0.0,
                hitLocation != null ? hitLocation.y : 0.0,
                hitLocation != null ? hitLocation.z : 0.0,
                false,
                entityId,
                hitLocation != null,
                yaw, pitch,
                -1, 0, 0);
    }

    public static SplitPersonalityInteractC2SPacket useItem(InteractionHand hand, float yaw, float pitch) {
        return new SplitPersonalityInteractC2SPacket(
                Kind.USE_ITEM.ordinal(),
                hand.ordinal(),
                BlockPos.ZERO,
                Direction.UP.ordinal(),
                0.0, 0.0, 0.0,
                false,
                -1,
                false,
                yaw, pitch,
                -1, 0, 0);
    }

    public static SplitPersonalityInteractC2SPacket inventoryClick(int slotId, int button, ClickType clickType) {
        return new SplitPersonalityInteractC2SPacket(
                Kind.INVENTORY_CLICK.ordinal(),
                InteractionHand.MAIN_HAND.ordinal(),
                BlockPos.ZERO,
                Direction.UP.ordinal(),
                0.0, 0.0, 0.0,
                false,
                -1,
                false,
                0f, 0f,
                slotId, button, clickType.ordinal());
    }

    public Kind kind() {
        return Kind.byOrdinal(kindOrdinal);
    }

    public InteractionHand hand() {
        InteractionHand[] hands = InteractionHand.values();
        return (handOrdinal >= 0 && handOrdinal < hands.length) ? hands[handOrdinal] : InteractionHand.MAIN_HAND;
    }

    public Direction direction() {
        Direction[] dirs = Direction.values();
        return (directionOrdinal >= 0 && directionOrdinal < dirs.length) ? dirs[directionOrdinal] : Direction.UP;
    }

    public ClickType clickType() {
        ClickType[] types = ClickType.values();
        return (clickTypeOrdinal >= 0 && clickTypeOrdinal < types.length) ? types[clickTypeOrdinal] : ClickType.PICKUP;
    }

    public BlockHitResult toBlockHitResult() {
        return new BlockHitResult(new Vec3(hitX, hitY, hitZ), direction(), blockPos, insideBlock);
    }

    public Vec3 toHitVec() {
        return new Vec3(hitX, hitY, hitZ);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(kindOrdinal);
        buf.writeVarInt(handOrdinal);
        buf.writeBlockPos(blockPos);
        buf.writeVarInt(directionOrdinal);
        buf.writeDouble(hitX);
        buf.writeDouble(hitY);
        buf.writeDouble(hitZ);
        buf.writeBoolean(insideBlock);
        buf.writeVarInt(entityId);
        buf.writeBoolean(hasHitLocation);
        buf.writeFloat(yaw);
        buf.writeFloat(pitch);
        buf.writeVarInt(slotId);
        buf.writeVarInt(button);
        buf.writeVarInt(clickTypeOrdinal);
    }

    public static SplitPersonalityInteractC2SPacket read(FriendlyByteBuf buf) {
        return new SplitPersonalityInteractC2SPacket(
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBlockPos(),
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt());
    }
}
