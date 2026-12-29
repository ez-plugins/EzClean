package com.skyblockexp.ezclean.scheduler;

import com.skyblockexp.ezclean.config.CleanupSettings;
import com.skyblockexp.ezclean.integration.PapiHook;
import com.skyblockexp.ezclean.integration.SparkHook;
import com.skyblockexp.ezclean.stats.CleanupStatsTracker;
import com.skyblockexp.ezclean.util.FoliaScheduler;

import io.papermc.paper.threadedregions.scheduler.EntityScheduler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Monster;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Drives whole cleanup runs on both the Folia and the Paper path. */
class EntityCleanupSchedulerRunTest {

    private final JavaPlugin plugin = mock(JavaPlugin.class);
    private final CleanupStatsTracker stats = mock(CleanupStatsTracker.class);
    private final World world = mock(World.class);
    private final ConsoleCommandSender console = mock(ConsoleCommandSender.class);
    private final List<Entity> entities = new ArrayList<>();
    /** Delayed tasks, run by {@link #runDelayedTasks()}. */
    private final List<Runnable> delayed = new ArrayList<>();

    private MockedStatic<Bukkit> bukkit;
    private MockedStatic<FoliaScheduler> folia;
    private MockedStatic<PapiHook> papi;
    private MockedStatic<SparkHook> spark;
    private Runnable tick;

    @BeforeEach
    void setUp() {
        bukkit = mockStatic(Bukkit.class);
        folia = mockStatic(FoliaScheduler.class);
        papi = mockStatic(PapiHook.class);
        spark = mockStatic(SparkHook.class);
        spark.when(SparkHook::getTps).thenReturn(20.0);
        spark.when(SparkHook::getMspt).thenReturn(10.0);

        when(world.getName()).thenReturn("world");
        when(world.getUID()).thenReturn(UUID.randomUUID());
        when(world.getEntities()).thenReturn(entities);
        bukkit.when(Bukkit::getWorlds).thenReturn(List.of(world));
        Server server = mock(Server.class);
        when(server.getConsoleSender()).thenReturn(console);
        bukkit.when(Bukkit::getServer).thenReturn(server);
        bukkit.when(Bukkit::getConsoleSender).thenReturn(console);
        bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of());

        folia.when(() -> FoliaScheduler.runGlobalTimer(any(), any(), anyLong(), anyLong())).thenAnswer(call -> {
            tick = call.getArgument(1);
            return (Runnable) () -> {};
        });
        folia.when(() -> FoliaScheduler.runGlobalLater(any(), any(), anyLong())).thenAnswer(call -> {
            delayed.add(call.getArgument(1));
            return (Runnable) () -> {};
        });
        folia.when(() -> FoliaScheduler.removeEntity(any(), any())).thenAnswer(call -> {
            call.<Entity>getArgument(0).remove();
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        spark.close();
        papi.close();
        folia.close();
        bukkit.close();
    }

    @Test
    void foliaRemovesEachEntityOnItsOwnScheduler() {
        folia.when(FoliaScheduler::isFolia).thenReturn(true);
        Monster first = add(Monster.class, EntityType.ZOMBIE, true);
        Monster second = add(Monster.class, EntityType.SKELETON, true);

        start(config()).triggerCleanup("test");
        runDelayedTasks();

        verify(first).remove();
        verify(second).remove();
        assertEquals(2, recordedRun().removed());
    }

    @Test
    void foliaSkipsEntitiesThatAreAlreadyGone() {
        folia.when(FoliaScheduler::isFolia).thenReturn(true);
        Monster gone = add(Monster.class, EntityType.ZOMBIE, false);

        start(config()).triggerCleanup("test");
        runDelayedTasks();

        verify(gone, never()).remove();
        assertEquals(0, recordedRun().removed());
    }

    @Test
    void foliaMergesNearbyItemsDuringCleanup() {
        folia.when(FoliaScheduler::isFolia).thenReturn(true);
        Item base = item(3);
        Item other = item(2);
        when(base.getNearbyEntities(3, 3, 3)).thenReturn(List.of(other));
        bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(other)).thenReturn(true);
        YamlConfiguration config = config();
        config.set("cleaners.test.merging.enabled", true);
        config.set("cleaners.test.remove.dropped-items", false);

        start(config).triggerCleanup("test");
        runDelayedTasks();

        verify(other).remove();
        assertEquals(1, recordedRun().groupCounts().get("merged-items"));
    }

    @Test
    void paperBatchesLargeRemovalsWhenAsyncRemovalIsOn() {
        Monster first = add(Monster.class, EntityType.ZOMBIE, true);
        Monster second = add(Monster.class, EntityType.SKELETON, true);
        when(first.isValid()).thenReturn(true);
        when(second.isValid()).thenReturn(true);
        YamlConfiguration config = config();
        config.set("cleaners.test.performance.async-removal", true);
        config.set("cleaners.test.performance.async-removal-batch-size", 1);

        start(config).triggerCleanup("test");
        verify(first, never()).remove();
        runDelayedTasks();

        verify(first).remove();
        verify(second).remove();
        assertEquals(2, recordedRun().removed());
    }

    @Test
    void paperRemovesImmediatelyByDefault() {
        Monster monster = add(Monster.class, EntityType.ZOMBIE, true);

        start(config()).triggerCleanup("test");

        verify(monster).remove();
        assertEquals(1, recordedRun().removed());
    }

    @Test
    void paperWarningIncludesPreCleanSummary() {
        assertPreCleanSummaryIsBroadcast();
    }

    @Test
    void foliaWarningIncludesPreCleanSummary() {
        folia.when(FoliaScheduler::isFolia).thenReturn(true);
        assertPreCleanSummaryIsBroadcast();
    }

    private void assertPreCleanSummaryIsBroadcast() {
        add(Monster.class, EntityType.ZOMBIE, true);
        YamlConfiguration config = config();
        config.set("cleaners.test.interval-minutes", 2);
        config.set("cleaners.test.warning.enabled", true);
        config.set("cleaners.test.warning.minutes-before", 1);
        config.set("cleaners.test.broadcast.pre-clean.message", "summary {top_worlds} <top_worlds>");
        start(config);

        for (int second = 0; second < 60; second++) {
            tick.run();
        }
        runDelayedTasks();

        ArgumentCaptor<String> messages = ArgumentCaptor.forClass(String.class);
        verify(console, atLeastOnce()).sendMessage(messages.capture());
        assertTrue(messages.getAllValues().stream().anyMatch(m -> m.contains("world (1)")),
                messages.getAllValues().toString());
    }

    private YamlConfiguration config() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("cleaners.test.interval-minutes", 60);
        config.set("cleaners.test.remove.hostile-mobs", true);
        config.set("cleaners.test.broadcast.start.enabled", false);
        config.set("cleaners.test.broadcast.summary.enabled", false);
        return config;
    }

    private EntityCleanupScheduler start(YamlConfiguration config) {
        List<CleanupSettings> settings = CleanupSettings.fromConfiguration(config, Logger.getLogger("test"));
        EntityCleanupScheduler scheduler = new EntityCleanupScheduler(plugin, settings, null, stats, null);
        scheduler.enable();
        return scheduler;
    }

    private Item item(int amount) {
        Item item = add(Item.class, EntityType.ITEM, true);
        ItemStack stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(Material.DIRT);
        when(stack.getAmount()).thenReturn(amount);
        when(stack.getMaxStackSize()).thenReturn(64);
        when(stack.isSimilar(any())).thenReturn(true);
        when(item.getItemStack()).thenReturn(stack);
        when(item.isValid()).thenReturn(true);
        return item;
    }

    /** Adds an entity; {@code present} is false for one that is gone before its task runs. */
    private <T extends Entity> T add(Class<T> kind, EntityType type, boolean present) {
        T entity = mock(kind);
        when(entity.getType()).thenReturn(type);
        when(entity.getWorld()).thenReturn(world);
        when(entity.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        EntityScheduler scheduler = mock(EntityScheduler.class);
        when(scheduler.execute(eq(plugin), any(), any(), anyLong())).thenAnswer(call -> {
            call.<Runnable>getArgument(present ? 1 : 2).run();
            return true;
        });
        when(entity.getScheduler()).thenReturn(scheduler);
        entities.add(entity);
        return entity;
    }

    private void runDelayedTasks() {
        while (!delayed.isEmpty()) {
            delayed.remove(0).run();
        }
    }

    private CleanupStatsTracker.CleanupRunStats recordedRun() {
        ArgumentCaptor<CleanupStatsTracker.CleanupRunStats> run =
                ArgumentCaptor.forClass(CleanupStatsTracker.CleanupRunStats.class);
        verify(stats).recordRun(anyString(), run.capture());
        return run.getValue();
    }
}
