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

package org.agmas.noellesroles.vehicle.track;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.VehicleEntity;

import java.util.function.Consumer;

/** 与路面齐平的赛道机关。只响应车辆的轮胎接触，不改变行人摩擦力。 */
final class RacePad extends HorizontalDirectionalBlock {
    private static final MapCodec<RacePad> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            StringRepresentable.fromEnum(Effect::values).fieldOf("effect").forGetter(pad -> pad.effect),
            propertiesCodec()).apply(instance, RacePad::new));

    enum Effect implements StringRepresentable {
        BOOST("race_boost", MapColor.COLOR_CYAN, .08f, 12, VehicleEntity::boost),
        JUMP("race_jump", MapColor.COLOR_LIGHT_GREEN, .15f, 18, VehicleEntity::launch),
        BRAKE("race_brake", MapColor.COLOR_ORANGE, .08f, 10, VehicleEntity::slowDown),
        OIL("race_oil", MapColor.COLOR_PURPLE, .12f, 20, VehicleEntity::oilSlip);

        private final String id;
        final MapColor color;
        final float speed;
        final int cooldown;
        final Consumer<VehicleEntity> apply;

        Effect(String id, MapColor color, float speed, int cooldown, Consumer<VehicleEntity> apply) {
            this.id = id;
            this.color = color;
            this.speed = speed;
            this.cooldown = cooldown;
            this.apply = apply;
        }

        @Override public String getSerializedName() { return id; }
    }

    private final Effect effect;

    RacePad(Effect effect, Properties properties) {
        super(properties);
        this.effect = effect;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<RacePad> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    int contact(BlockState state, float speed, Vec3 travel) {
        if (Math.abs(speed) < effect.speed) return 0;
        if (effect == Effect.BOOST) {
            Direction arrow = state.getValue(FACING);
            if (speed < 0 || travel.x * arrow.getStepX() + travel.z * arrow.getStepZ() < .6) return 0;
        }
        return 1 << effect.ordinal();
    }
}
