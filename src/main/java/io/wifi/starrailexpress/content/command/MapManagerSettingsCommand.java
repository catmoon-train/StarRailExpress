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

package io.wifi.starrailexpress.content.command;
import io.wifi.utils.SreI18n;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.google.gson.annotations.Expose;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;

import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class MapManagerSettingsCommand {

  public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
  private static final int PAGE_SIZE = 10;

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(
        Commands.literal("sre:area_manager")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("info_screen").executes(ctx -> showMapConfigInNewspaper(ctx)))
            // set 直接赋值
            .then(Commands.literal("set")
                .then(Commands.argument("path", StringArgumentType.string())
                    .suggests(PATH_SUGGESTIONS)
                    .then(Commands.argument("value", StringArgumentType.greedyString())
                        .suggests(VALUE_SUGGESTIONS)
                        .executes(ctx -> executeSetDirect(ctx)))))
            // add 添加元素
            .then(Commands.literal("add")
                .then(Commands.argument("path", StringArgumentType.string())
                    .suggests(PATH_SUGGESTIONS)
                    .then(Commands.argument("value", StringArgumentType.greedyString())
                        .suggests(VALUE_SUGGESTIONS)
                        .executes(ctx -> executeSetAdd(ctx)))))
            // remove 移除元素
            .then(Commands.literal("remove")
                .then(Commands.argument("path", StringArgumentType.string())
                    .suggests(PATH_SUGGESTIONS)
                    .then(Commands.argument("value", StringArgumentType.greedyString())
                        .suggests(VALUE_SUGGESTIONS)
                        .executes(ctx -> executeSetRemove(ctx)))))
            // insert 插入元素
            .then(Commands.literal("insert")
                .then(Commands.argument("path", StringArgumentType.string())
                    .suggests(PATH_SUGGESTIONS)
                    .then(Commands.argument("index", IntegerArgumentType.integer())
                        .then(Commands.argument("value", StringArgumentType.greedyString())
                            .suggests(VALUE_SUGGESTIONS)
                            .executes(ctx -> executeSetInsert(ctx))))))
            // clear 清空集合
            .then(Commands.literal("clear")
                .then(Commands.argument("path", StringArgumentType.string())
                    .suggests(PATH_SUGGESTIONS)
                    .executes(ctx -> executeClear(ctx))))
            // get 查询值
            .then(Commands.literal("get")
                .then(Commands.argument("path", StringArgumentType.string())
                    .suggests(PATH_SUGGESTIONS)
                    .executes(ctx -> executeGet(ctx, 1))
                    .then(Commands.argument("page", IntegerArgumentType.integer(1))
                        .executes(ctx -> executeGet(ctx,
                            IntegerArgumentType.getInteger(ctx, "page")))))));
  }

  /**
   * 生成 AreasSettings 配置树的描述 Component，显示每个字段的本地化名称和当前值，
   * 使用树形缩进（├─ / └─），字段间以换行分隔。
   *
   * @param settings 要展示的配置对象
   * @return 可渲染的 Component，内部包含 \n 换行，适用于 AbstractTextTab 的 lines 拆分
   */
  public static Component getAreasSettingsDescriptionComponent(AreasSettings settings) {
    return buildDescriptionComponent(settings, true, 0);
  }

  /**
   * 递归构建描述 Component（纯客户端方法，所有文本均通过 Component.translatable 获取本地化值）
   */
  private static Component buildDescriptionComponent(Object obj, boolean isRoot, int depth) {
    if (obj == null)
      return Component.empty();
    List<Field> fields = getVisibleFields(obj.getClass());
    if (fields.isEmpty())
      return Component.empty();

    MutableComponent result = Component.empty();
    for (int i = 0; i < fields.size(); i++) {
      Field field = fields.get(i);
      field.setAccessible(true);
      Object value = getFieldValue(field, obj);
      boolean isLast = (i == fields.size() - 1);

      String indent = "  ".repeat(depth);
      String prefix = indent + (isLast ? "└─ " : "├─ ");

      String displayNameKey = getDisplayNameKey(field, obj, isRoot);
      Component nameComponent = Component.translatableWithFallback(displayNameKey, field.getName());
      Component valueComponent = formatValueComponent(field, value);

      MutableComponent line = Component.literal(prefix)
          .append(nameComponent)
          .append(": ")
          .append(valueComponent)
          .append("\n");
      result.append(line);

      // 处理 Collection 且元素为自定义类型：展开每个元素
      if (value instanceof Collection<?> col) {
        Class<?> elemType = getElementType(field);
        if (elemType != null && !isBuiltinType(elemType)) {
          int idx = 0;
          for (Object item : col) {
            boolean itemLast = (idx == col.size() - 1);
            String itemIndent = "  ".repeat(depth + 1);
            String itemPrefix = itemIndent + (itemLast ? "└─ " : "├─ ") + "[" + idx + "] ";
            result.append(Component.literal(itemPrefix)
                .append(formatSimpleValue(item))
                .append("\n"));
            if (shouldExpandObject(item)) {
              result.append(buildDescriptionComponent(item, false, depth + 2));
            }
            idx++;
          }
        }
      } else if (shouldExpandObject(value)) {
        // 普通自定义对象，递归展开子字段
        result.append(buildDescriptionComponent(value, false, depth + 1));
      }
    }
    return result;
  }

  // 修改后的值格式化，添加字段参数
  private static Component formatValueComponent(Field field, Object value) {
    if (value == null)
      return Component.literal("null");

    if (value instanceof Collection<?> col) {
      Class<?> elemType = getElementType(field);
      int size = col.size();
      if (elemType != null && !isBuiltinType(elemType)) {
        // 自定义元素：仅显示类型+数量，具体内容由调用方展开
        return Component.literal("Collection<" + elemType.getSimpleName() + ">[" + size + "]");
      } else {
        // 内置元素：显示内容摘要
        if (size == 0)
          return Component.literal("[]");
        MutableComponent list = Component.literal("[");
        int limit = Math.min(size, 5);
        int i = 0;
        for (Object item : col) {
          if (i >= limit)
            break;
          if (i > 0)
            list.append(", ");
          list.append(formatSimpleValue(item));
          i++;
        }
        if (size > limit)
          list.append(", ...");
        list.append("]");
        return list;
      }
    }

    if (shouldExpandObject(value)) {
      return Component.literal("{" + value.getClass().getSimpleName() + "}");
    }

    if (value instanceof Map)
      return Component.literal("Map[" + ((Map<?, ?>) value).size() + "]");
    if (value instanceof String)
      return Component.literal("\"" + value + "\"");
    if (value instanceof Enum<?> e) {
      String enumKey = "sre.map_helper.settings." + e.getDeclaringClass().getSimpleName() + "." + e.name();
      return Component.translatableWithFallback(enumKey, e.name());
    }
    return Component.literal(value.toString());
  }

  private static Component formatSimpleValue(Object value) {
    if (value == null)
      return Component.literal("null");
    if (value instanceof String)
      return Component.literal("\"" + value + "\"");
    if (value instanceof Enum<?> e)
      return Component.literal(e.name());
    if (shouldExpandObject(value))
      return Component.literal("{" + value.getClass().getSimpleName() + "}");
    return Component.literal(value.toString());
  }

  // ═══════════════════════ 辅助方法（与 AllSettingsModule 一致） ═══════════════════════

  private static List<Field> getVisibleFields(Class<?> clazz) {
    List<Field> result = new ArrayList<>();
    for (Field field : clazz.getDeclaredFields()) {
      if (java.lang.reflect.Modifier.isStatic(field.getModifiers()))
        continue;
      if (field.isSynthetic())
        continue;
      if (!shouldShowField(field))
        continue;
      result.add(field);
    }
    return result;
  }

  private static boolean shouldShowField(Field field) {
    if (field.isAnnotationPresent(Expose.class)) {
      Expose expose = field.getAnnotation(Expose.class);
      return expose.serialize() && expose.deserialize();
    }
    return true;
  }

  private static Object getFieldValue(Field field, Object target) {
    try {
      return field.get(target);
    } catch (IllegalAccessException e) {
      return null;
    }
  }

  private static String getDisplayNameKey(Field field, Object parentObj, boolean isRoot) {
    if (isRoot) {
      return "sre.map_helper.settings." + field.getName();
    } else {
      String className = field.getDeclaringClass().getSimpleName();
      return "sre.map_helper.settings.class." + className + "." + field.getName();
    }
  }

  private static boolean shouldExpandObject(Object obj) {
    if (obj == null)
      return false;
    Class<?> clazz = obj.getClass();
    if (Collection.class.isAssignableFrom(clazz))
      return false;
    if (Map.class.isAssignableFrom(clazz))
      return false;
    return !clazz.isPrimitive()
        && !clazz.isEnum()
        && clazz != String.class
        && !Number.class.isAssignableFrom(clazz)
        && !Boolean.class.isAssignableFrom(clazz);
  }

  // 新增依赖方法：判断是否为内置类型（照搬 AllSettingsModule 逻辑）
  private static boolean isBuiltinType(Class<?> clazz) {
    if (clazz == null)
      return true;
    if (clazz.isPrimitive())
      return true;
    if (clazz == Boolean.class || clazz == Byte.class || clazz == Short.class ||
        clazz == Integer.class || clazz == Long.class || clazz == Float.class ||
        clazz == Double.class || clazz == Character.class)
      return true;
    if (clazz == String.class)
      return true;
    if (clazz.isEnum())
      return true;
    if (clazz == AtomicInteger.class || clazz == AtomicLong.class || clazz == AtomicBoolean.class)
      return true;
    if (clazz == Optional.class || clazz == OptionalInt.class ||
        clazz == OptionalLong.class || clazz == OptionalDouble.class)
      return true;
    if (clazz == UUID.class || clazz == Date.class || clazz == Instant.class ||
        clazz == LocalDate.class || clazz == LocalDateTime.class)
      return true;
    if (clazz.isArray())
      return true;
    if (Collection.class.isAssignableFrom(clazz) || Map.class.isAssignableFrom(clazz))
      return true;
    if (Number.class.isAssignableFrom(clazz))
      return true;
    return false;
  }

  /** 从字段泛型中提取 Collection 的元素类型 */
  private static Class<?> getElementType(Field field) {
    Type genericType = field.getGenericType();
    if (genericType instanceof ParameterizedType pt) {
      Type[] args = pt.getActualTypeArguments();
      if (args.length > 0) {
        Type arg = args[0];
        if (arg instanceof Class<?> c)
          return c;
        if (arg instanceof ParameterizedType pt2)
          return (Class<?>) pt2.getRawType();
        if (arg instanceof WildcardType wt) {
          Type[] upper = wt.getUpperBounds();
          if (upper.length > 0 && upper[0] instanceof Class<?> c)
            return c;
          return Object.class;
        }
        return Object.class;
      }
    }
    return null;
  }

  private static int showMapConfigInNewspaper(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
    final var player = ctx.getSource().getPlayerOrException();
    final var areas = AreasWorldComponent.KEY.get(player.level());
    SRENetworkMessageUtils.sendNewspaper(player, (getAreasSettingsDescriptionComponent(areas.areasSettings)),
        Optional
            .of(Component.translatable("AreasSettings of %s", areas.mapName != null ? areas.mapName : "[UNSAVED MAP]")),
        Optional.of(Component.literal("Server")));
    ctx.getSource().sendSuccess(
        () -> Component.translatable("Successfully showed config settings screen to %s.", player.getName()), true);
    return 1;
  }

  private static int executeSetDirect(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
    return executeSet(ctx, "value", false, null);
  }

  private static int executeSetAdd(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
    return executeSet(ctx, "value", true, "add");
  }

  private static int executeSetRemove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
    return executeSet(ctx, "value", true, "remove");
  }

  private static int executeSetInsert(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
    String path = StringArgumentType.getString(ctx, "path");
    int index = IntegerArgumentType.getInteger(ctx, "index");
    String valueStr = StringArgumentType.getString(ctx, "value");
    CommandSourceStack source = ctx.getSource();
    ServerLevel level = getLevel(source);
    AreasWorldComponent component = getComponent(level);
    Object root = getRoot(component);

    try {
      String[] pathParts = path.split("\\.");
      FieldAccess access = getFieldAccess(root, pathParts);
      Object collectionObj = access.field.get(access.owner);
      if (!(collectionObj instanceof List<?>)) {
        throw new SimpleCommandExceptionType(Component.translatable("sre.area_manager.error.not_list")).create();
      }
      @SuppressWarnings("unchecked")
      List<Object> list = (List<Object>) collectionObj;
      Class<?> elementType = getCollectionElementType(access.field);
      if (elementType == null) {
        if (!list.isEmpty()) {
          elementType = list.get(0).getClass();
        } else {
          elementType = Object.class;
        }
      }
      Object value = convertStringToValue(valueStr, elementType);
      int actualIndex = index;
      if (index < 0) {
        actualIndex = list.size() + index + 1;
      }
      if (actualIndex < 0 || actualIndex > list.size()) {
        throw new SimpleCommandExceptionType(Component.translatable("sre.area_manager.error.index_out_of_bounds"))
            .create();
      }
      list.add(actualIndex, value);
      component.sync();
      final int temp = actualIndex;
      source.sendSuccess(
          () -> Component.translatable("sre.area_manager.insert.success", temp, valueStr)
              .withStyle(style -> style.withColor(0x00FF00)),
          true);
      return 1;
    } catch (Exception e) {
      throw new SimpleCommandExceptionType(
          Component.translatable("sre.area_manager.error.operation_failed", e.getMessage())).create();
    }
  }

  private static int executeSet(CommandContext<CommandSourceStack> ctx, String valueArgName, boolean isAddOrRemove,
      String operation) throws CommandSyntaxException {
    String path = StringArgumentType.getString(ctx, "path");
    String valueStr = StringArgumentType.getString(ctx, valueArgName);
    CommandSourceStack source = ctx.getSource();
    ServerLevel level = getLevel(source);
    AreasWorldComponent component = getComponent(level);
    Object root = getRoot(component);

    try {
      String[] pathParts = path.split("\\.");
      FieldAccess access = getFieldAccess(root, pathParts);
      Object current = access.field.get(access.owner);

      if (isAddOrRemove) {
        if (!(current instanceof Collection<?>)) {
          throw new SimpleCommandExceptionType(Component.translatable("sre.area_manager.error.not_collection"))
              .create();
        }
        @SuppressWarnings("unchecked")
        Collection<Object> coll = (Collection<Object>) current;
        Class<?> elementType = getCollectionElementType(access.field);
        if (elementType == null) {
          if (!coll.isEmpty()) {
            elementType = coll.iterator().next().getClass();
          } else {
            elementType = Object.class;
          }
        }
        Object value = convertStringToValue(valueStr, elementType);
        if ("add".equals(operation)) {
          coll.add(value);
          source.sendSuccess(
              () -> Component.translatable("sre.area_manager.add.success", valueStr)
                  .withStyle(style -> style.withColor(0x00FF00)),
              true);
        } else { // remove
          boolean removed = coll.remove(value);
          if (removed) {
            source.sendSuccess(
                () -> Component.translatable("sre.area_manager.remove.success", valueStr)
                    .withStyle(style -> style.withColor(0x00FF00)),
                true);
          } else {
            throw new SimpleCommandExceptionType(
                Component.translatable("sre.area_manager.error.remove_not_found", valueStr)).create();
          }
        }
      } else {
        Class<?> fieldType = access.field.getType();
        Object value = convertStringToValue(valueStr, fieldType);
        if (access.field.getName().equals("trainCars") && value instanceof Integer cars && (cars < 5 || cars > 64)) {
          throw new SimpleCommandExceptionType(Component.translatable("sre.map_helper.settings.trainCars")).create();
        }
        access.field.set(access.owner, value);
        source.sendSuccess(
            () -> Component.translatable("sre.area_manager.set.success", path, valueStr)
                .withStyle(style -> style.withColor(0x00FF00)),
            true);
      }
      component.sync();
      return 1;
    } catch (Exception e) {
      throw new SimpleCommandExceptionType(
          Component.translatable("sre.area_manager.error.operation_failed", e.getMessage())).create();
    }
  }

  private static int executeGet(CommandContext<CommandSourceStack> ctx, int page) throws CommandSyntaxException {
    String path = StringArgumentType.getString(ctx, "path");
    CommandSourceStack source = ctx.getSource();
    ServerLevel level = getLevel(source);
    AreasWorldComponent component = getComponent(level);
    Object root = getRoot(component);
    try {
      String[] pathParts = path.split("\\.");
      Object target = getObjectByPath(root, pathParts);
      if (target == null) {
        source.sendSuccess(
            () -> Component.translatable("sre.area_manager.get.success", path, "null")
                .withStyle(ChatFormatting.AQUA),
            false);
        return 1;
      }

      if (target instanceof Collection<?>) {
        List<?> list = new ArrayList<>((Collection<?>) target);
        int total = list.size();
        if (total == 0) {
          source.sendSuccess(
              () -> Component.translatable("sre.area_manager.get.empty", path)
                  .withStyle(ChatFormatting.AQUA),
              false);
          return 1;
        }
        int totalPages = (int) Math.ceil((double) total / PAGE_SIZE);
        if (page < 1)
          page = 1;
        if (page > totalPages) {
          throw new SimpleCommandExceptionType(
              Component.translatable("sre.area_manager.error.page_out_of_range", totalPages)).create();
        }
        int start = (page - 1) * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, total);
        List<?> subList = list.subList(start, end);

        MutableComponent result = Component.literal("");
        // 头部：路径、总项数、当前页码
        final int temp = page;
        result.append(Component.translatable("sre.area_manager.get.header", path, total, temp, totalPages)
            .withStyle(ChatFormatting.AQUA))
            .append("\n");

        // 每个元素一行，灰色
        for (Object item : subList) {
          result.append(objectToComponent(path, item).copy()
              .withStyle(ChatFormatting.GRAY))
              .append("\n");
        }

        // 翻页导航（总页数 > 1 时显示）
        if (totalPages > 1) {
          MutableComponent nav = Component.literal("");
          if (page > 1) {
            nav.append(Component.translatable("sre.auto.e251e6a60831")
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/sre:area_manager get " + path + " 1"))))
                .append(" ");
            nav.append(Component.translatable("sre.auto.9021d31100f5")
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/sre:area_manager get " + path + " " + (temp - 1)))))
                .append(" ");
          }
          nav.append(Component.literal(page + "/" + totalPages)
              .withStyle(ChatFormatting.AQUA));
          if (page < totalPages) {
            nav.append(" ")
                .append(Component.translatable("sre.auto.398d9a4044f3")
                    .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                            "/sre:area_manager get " + path + " " + (temp + 1)))))
                .append(" ");
            nav.append(Component.translatable("sre.auto.f9031ebe2fed")
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/sre:area_manager get " + path + " " + totalPages))));
          }
          result.append(nav);
        }

        final MutableComponent finalResult = result;
        source.sendSuccess(() -> finalResult, false);
        return 1;
      } else {
        // 非集合类型的原逻辑不变
        source.sendSuccess(
            () -> Component.translatable("sre.area_manager.get.success", path, objectToComponent(path, target))
                .withStyle(ChatFormatting.AQUA),
            false);
        return 1;
      }
    } catch (Exception e) {
      throw new SimpleCommandExceptionType(
          Component.translatable("sre.area_manager.error.operation_failed", e.getMessage())).create();
    }
  }

  // ============ 新增 clear 执行 ============
  private static int executeClear(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
    String path = StringArgumentType.getString(ctx, "path");
    CommandSourceStack source = ctx.getSource();
    ServerLevel level = getLevel(source);
    AreasWorldComponent component = getComponent(level);
    Object root = getRoot(component);

    try {
      String[] pathParts = path.split("\\.");
      FieldAccess access = getFieldAccess(root, pathParts);
      Object collectionObj = access.field.get(access.owner);
      if (!(collectionObj instanceof Collection<?>)) {
        throw new SimpleCommandExceptionType(Component.translatable("sre.area_manager.error.not_collection"))
            .create();
      }
      Collection<?> coll = (Collection<?>) collectionObj;
      coll.clear();
      component.sync();
      source.sendSuccess(
          () -> Component.translatable("sre.area_manager.clear.success", path)
              .withStyle(ChatFormatting.GREEN),
          true);
      return 1;
    } catch (Exception e) {
      throw new SimpleCommandExceptionType(
          Component.translatable("sre.area_manager.error.operation_failed", e.getMessage())).create();
    }
  }

  // ============ 核心反射工具 ============

  private static class FieldAccess {
    Object owner;
    Field field;

    FieldAccess(Object owner, Field field) {
      this.owner = owner;
      this.field = field;
    }
  }

  private static FieldAccess getFieldAccess(Object root, String[] path) throws Exception {
    if (path.length == 0)
      throw new IllegalArgumentException(SreI18n.tr("sre.auto.c6395c3aac24"));
    Object current = root;
    for (int i = 0; i < path.length - 1; i++) {
      Field field = findField(current.getClass(), path[i]);
      field.setAccessible(true);
      current = field.get(current);
      if (current == null) {
        throw new NullPointerException(SreI18n.tr("sre.auto.f25692c9cb4b") + path[i] + SreI18n.tr("sre.auto.8003eef21a43"));
      }
    }
    Field lastField = findField(current.getClass(), path[path.length - 1]);
    lastField.setAccessible(true);
    return new FieldAccess(current, lastField);
  }

  private static Object getObjectByPath(Object root, String[] path) throws Exception {
    Object current = root;
    for (String part : path) {
      Field field = findField(current.getClass(), part);
      field.setAccessible(true);
      current = field.get(current);
      if (current == null)
        return null;
    }
    return current;
  }

  private static Class<?> getCollectionElementType(Field field) {
    Type genericType = field.getGenericType();
    if (genericType instanceof ParameterizedType) {
      ParameterizedType pt = (ParameterizedType) genericType;
      Type[] args = pt.getActualTypeArguments();
      if (args.length == 1) {
        Type arg = args[0];
        if (arg instanceof Class) {
          return (Class<?>) arg;
        } else if (arg instanceof ParameterizedType) {
          return (Class<?>) ((ParameterizedType) arg).getRawType();
        }
      }
    }
    return null;
  }

  // ============ 类型转换 ============

  private static Object convertStringToValue(String str, Class<?> targetType) {
    if (targetType == String.class)
      return str;
    if (targetType == Integer.class || targetType == int.class)
      return Integer.parseInt(str);
    if (targetType == Long.class || targetType == long.class)
      return Long.parseLong(str);
    if (targetType == Double.class || targetType == double.class)
      return Double.parseDouble(str);
    if (targetType == Float.class || targetType == float.class)
      return Float.parseFloat(str);
    if (targetType == Boolean.class || targetType == boolean.class)
      return Boolean.parseBoolean(str);
    if (targetType.isEnum()) {
      for (Object e : targetType.getEnumConstants()) {
        if (((Enum<?>) e).name().equalsIgnoreCase(str)) {
          return e;
        }
      }
      throw new IllegalArgumentException("Invalid enum constant: " + str);
    }
    String trimmed = str.trim();
    if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
      try {
        return GSON.fromJson(trimmed, targetType);
      } catch (JsonSyntaxException e) {
        throw new IllegalArgumentException("Invalid JSON: " + e.getMessage());
      }
    }
    throw new IllegalArgumentException("Unsupported type: " + targetType.getName() + ", use JSON object");
  }

  // ============ 对象转字符串 ============

  private static Component objectToComponent(String path, Object obj) {
    if (obj == null)
      return Component.literal("null");
    if (obj instanceof Enum)
      return warpEnum(path, ((Enum<?>) obj).name());
    if (obj instanceof Collection) {
      MutableComponent result = Component.literal("[");
      boolean first = true;
      for (Object o : (Collection<?>) obj) {
        if (!first) {
          result.append(Component.literal(", "));
        }
        result.append(MapManagerSettingsCommand.objectToComponent(path, o));
        first = false;
      }
      result.append(Component.literal("]"));
      return result;
    }
    if (obj instanceof Map) {
      return Component.literal(GSON.toJson(obj));
    }
    if (obj instanceof String || obj instanceof Number || obj instanceof Boolean) {
      return Component.literal(obj.toString());
    }
    try {
      return Component.literal(GSON.toJson(obj));
    } catch (Exception e) {
      return Component.literal(obj.toString());
    }
  }

  // ============ 世界/组件/根对象获取辅助 ============

  private static Component warpEnum(String path, String name) {
    return Component.translatable("%s (%s)", name,
        Component.translatableWithFallback("sre.map_helper.settings." + path + "." + name, name));
  }

  private static ServerLevel getLevel(CommandSourceStack source) throws CommandSyntaxException {
    if (source.getLevel() instanceof ServerLevel) {
      return (ServerLevel) source.getLevel();
    }
    throw new SimpleCommandExceptionType(Component.translatable("sre.area_manager.error.world")).create();
  }

  private static AreasWorldComponent getComponent(ServerLevel level) throws CommandSyntaxException {
    AreasWorldComponent component = AreasWorldComponent.KEY.get(level);
    if (component == null) {
      throw new SimpleCommandExceptionType(Component.translatable("sre.area_manager.error.component")).create();
    }
    return component;
  }

  private static Object getRoot(AreasWorldComponent component) throws CommandSyntaxException {
    Object root = component.areasSettings;
    if (root == null) {
      throw new SimpleCommandExceptionType(Component.translatable("sre.area_manager.error.settings_null")).create();
    }
    return root;
  }

  // ============ 命令补全 ============

  private static final SuggestionProvider<CommandSourceStack> PATH_SUGGESTIONS = (ctx, builder) -> {
    String input = builder.getRemaining();
    CommandSourceStack source = ctx.getSource();
    ServerLevel level;
    try {
      level = getLevel(source);
    } catch (CommandSyntaxException e) {
      return builder.buildFuture();
    }
    AreasWorldComponent component;
    try {
      component = getComponent(level);
    } catch (CommandSyntaxException e) {
      return builder.buildFuture();
    }
    Object root;
    try {
      root = getRoot(component);
    } catch (CommandSyntaxException e) {
      return builder.buildFuture();
    }

    if (input.isEmpty()) {
      // 输入为空，直接建议根对象的所有字段
      for (Field field : getAllFields(root.getClass())) {
        builder.suggest(field.getName());
      }
      return builder.buildFuture();
    }

    boolean endsWithDot = input.endsWith(".");
    Object currentObject = root;
    String parentPath = ""; // 不含末尾点的父路径字符串（用于构造完整路径）
    String prefix = ""; // 用户已输入的最后一段（可能不完整）

    if (endsWithDot) {
      // 例如 "meetingPosition." → parentPath = "meetingPosition"
      parentPath = input.substring(0, input.length() - 1);
      if (parentPath.isEmpty()) {
        currentObject = root;
      } else {
        try {
          currentObject = getObjectByPath(root, parentPath.split("\\."));
        } catch (Exception e) {
          return builder.buildFuture();
        }
      }
      prefix = ""; // 点后面没有输入，前缀为空
    } else {
      // 例如 "meetingPosition.x" → parts = ["meetingPosition", "x"]
      String[] parts = input.split("\\.");
      int lastIndex = parts.length - 1;
      prefix = parts[lastIndex];
      if (lastIndex == 0) {
        // 没有点，父路径为空
        parentPath = "";
        currentObject = root;
      } else {
        // 父路径为 parts[0..lastIndex-1]
        parentPath = String.join(".", Arrays.copyOf(parts, lastIndex));
        try {
          currentObject = getObjectByPath(root, Arrays.copyOf(parts, lastIndex));
        } catch (Exception e) {
          return builder.buildFuture();
        }
      }
    }

    if (currentObject == null)
      return builder.buildFuture();

    // 遍历当前对象的所有字段
    for (Field field : getAllFields(currentObject.getClass())) {
      String fieldName = field.getName();
      // 根据前缀过滤（不区分大小写）
      if (!prefix.isEmpty() && !fieldName.toLowerCase().startsWith(prefix.toLowerCase())) {
        continue;
      }
      // 构造完整路径
      String fullPath;
      if (parentPath.isEmpty()) {
        fullPath = fieldName;
      } else {
        fullPath = parentPath + "." + fieldName;
      }
      builder.suggest(fullPath);
    }
    return builder.buildFuture();
  };

  // ============ 新增 value 参数补全 ============

  private static final SuggestionProvider<CommandSourceStack> VALUE_SUGGESTIONS = (ctx, builder) -> {
    CommandSourceStack source = ctx.getSource();
    ServerLevel level;
    try {
      level = getLevel(source);
    } catch (CommandSyntaxException e) {
      return builder.buildFuture();
    }
    AreasWorldComponent component;
    try {
      component = getComponent(level);
    } catch (CommandSyntaxException e) {
      return builder.buildFuture();
    }
    Object root;
    try {
      root = getRoot(component);
    } catch (CommandSyntaxException e) {
      return builder.buildFuture();
    }
    String path;
    try {
      path = ctx.getArgument("path", String.class);
    } catch (IllegalArgumentException e) {
      return builder.buildFuture();
    }

    String[] pathParts = path.split("\\.");
    try {
      FieldAccess access = getFieldAccess(root, pathParts);
      Field field = access.field;
      Class<?> fieldType = field.getType();

      if (Collection.class.isAssignableFrom(fieldType)) {
        // 集合类型：建议 [] 以及元素类型的默认值
        builder.suggest("[]");
        Class<?> elementType = getCollectionElementType(field);
        if (elementType == null) {
          // 如果无法获取泛型，尝试从集合实例获取，但补全时可能为空，故用 Object
          elementType = Object.class;
        }
        addDefaultSuggestions(builder, elementType);
      } else {
        // 非集合：直接根据字段类型建议
        addDefaultSuggestions(builder, fieldType);
      }
    } catch (Exception ignored) {
    }
    return builder.buildFuture();
  };

  private static void addDefaultSuggestions(SuggestionsBuilder builder, Class<?> type) {
    if (type.isEnum()) {
      for (Object constant : type.getEnumConstants()) {
        builder.suggest(((Enum<?>) constant).name());
      }
    } else if (type == String.class) {
      builder.suggest("example");
      builder.suggest("test");
    } else if (type == Integer.class || type == int.class) {
      builder.suggest("0");
      builder.suggest("1");
    } else if (type == Long.class || type == long.class) {
      builder.suggest("0");
      builder.suggest("1");
    } else if (type == Double.class || type == double.class) {
      builder.suggest("0.0");
      builder.suggest("1.0");
    } else if (type == Float.class || type == float.class) {
      builder.suggest("0.0");
      builder.suggest("1.0");
    } else if (type == Boolean.class || type == boolean.class) {
      builder.suggest("true");
      builder.suggest("false");
    } else {
      // 复杂对象，建议 JSON 对象和数组
      builder.suggest("{}");
      builder.suggest("[]");
    }
  }

  /**
   * 递归查找字段（包括父类）
   */
  private static Field findField(Class<?> clazz, String name) throws NoSuchFieldException {
    while (clazz != null && clazz != Object.class) {
      try {
        Field field = clazz.getDeclaredField(name);
        return field;
      } catch (NoSuchFieldException e) {
        clazz = clazz.getSuperclass();
      }
    }
    throw new NoSuchFieldException("Field " + name + " not found");
  }

  /**
   * 获取类及其所有父类的字段列表（排除 Object 类）
   */
  private static List<Field> getAllFields(Class<?> clazz) {
    List<Field> fields = new ArrayList<>();
    while (clazz != null && clazz != Object.class) {
      fields.addAll(Arrays.asList(clazz.getDeclaredFields()));
      clazz = clazz.getSuperclass();
    }
    return fields;
  }
}