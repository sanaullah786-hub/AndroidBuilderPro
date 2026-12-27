package com.androidbuilderpro.tasks;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class TaskRunnerTest {

    @Test
    public void runsTask() throws Exception {
        final CountDownLatch l = new CountDownLatch(1);
        TaskRunner.submit(null, new TaskRunner.Task() {
            public void run(TaskRunner.Token t) {
                l.countDown();
            }
        });
        assertTrue(l.await(2, TimeUnit.SECONDS));
    }

    @Test
    public void sameKeyIsDeduplicatedWhileRunning() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger runs = new AtomicInteger();
        TaskRunner.Task t = new TaskRunner.Task() {
            public void run(TaskRunner.Token tk) throws Exception {
                runs.incrementAndGet();
                release.await(5, TimeUnit.SECONDS);
            }
        };
        TaskRunner.Handle a = TaskRunner.submit("dedupe-key", t);
        TaskRunner.Handle b = TaskRunner.submit("dedupe-key", t);
        assertSame(a, b);
        assertTrue(TaskRunner.isRunning("dedupe-key"));
        release.countDown();
        for (int i = 0; i < 100 && !a.isDone(); i++) Thread.sleep(20);
        assertTrue(a.isDone());
        assertFalse(TaskRunner.isRunning("dedupe-key"));
        assertEquals(1, runs.get());
        // after completion the key can be used again
        TaskRunner.Handle c = TaskRunner.submit("dedupe-key", new TaskRunner.Task() {
            public void run(TaskRunner.Token tk) {
                runs.incrementAndGet();
            }
        });
        for (int i = 0; i < 100 && !c.isDone(); i++) Thread.sleep(20);
        assertEquals(2, runs.get());
    }

    @Test
    public void cancelInterruptsAndSetsFlag() throws Exception {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch finished = new CountDownLatch(1);
        final AtomicInteger sawInterrupt = new AtomicInteger();
        TaskRunner.Handle h = TaskRunner.submit("cancel-me", new TaskRunner.Task() {
            public void run(TaskRunner.Token tk) {
                started.countDown();
                try {
                    Thread.sleep(10000);
                } catch (InterruptedException e) {
                    sawInterrupt.incrementAndGet();
                } finally {
                    finished.countDown();
                }
            }
        });
        assertTrue(started.await(2, TimeUnit.SECONDS));
        h.cancel();
        assertTrue(finished.await(2, TimeUnit.SECONDS));
        assertTrue(h.isCancelled());
        assertEquals(1, sawInterrupt.get());
    }

    @Test
    public void scopeCancelsEverything() throws Exception {
        TaskRunner.Scope scope = new TaskRunner.Scope();
        final CountDownLatch started = new CountDownLatch(2);
        TaskRunner.Task t = new TaskRunner.Task() {
            public void run(TaskRunner.Token tk) throws Exception {
                started.countDown();
                while (!tk.isCancelled()) Thread.sleep(10);
            }
        };
        TaskRunner.Handle a = scope.submit("scope-a", t);
        TaskRunner.Handle b = scope.submit("scope-b", t);
        assertTrue(started.await(2, TimeUnit.SECONDS));
        scope.cancelAll();
        assertTrue(a.isCancelled() && b.isCancelled());
        for (int i = 0; i < 100 && (!a.isDone() || !b.isDone()); i++) Thread.sleep(20);
        assertTrue(a.isDone() && b.isDone());
        assertEquals(0, scope.active());
    }

    @Test
    public void taskThatThrowsDoesNotBreakTheRunner() throws Exception {
        TaskRunner.Handle h = TaskRunner.submit("thrower", new TaskRunner.Task() {
            public void run(TaskRunner.Token tk) throws Exception {
                throw new IllegalStateException("boom");
            }
        });
        for (int i = 0; i < 100 && !h.isDone(); i++) Thread.sleep(20);
        assertTrue(h.isDone());
        final CountDownLatch l = new CountDownLatch(1);
        TaskRunner.submit(null, new TaskRunner.Task() {
            public void run(TaskRunner.Token tk) {
                l.countDown();
            }
        });
        assertTrue(l.await(2, TimeUnit.SECONDS));
    }
}
