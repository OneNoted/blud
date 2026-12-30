package io.github.onenoted.blud;

import java.util.HashMap;

final class DeliveryCheck {
    public static void main(String[] args) {
        var jobs = new HashMap<Integer, String>();
        int a = Delivery.number("c-Aa", jobs);
        jobs.put(a, "c-Aa");
        int b = Delivery.number("c-BB", jobs);
        if (b == a) throw new AssertionError("two deliveries have one job");
        jobs.put(b, "c-BB");
        jobs.remove(a);
        if (Delivery.number("c-BB", jobs) != b || Delivery.number("c-Aa", jobs) == b) throw new AssertionError();
        System.out.println("delivery: ok");
    }
}
