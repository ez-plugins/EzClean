package com.skyblockexp.ezclean.scheduler;

import com.skyblockexp.ezclean.config.CleanupSettings;
import com.skyblockexp.ezclean.util.FoliaScheduler;

import java.util.List;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** On Folia, a player owned by another region must not be read. */
class RemovalEvaluatorFoliaProximityTest {

    @Test
    void onlyPlayersOwnedByTheCurrentRegionProtectItems() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("cleaners.test.remove.dropped-items", true);
        config.set("cleaners.test.protect.player-proximity.dropped-items", 5);
        CleanupSettings settings = CleanupSettings.fromConfiguration(config, Logger.getLogger("test")).get(0);

        World world = mock(World.class);
        Player player = mock(Player.class);
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.getPlayers()).thenReturn(List.of(player));
        Item item = mock(Item.class);
        when(item.getType()).thenReturn(EntityType.ITEM);
        when(item.getWorld()).thenReturn(world);
        when(item.getLocation()).thenReturn(new Location(world, 1, 64, 0));
        RemovalEvaluator evaluator = new RemovalEvaluator(null);

        try (MockedStatic<FoliaScheduler> folia = mockStatic(FoliaScheduler.class);
                MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            folia.when(FoliaScheduler::isFolia).thenReturn(true);

            assertEquals("dropped-items", evaluator.evaluateRemovalGroup(item, settings, "world", null));
            verify(player, never()).getLocation();

            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(true);
            assertNull(evaluator.evaluateRemovalGroup(item, settings, "world", null));
        }
    }
}
