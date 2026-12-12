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

package io.wifi.starrailexpress.client.animation;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class SmallDoorAnimations {
  public static float mechanicalPlugProgress(float t) {
    if (t <= 0.0f) {
      return 0.0f;
    }
    if (t >= 1.0f) {
      return 1.0f;
    }
    if (t < 0.15f) {
      float u = t / 0.15f;
      return 0.08f * u * u;
    }
    if (t < 0.78f) {
      float u = (t - 0.15f) / 0.63f;
      float s = u * u * (3.0f - 2.0f * u);
      return 0.08f + 0.84f * s;
    }
    float u = (t - 0.78f) / 0.22f;
    float eased = 1.0f - (1.0f - u) * (1.0f - u);
    return 0.92f + 0.08f * eased;
  }

  public static final AnimationDefinition OPEN = AnimationDefinition.Builder.withLength(1f)
      .addAnimation("Door",
          new AnimationChannel(AnimationChannel.Targets.POSITION,
              new Keyframe(0.05f, KeyframeAnimations.posVec(0f, 0f, 0f),
                  Interpolations.EASE_OUT_CUBIC),
              new Keyframe(0.18f, KeyframeAnimations.posVec(1.4f, 0f, 0f),
                  Interpolations.EASE_IN_OUT_CUBIC),
              new Keyframe(0.68f, KeyframeAnimations.posVec(12.8f, 0f, 0f),
                  Interpolations.EASE_OUT_QUARTIC),
              new Keyframe(0.88f, KeyframeAnimations.posVec(14f, 0f, 0f),
                  Interpolations.EASE_OUT_CUBIC)))
      .build();
  public static final AnimationDefinition CLOSE = AnimationDefinition.Builder.withLength(1f)
      .addAnimation("Door",
          new AnimationChannel(AnimationChannel.Targets.POSITION,
              new Keyframe(0.05f, KeyframeAnimations.posVec(14f, 0f, 0f),
                  Interpolations.EASE_OUT_CUBIC),
              new Keyframe(0.18f, KeyframeAnimations.posVec(12.8f, 0f, 0f),
                  Interpolations.EASE_IN_OUT_CUBIC),
              new Keyframe(0.68f, KeyframeAnimations.posVec(1.4f, 0f, 0f),
                  Interpolations.EASE_OUT_QUARTIC),
              new Keyframe(0.88f, KeyframeAnimations.posVec(0f, 0f, 0f),
                  Interpolations.EASE_OUT_CUBIC)))
      .build();

  public static final AnimationDefinition UP_OPEN = AnimationDefinition.Builder.withLength(1f)
      .addAnimation("UpDoor",
          new AnimationChannel(AnimationChannel.Targets.POSITION,
              new Keyframe(0.05f, KeyframeAnimations.posVec(0f, 0f, 0f),
                  Interpolations.EASE_OUT_CUBIC),
              new Keyframe(0.18f, KeyframeAnimations.posVec(0f, 3.0f, 0f),
                  Interpolations.EASE_IN_OUT_CUBIC),
              new Keyframe(0.68f, KeyframeAnimations.posVec(0f, 27.6f, 0f),
                  Interpolations.EASE_OUT_QUARTIC),
              new Keyframe(0.88f, KeyframeAnimations.posVec(0f, 30f, 0f),
                  Interpolations.EASE_OUT_CUBIC)))
      .build();
  public static final AnimationDefinition UP_CLOSE = AnimationDefinition.Builder.withLength(1f)
      .addAnimation("UpDoor",
          new AnimationChannel(AnimationChannel.Targets.POSITION,
              new Keyframe(0.05f, KeyframeAnimations.posVec(0f, 30f, 0f),
                  Interpolations.EASE_OUT_CUBIC),
              new Keyframe(0.18f, KeyframeAnimations.posVec(0f, 27.6f, 0f),
                  Interpolations.EASE_IN_OUT_CUBIC),
              new Keyframe(0.68f, KeyframeAnimations.posVec(0f, 3.0f, 0f),
                  Interpolations.EASE_OUT_QUARTIC),
              new Keyframe(0.88f, KeyframeAnimations.posVec(0f, 0f, 0f),
                  Interpolations.EASE_OUT_CUBIC)))
      .build();
  // 开关门动态生成动画（1/4圆弧，修正凹凸性，加速版）
  public static final AnimationDefinition PLANE_OPEN;
  public static final AnimationDefinition PLANE_CLOSE;

  static {
    int keyframeCount = 16; // 关键帧数量
    float duration = 0.6f; // 动画时长（秒），比原来快
    float startX = 0f, startZ = 0f;
    float endX = 14f, endZ = 9f;

    List<Keyframe> openKeyframes = new ArrayList<>();
    for (int i = 0; i < keyframeCount; i++) {
      float t = i / (float) (keyframeCount - 1); // 0..1
      float eased = mechanicalPlugProgress(t);
      float angle = (float) (Math.PI / 2 * eased); // 0 到 90度（气动解锁→中段推进→终端阻尼缓冲）
      // 修正凹凸性：先向外 (Z) 再向右 (X)
      float x = startX + (endX - startX) * (float) (1 - Math.cos(angle));
      float z = startZ + (endZ - startZ) * (float) Math.sin(angle);
      Vector3f pos = KeyframeAnimations.posVec(x, 0f, z);
      float time = i * (duration / (keyframeCount - 1));
      openKeyframes.add(new Keyframe(time, pos, Interpolations.LINEAR));
    }

    // 关门动画（逆序）
    List<Keyframe> closeKeyframes = new ArrayList<>();
    for (int i = keyframeCount - 1; i >= 0; i--) {
      Keyframe kf = openKeyframes.get(i);
      float time = (keyframeCount - 1 - i) * (duration / (keyframeCount - 1));
      closeKeyframes.add(new Keyframe(time, kf.target(), Interpolations.LINEAR));
    }

    AnimationDefinition.Builder openBuilder = AnimationDefinition.Builder.withLength(duration);
    AnimationDefinition.Builder closeBuilder = AnimationDefinition.Builder.withLength(duration);

    openBuilder.addAnimation("PlaneDoor",
        new AnimationChannel(AnimationChannel.Targets.POSITION, openKeyframes.toArray(new Keyframe[0])));
    closeBuilder.addAnimation("PlaneDoor",
        new AnimationChannel(AnimationChannel.Targets.POSITION, closeKeyframes.toArray(new Keyframe[0])));

    PLANE_OPEN = openBuilder.build();
    PLANE_CLOSE = closeBuilder.build();
  }
}
