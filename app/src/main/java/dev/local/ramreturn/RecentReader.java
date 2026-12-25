package dev.local.ramreturn;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.*;

/** Read only two fixed Android diagnostics. The returned snapshot contains package names only. */
public final class RecentReader {
    private RecentReader() {}

    private static final int TIMEOUT_MS = 3000;
    private static final ThreadPoolExecutor IO =
            new ThreadPoolExecutor(
                    0,
                    1,
                    10,
                    TimeUnit.SECONDS,
                    new SynchronousQueue<Runnable>(),
                    r -> {
                        Thread t = new Thread(r, "RecentReader-io");
                        t.setDaemon(true);
                        return t;
                    });

    public static final class Snapshot {
        public final boolean ok;
        public final Set<String> recent, foreground;
        public final String error;

        private Snapshot(Set<String> recent, Set<String> foreground, String error) {
            this.ok = error.isEmpty();
            this.recent = Collections.unmodifiableSet(new HashSet<>(recent));
            this.foreground = Collections.unmodifiableSet(new HashSet<>(foreground));
            this.error = error;
        }
    }

    private static Snapshot failed(String msg) {
        return new Snapshot(Collections.emptySet(), Collections.emptySet(), msg);
    }

    private static String kind(Throwable e) {
        if (e == null) return "Unknown";
        String name = e.getClass().getSimpleName();
        Throwable cause = e.getCause();
        return cause == null ? name : name + "/" + cause.getClass().getSimpleName();
    }

    public static boolean granted(Context c) {
        try {
            return c.checkSelfPermission("android.permission.DUMP") == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException denied) {
            return false;
        }
    }

    /** Call from a worker. A failed snapshot must never be interpreted as an empty list. */
    public static Snapshot read(Context c) {
        if (!granted(c)) return failed("未授予 DUMP 权限");
        if (c.getMainLooper().isCurrentThread()) return failed("请在工作线程读取任务");
        Scan scan = new Scan();
        Future<Snapshot> task;
        try {
            task = IO.submit(scan);
        } catch (RejectedExecutionException busy) {
            return failed("上一次读取尚未结束");
        }
        try {
            return task.get(TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failed("读取已取消");
        } catch (TimeoutException e) {
            return failed("读取任务超时");
        } catch (ExecutionException e) {
            return failed("读取系统任务失败 " + scan.stage + " " + kind(e.getCause()));
        } catch (CancellationException e) {
            return failed("读取已取消");
        } finally {
            if (!task.isDone()) {
                task.cancel(true);
                scan.abort();
            }
        }
    }

    private static final class Scan implements Callable<Snapshot> {
        private volatile Process process;
        private volatile boolean cancelled;
        private volatile String stage = "启动";

        void abort() {
            cancelled = true;
            Process p = process;
            if (p != null) kill(p);
        }

        private static void kill(Process p) {
            try {
                p.destroy();
            } catch (RuntimeException ignored) {
            }
        }

        private Set<String> dump(boolean recent) throws IOException, InterruptedException {
            if (cancelled) throw new InterruptedException();
            stage = recent ? "启动列表" : "启动前台";
            Process p =
                    new ProcessBuilder(
                                    "/system/bin/dumpsys",
                                    "activity",
                                    recent ? "recents" : "activities")
                            .redirectErrorStream(true)
                            .start();
            process = p;
            try (BufferedReader in =
                    new BufferedReader(
                            new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                if (cancelled) throw new InterruptedException();
                stage = recent ? "解析列表" : "解析前台";
                Set<String> values = recent ? RecentParser.recent(in) : RecentParser.foreground(in);
                stage = "结束命令";
                if (p.waitFor() != 0) throw new RecentParser.Invalid("任务命令未成功");
                return values;
            } finally {
                kill(p);
                process = null;
            }
        }

        @Override
        public Snapshot call() {
            try {
                Set<String> recent = dump(true);
                return new Snapshot(recent, dump(false), "");
            } catch (RecentParser.Invalid e) {
                return failed(e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return failed("读取已取消");
            } catch (SecurityException e) {
                return failed("系统限制读取任务");
            } catch (IOException e) {
                return failed("无法运行系统任务命令 " + stage + " " + kind(e));
            } catch (RuntimeException e) {
                return failed("系统任务不可用 " + stage + " " + kind(e));
            }
        }
    }
}
