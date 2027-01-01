package io.github.onenoted.blud;

import java.util.Map;

final class Delivery {
    static int number(String core, Map<Integer, String> jobs) {
        for (var job : jobs.entrySet()) if (core.equals(job.getValue())) return job.getKey();
        int id = 1000;
        while (jobs.containsKey(id)) id++;
        return id;
    }
}
