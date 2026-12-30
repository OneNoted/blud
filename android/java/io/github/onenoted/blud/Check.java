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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Check extends JobService {
    private static final int GLANCE = 0, LOOK = 1;
    private static final long OFTEN = 900_000, PATIENCE = 40_000, GLANCES_FOR = 15_000, SENDS_AFTER = 10_000, AGAIN = 300_000, SETTLES = 1_500;
    private static final Handler main = new Handler(Looper.getMainLooper());

    private record Errand(Check service, JobParameters asked, Set<String> left) { }

    private static final Map<Integer, Errand> open = new ConcurrentHashMap<>();

    static boolean holds(String core) {
        for (Errand one : open.values()) if (one.left.contains(core)) return true;
        return false;
    }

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

    private static int number(JobScheduler all, String core) {
        Map<Integer, String> jobs = new HashMap<>();
        for (JobInfo job : all.getAllPendingJobs()) jobs.put(job.getId(), job.getExtras().getString("core"));
        for (var entry : open.entrySet()) {
            JobParameters asked = entry.getValue().asked;
            if (asked != null) jobs.put(entry.getKey(), asked.getExtras().getString("core"));
        }
        return Delivery.number(core, jobs);
    }

    static synchronized void deliver(Context on, String core, boolean now) {
        JobScheduler all = on.getSystemService(JobScheduler.class);
        int id = number(all, core);
        JobInfo old = all.getPendingJob(id);
        if (open.containsKey(id) || (old != null && (!now || old.getMinLatencyMillis() == 0))) return;
        PersistableBundle with = new PersistableBundle();
        with.putString("core", core);
        JobInfo.Builder made = new JobInfo.Builder(id, new ComponentName(on, Check.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setExtras(with).setPersisted(true).setBackoffCriteria(AGAIN, JobInfo.BACKOFF_POLICY_LINEAR);
        if (!now) made.setMinimumLatency(SENDS_AFTER);
        else if (Build.VERSION.SDK_INT >= 31) made.setExpedited(true);
        if (all.schedule(made.build()) == JobScheduler.RESULT_FAILURE && now && Build.VERSION.SDK_INT >= 31) all.schedule(made.setExpedited(false).build());
    }

    static synchronized void delivered(Context on, String core) {
        JobScheduler all = on.getSystemService(JobScheduler.class);
        int id = number(all, core);
        JobInfo job = all.getPendingJob(id);
        if (!open.containsKey(id) && job != null && core.equals(job.getExtras().getString("core"))) all.cancel(id);
    }

    private static JSONObject kept() {
        try { return new JSONObject(new String(Vault.load("places.json", false), StandardCharsets.UTF_8)); } catch (JSONException none) { return new JSONObject(); }
    }

    static String place() {
        String on = kept().optString("on");
        return valid(on) ? "c-" + on : "";
    }

    private static boolean valid(String id) { return !id.isEmpty() && !id.contains("/") && !id.contains("..") && !id.contains("\n"); }

    private static List<String> places(Context on) {
        List<String> out = new ArrayList<>();
        JSONArray all = kept().optJSONArray("all");
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject item = all.optJSONObject(i);
            if (item == null || !valid(item.optString("id"))) continue;
            String name = "c-" + item.optString("id");
            if (Vault.inside(name).isDirectory()) out.add(name);
        }
        return out;
    }

    static void glance() {
        new Thread(() -> {
            List<String> all = places(Core.on);
            main.post(() -> {
                all.removeIf(name -> Core.looked(name));
                begin(GLANCE, null, null, all, GLANCES_FOR);
            });
        }, "glance").start();
    }

    @Override public boolean onStartJob(JobParameters asked) {
        Core.ready(this);
        int id = asked.getJobId();
        if (id == LOOK) {
            if (!Bell.asked(this)) return false;
            Watch.ensure(getApplicationContext());
        }
        new Thread(() -> {
            String core = id == LOOK ? "" : asked.getExtras().getString("core", "");
            List<String> all = id == LOOK ? places(this) : core.isEmpty() || !Vault.inside(core).isDirectory() ? List.of() : List.of(core);
            main.post(() -> begin(id, this, asked, all, PATIENCE));
        }, "check").start();
        return true;
    }

    private static void begin(int id, Check service, JobParameters asked, List<String> all, long patience) {
        if (all.isEmpty()) {
            if (service != null) service.jobFinished(asked, false);
            return;
        }
        Errand made = new Errand(service, asked, ConcurrentHashMap.newKeySet());
        made.left.addAll(all);
        open.put(id, made);
        main.postDelayed(() -> finish(id, made, "late"), patience);
        new Thread(() -> {
            for (String name : all) Core.near(name);
            Core.hold();
            for (String name : all) {
                Core one = Core.named(name);
                if (one != null) one.listen();
                else main.post(() -> drop(name));
            }
        }, "check").start();
    }

    @Override public boolean onStopJob(JobParameters asked) {
        open.remove(asked.getJobId());
        Core.hold();
        return asked.getJobId() != LOOK;
    }

    static void heard(Core core, JSONObject now) {
        if (open.isEmpty()) return;
        boolean over = now.optBoolean("gone") || (now.optBoolean("live") && now.optInt("looks") == 0 && now.optInt("unsent") == 0);
        if (over && holds(core.name)) main.postDelayed(() -> drop(core.name), SETTLES);
    }

    private static void drop(String core) {
        for (Map.Entry<Integer, Errand> each : open.entrySet()) if (each.getValue().left.remove(core) && each.getValue().left.isEmpty()) finish(each.getKey(), each.getValue(), "done");
        Core.hold();
    }

    private static void finish(int id, Errand one, String how) {
        if (!open.remove(id, one)) return;
        if (one.service != null) {
            one.service.jobFinished(one.asked, how.equals("late") && id != LOOK);
            Report.add("looked in the background, " + how);
        }
        Core.hold();
    }
}
