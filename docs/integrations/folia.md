---
title: Folia
parent: Integrations
nav_order: 5
description: Folia-compatible entity removal using region-thread-safe scheduling.
---

# Folia

[Folia](https://papermc.io/software/folia) is a Paper fork that introduces
**regionised multithreading** — each world region runs on its own thread. Standard
`Bukkit.getScheduler()` calls are unsafe on Folia because they always run on the
global thread rather than the owning region thread.

EzClean is fully Folia-aware and uses a scheduler abstraction (`FoliaScheduler`)
that dispatches every task to the correct thread at runtime.

{: .note }
No special configuration is needed. EzClean detects Folia automatically and adjusts
its scheduling behaviour accordingly.

## How EzClean handles Folia

### Entity handling

On Folia, an entity may only be read or changed by the region thread that owns it. EzClean
lists the loaded entities, then evaluates and removes each one through
`entity.getScheduler()`. Cleanup totals are reported once every entity has been handled.

Item and XP merging only combines entities owned by the same region.

### Post-cleanup work

`finishCleanup` (stats recording, summary broadcast, post-cleanup commands) always
executes on the global region thread, which is safe for console commands and server-wide
broadcasts.

## Configuration on Folia

No Folia-specific settings are needed. EzClean always evaluates and removes each entity on the
region thread that owns it, so `performance.async-removal` and `async-removal-batch-size`
have no effect.

## Plugin.yml declaration

EzClean declares Folia support in `plugin.yml`:

```yaml
folia-supported: true
```

This is required for the plugin to load on Folia without a compatibility warning.
