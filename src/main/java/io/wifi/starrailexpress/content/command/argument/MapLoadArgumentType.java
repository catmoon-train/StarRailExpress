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

package io.wifi.starrailexpress.content.command.argument;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.wifi.starrailexpress.game.MapManager;
import net.minecraft.commands.CommandSourceStack;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public class MapLoadArgumentType  implements ArgumentType<String> {





    public static String escapeIfRequired(String input) {
        for(char c : input.toCharArray()) {
            if (!StringReader.isAllowedInUnquotedString(c)) {
                return escape(input);
            }
        }

        return input;
    }
    private final StringArgumentType.StringType type;

    private MapLoadArgumentType(StringArgumentType.StringType type) {
        this.type = type;
    }
    public static MapLoadArgumentType word() {
        return new MapLoadArgumentType(StringArgumentType.StringType.SINGLE_WORD);
    }

    public static MapLoadArgumentType string() {
        return new MapLoadArgumentType(StringArgumentType.StringType.QUOTABLE_PHRASE);
    }

    public static MapLoadArgumentType greedyString() {
        return new MapLoadArgumentType(StringArgumentType.StringType.GREEDY_PHRASE);
    }

    public static String getString(CommandContext<?> context, String name) {
        return (String)context.getArgument(name, String.class);
    }
    private static String escape(String input) {
        StringBuilder result = new StringBuilder("\"");

        for(int i = 0; i < input.length(); ++i) {
            char c = input.charAt(i);
            if (c == '\\' || c == '"') {
                result.append('\\');
            }

            result.append(c);
        }

        result.append("\"");
        return result.toString();
    }


    public static final SuggestionProvider<CommandSourceStack> SUGGESTIONS =
            (context, builder) -> suggestMaps(context.getSource(), builder);

    public static CompletableFuture<Suggestions> suggestMaps(CommandSourceStack source, SuggestionsBuilder builder) {
        if (source == null) return Suggestions.empty();
        String remaining = builder.getRemaining();
        String lowerRemaining = remaining.toLowerCase(Locale.ROOT);
        String query = (lowerRemaining.startsWith("\"") || lowerRemaining.startsWith("'"))
                ? lowerRemaining.substring(1) : lowerRemaining;
        for (String mapId : MapManager.getAvailableMaps(source.getLevel(), true)) {
            if (mapId == null || mapId.isBlank()) continue;
            String escaped = escapeIfRequired(mapId);
            String lowerId = mapId.toLowerCase(Locale.ROOT);
            if (query.isEmpty() || lowerId.startsWith(query) || lowerId.contains(query)
                    || escaped.toLowerCase(Locale.ROOT).startsWith(lowerRemaining)) {
                builder.suggest(escaped);
            }
        }
        return builder.buildFuture();
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        return context.getSource() instanceof CommandSourceStack css
                ? suggestMaps(css, builder)
                : Suggestions.empty();
    }

    public String parse(StringReader reader) throws CommandSyntaxException {
        if (this.type == StringArgumentType.StringType.GREEDY_PHRASE) {
            String text = reader.getRemaining();
            reader.setCursor(reader.getTotalLength());
            return text;
        } else {
            return this.type == StringArgumentType.StringType.SINGLE_WORD ? reader.readUnquotedString() : reader.readString();
        }
    }


    @Override
    public Collection<String> getExamples() {
        return List.of();
    }
}
