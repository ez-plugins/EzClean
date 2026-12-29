package com.skyblockexp.ezclean;

import com.skyblockexp.ezclean.util.FoliaScheduler;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verifies that on a non-Folia server, scheduling goes through the Bukkit scheduler. */
class FoliaSchedulerTest {

    private final JavaPlugin plugin = mock(JavaPlugin.class);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final BukkitTask scheduled = mock(BukkitTask.class);
    private final Runnable task = () -> {};
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setUp() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
    }

    @AfterEach
    void tearDown() {
        bukkit.close();
    }

    @Test
    void isFolia_returnsFalseWithoutRegionizedServer() {
        assertFalse(FoliaScheduler.isFolia());
    }

    @Test
    void runGlobalLater_schedulesAndCancels() {
        when(scheduler.runTaskLater(plugin, task, 1L)).thenReturn(scheduled);
        FoliaScheduler.runGlobalLater(plugin, task, 1L).run();
        verify(scheduled).cancel();
    }

    @Test
    void runGlobalTimer_schedulesAndCancels() {
        when(scheduler.runTaskTimer(plugin, task, 20L, 20L)).thenReturn(scheduled);
        FoliaScheduler.runGlobalTimer(plugin, task, 20L, 20L).run();
        verify(scheduled).cancel();
    }

    @Test
    void runAsync_usesAsyncScheduler() {
        FoliaScheduler.runAsync(plugin, task);
        verify(scheduler).runTaskAsynchronously(plugin, task);
    }
}
