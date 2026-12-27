package com.androidbuilderpro.tasks;

import com.androidbuilderpro.logging.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded background executor shared by the whole app (replaces ad-hoc raw threads).
 * <ul>
 *   <li>Named keys de-duplicate work: submitting a key that is still running returns the running handle.</li>
 *   <li>A {@link Scope} groups the tasks of one screen so they can all be cancelled in onDestroy.</li>
 *   <li>Cancellation sets a flag and interrupts the worker thread; long tasks should call {@link Token#check()}.</li>
 * </ul>
 * Pure Java (no Android classes) so it is unit tested on the JVM. Callers post results to the UI thread themselves.
 */
public final class TaskRunner {

    public interface Task {
        void run(Token token) throws Exception;
    }

    /** Passed to a running task so it can notice cancellation. */
    public static final class Token {
        private volatile boolean cancelled;

        public boolean isCancelled() {
            return cancelled;
        }

        /** Throws {@link CancellationException} if the task was cancelled. */
        public void check() {
            if (cancelled) throw new CancellationException("Cancelled");
        }
    }

    public static final class Handle {
        private final Token token = new Token();
        private volatile Future<?> future;
        private volatile boolean done;
        private final String key;

        Handle(String key) {
            this.key = key;
        }

        public void cancel() {
            token.cancelled = true;
            Future<?> f = future;
            if (f != null) f.cancel(true);
        }

        public boolean isCancelled() {
            return token.cancelled;
        }

        public boolean isDone() {
            return done;
        }

        public String key() {
            return key;
        }
    }

    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final ConcurrentHashMap<String, Handle> RUNNING = new ConcurrentHashMap<String, Handle>();
    private static final ThreadPoolExecutor POOL = new ThreadPoolExecutor(2, 4, 30, TimeUnit.SECONDS,
            new LinkedBlockingQueue<Runnable>(64), new ThreadFactory() {
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "abp-task-" + COUNTER.incrementAndGet());
            t.setDaemon(true);
            return t;
        }
    });

    static {
        // Queue is bounded (64) but core 2 / max 4 only grows when the queue is full; allow idle core threads to exit.
        POOL.allowCoreThreadTimeOut(true);
    }

    private TaskRunner() {
    }

    /** Runs the task. A non-null key makes this a no-op returning the existing handle while that key is still running. */
    public static Handle submit(final String key, final Task task) {
        final Handle h = new Handle(key);
        if (key != null) {
            Handle existing = RUNNING.putIfAbsent(key, h);
            if (existing != null && !existing.isDone()) return existing;
            if (existing != null) RUNNING.put(key, h);
        }
        try {
            h.future = POOL.submit(new Runnable() {
                public void run() {
                    try {
                        if (!h.token.cancelled) task.run(h.token);
                    } catch (CancellationException ignored) {
                        // cancelled
                    } catch (Exception e) {
                        // Callers report their own errors to the UI; this is the safety net so nothing disappears silently.
                        Logger.e("tasks", "Unhandled exception in task " + key, e);
                    } finally {
                        h.done = true;
                        if (key != null) RUNNING.remove(key, h);
                    }
                }
            });
        } catch (RuntimeException rejected) {
            h.done = true;
            if (key != null) RUNNING.remove(key, h);
            throw rejected;
        }
        return h;
    }

    /** True while a task with this key is running or queued. */
    public static boolean isRunning(String key) {
        Handle h = RUNNING.get(key);
        return h != null && !h.isDone();
    }

    /** Groups handles so a screen can cancel everything it started. */
    public static final class Scope {
        private final List<Handle> handles = new ArrayList<Handle>();

        public synchronized Handle submit(String key, Task t) {
            Handle h = TaskRunner.submit(key, t);
            handles.remove(h);
            handles.add(h);
            for (int i = handles.size() - 1; i >= 0; i--) if (handles.get(i).isDone()) handles.remove(i);
            return h;
        }

        public synchronized void cancelAll() {
            for (Handle h : handles) h.cancel();
            handles.clear();
        }

        public synchronized int active() {
            int n = 0;
            for (Handle h : handles) if (!h.isDone()) n++;
            return n;
        }
    }
}
