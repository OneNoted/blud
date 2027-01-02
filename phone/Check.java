package io.github.onenoted.blud;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

record JobCall(Check service, JobParameters asked) {
    void finish(boolean retry) { service.jobFinished(asked, retry); }
}

public final class Check extends JobService {
    private static final int GLANCE = 0, LOOK = 1;
    private static final long OFTEN = 900_000, PATIENCE = 40_000, GLANCES_FOR = 15_000, SENDS_AFTER = 10_000, AGAIN = 300_000, SETTLES = 1_500;
    private static final Handler main = new Handler(Looper.getMainLooper());

    private static volatile long jobs;
    private static final int STOPPED = 0, COMPLETE = 1, LATE = 2, UNAVAILABLE = 3;
    private static native long create();
    private static native String rooms(String home, String core, byte[] places);
    private static synchronized native long reserve(long jobs, int id, String core, JobCall callback);
    private static synchronized native boolean begin(long jobs, long ticket, String rooms);
    private static synchronized native boolean current(long jobs, long ticket);
    private static synchronized native long hearing(long jobs, String core);
    private static synchronized native boolean settle(long jobs, String core, long at, boolean missing);
    private static synchronized native boolean end(long jobs, int id, long ticket, int reason);

    static void ready() {
        jobs = create();
        if (jobs == 0) throw new OutOfMemoryError();
    }

    static boolean holds(String core) { return hearing(jobs, core) != 0; }

    static void plan(Context on) {
        JobScheduler all = on.getSystemService(JobScheduler.class);
        if (!Bell.asked(on)) {
            all.cancel(LOOK);
            return;
        }
        long every = OFTEN;
        JobInfo old = all.getPendingJob(LOOK);
        if (old != null && old.getIntervalMillis() == every) return;
        all.schedule(new JobInfo.Builder(LOOK, new ComponentName(on, Check.class)).setPeriodic(every).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    private static native int numberFor(long jobs, String core, String pending, boolean send);

    private static int number(JobScheduler all, String core, boolean send) {
        Map<String, String> pending = new HashMap<>();
        for (JobInfo job : all.getAllPendingJobs()) pending.put(Integer.toString(job.getId()), job.getExtras().getString("core", ""));
        return numberFor(jobs, core, new JSONObject(pending).toString(), send);
    }

    static synchronized void press(Context on, Core core, byte[] action) {
        core.post(Core.PRESS, 0, action);
        deliver(on, core.name, true);
    }

    static synchronized void deliver(Context on, String core, boolean now) {
        JobScheduler all = on.getSystemService(JobScheduler.class);
        int id = number(all, core, true);
        if (id < 0) return;
        JobInfo old = all.getPendingJob(id);
        if (old != null && (!now || old.getMinLatencyMillis() == 0)) return;
        PersistableBundle with = new PersistableBundle();
        with.putString("core", core);
        JobInfo.Builder made = new JobInfo.Builder(id, new ComponentName(on, Check.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setExtras(with).setPersisted(true).setBackoffCriteria(AGAIN, JobInfo.BACKOFF_POLICY_LINEAR);
        if (!now) made.setMinimumLatency(SENDS_AFTER);
        else if (Build.VERSION.SDK_INT >= 31) made.setExpedited(true);
        if (all.schedule(made.build()) == JobScheduler.RESULT_FAILURE && now && Build.VERSION.SDK_INT >= 31) all.schedule(made.setExpedited(false).build());
    }

    static synchronized void delivered(Context on, String core) {
        JobScheduler all = on.getSystemService(JobScheduler.class);
        int id = number(all, core, false);
        if (id < 0) return;
        JobInfo job = all.getPendingJob(id);
        if (job != null && core.equals(job.getExtras().getString("core"))) all.cancel(id);
    }

    private static String places() throws Vault.Unavailable {
        return rooms(Vault.inside("").getPath(), null, Vault.opened("places.json").bytes());
    }

    static void glance() {
        Vault.whenReady(Core.files, () -> !Core.seen && Bell.asked(Core.on), () -> {
            String all = places();
            if (all == null) throw new Vault.Unavailable();
            main.post(() -> {
                if (Core.seen || !Bell.asked(Core.on) || all.isEmpty()) return;
                long ticket = reserve(jobs, GLANCE, "", null);
                if (ticket != 0) listen(GLANCE, ticket, all);
            });
        });
    }

    @Override public boolean onStartJob(JobParameters asked) {
        Core.ready(this);
        int id = asked.getJobId();
        if (id == LOOK) {
            if (!Bell.asked(this)) return false;
            Watch.ensure(getApplicationContext());
        }
        String core = id == LOOK ? "" : asked.getExtras().getString("core", "");
        long ticket = reserve(jobs, id, core, new JobCall(this, asked));
        if (ticket == 0) return false;
        main.postDelayed(() -> finish(id, ticket, LATE), PATIENCE);
        Core.files.execute(() -> {
            if (!current(jobs, ticket)) return;
            try {
                String all = id == LOOK ? places() : rooms(Vault.inside("").getPath(), core, null);
                main.post(() -> listen(id, ticket, all));
            } catch (Vault.Unavailable later) { main.post(() -> finish(id, ticket, UNAVAILABLE)); }
        });
        return true;
    }

    private static void listen(int id, long ticket, String rooms) {
        if (rooms == null || rooms.isEmpty() || !begin(jobs, ticket, rooms)) {
            finish(id, ticket, rooms == null ? UNAVAILABLE : COMPLETE);
            return;
        }
        if (id == GLANCE) main.postDelayed(() -> finish(id, ticket, LATE), GLANCES_FOR);
        Core.hold();
        Core.files.execute(() -> {
            for (String name : rooms.split("\n")) {
                if (!current(jobs, ticket)) return;
                Core.near(name);
                Core one = Core.named(name);
                if (one != null) one.listen();
                else main.post(() -> { if (settle(jobs, name, ticket, true)) Core.hold(); });
            }
        });
    }

    @Override public boolean onStopJob(JobParameters asked) {
        boolean retry = end(jobs, asked.getJobId(), 0, STOPPED);
        Core.hold();
        return retry;
    }

    static long through(Core core) { return core == null ? 0 : hearing(jobs, core.name); }

    static void heard(String name, long through) {
        if (through != 0) main.postDelayed(() -> { if (settle(jobs, name, through, false)) Core.hold(); }, SETTLES);
    }

    private static void finish(int id, long ticket, int why) {
        end(jobs, id, ticket, why);
        Core.hold();
    }
}
