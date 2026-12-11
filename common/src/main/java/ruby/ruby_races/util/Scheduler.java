package ruby.ruby_races.util;

import java.util.ArrayList;
import java.util.List;

/** Tiny server-tick scheduler (replaces BukkitScheduler.runTaskLater). Server thread only. */
public final class Scheduler {
    private record Task(long at, Runnable run) {}

    private static final List<Task> TASKS = new ArrayList<>();
    private static long now = 0;

    private Scheduler() {}

    public static void later(int ticks, Runnable r) { TASKS.add(new Task(now + Math.max(1, ticks), r)); }

    public static void tick() {
        now++;
        if (TASKS.isEmpty()) return;
        List<Task> due = new ArrayList<>();
        TASKS.removeIf(t -> { if (t.at <= now) { due.add(t); return true; } return false; });
        for (Task t : due) t.run.run();
    }

    public static void clear() { TASKS.clear(); }
}
