package org.agmas.noellesroles.game.roles.innocence.auto_mechanic;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.role.ModRoles;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class WheelchairWarrantyItem extends Item {
    private static final Map<MinecraftServer, RoundOffers> ROUND_OFFERS = new WeakHashMap<>();

    public WheelchairWarrantyItem() {
        super(new Properties().stacksTo(1));
    }

    static boolean canOpen(Player player) {
        return player.isAlive() && GameUtils.isGameRunning(player) && GameUtils.isPlayerAliveAndSurvival(player)
                && !SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.AUTO_MECHANIC);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!canOpen(player)) return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer buyer) {
            if (!WheelchairWarrantyMenu.open(buyer, offersFor(buyer))) return InteractionResultHolder.fail(stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static synchronized List<ShopEntry> offersFor(ServerPlayer buyer) {
        MinecraftServer server = buyer.serverLevel().getServer();
        long roundStart = GameUtils.startTime;
        RoundOffers round = ROUND_OFFERS.get(server);
        if (round == null || round.start != roundStart) {
            round = new RoundOffers(roundStart);
            ROUND_OFFERS.put(server, round);
        }
        return round.forPlayer(buyer);
    }

    private static final class RoundOffers {
        private final long start;
        private final Map<UUID, List<ShopEntry>> byPlayer = new HashMap<>();
        private final List<List<ShopEntry>> combinations = new ArrayList<>();
        private final List<List<ShopEntry>> unassigned;

        private RoundOffers(long start) {
            this.start = start;
            var pool = AutoMechanicRole.warrantyModuleEntries();
            for (int i = 0; i < pool.size(); i++) {
                combinations.add(List.of(pool.get(i)));
                for (int j = i + 1; j < pool.size(); j++) {
                    combinations.add(List.of(pool.get(i), pool.get(j)));
                    for (int k = j + 1; k < pool.size(); k++) {
                        combinations.add(List.of(pool.get(i), pool.get(j), pool.get(k)));
                    }
                }
            }
            unassigned = new ArrayList<>(combinations);
        }

        private List<ShopEntry> forPlayer(ServerPlayer buyer) {
            return byPlayer.computeIfAbsent(buyer.getUUID(), ignored -> draw(buyer));
        }

        private List<ShopEntry> draw(ServerPlayer buyer) {
            int count = 1 + buyer.getRandom().nextInt(3);
            var available = unassigned.isEmpty() ? combinations : unassigned;
            var preferred = available.stream().filter(entries -> entries.size() == count).toList();
            var choices = preferred.isEmpty() ? available : preferred;
            var selection = choices.get(buyer.getRandom().nextInt(choices.size()));
            unassigned.remove(selection);
            return selection;
        }
    }
}
