package com.example.generated;

import java.util.ArrayList;
import java.util.List;

/**
 * کلاس پایه برای مدل‌سازی یک شبیه‌ساز (Simulator).
 * این کلاس به‌صورت ماژولار برای تعریف ساختار نرم‌افزارها استفاده می‌شود.
 */
public class Simulator {

    private final String simulatorId;
    private final String name;
    private final List<String> components; // لیست ماژول‌ها (مثلاً UI, Logic)
    private boolean isRunning;

    public Simulator(String id, String name) {
        this.simulatorId = id;
        this.name = name;
        this.components = new ArrayList<String>();
        this.isRunning = false;
    }

    public void addComponent(String component) {
        this.components.add(component);
    }

    /**
     * اجرای شبیه‌سازی و برگرداندن گزارش متنی.
     * (در اندروید System.out دیده نمی‌شود، پس گزارش برگردانده می‌شود تا در UI نمایش داده شود.)
     */
    public String startSimulation() {
        StringBuilder log = new StringBuilder();
        this.isRunning = true;
        log.append("--- شبیه‌ساز ").append(this.name).append(" شروع به اجرا کرد ---\n");

        for (String component : this.components) {
            log.append("  [اجرا] ماژول: ").append(component).append(" در حال شبیه‌سازی...\n");
        }

        this.isRunning = false;
        log.append("--- شبیه‌ساز ").append(this.name).append(" به پایان رسید ---");
        return log.toString();
    }

    public String getId() {
        return this.simulatorId;
    }

    public String getName() {
        return this.name;
    }

    public List<String> getComponents() {
        return new ArrayList<String>(this.components);
    }

    public boolean isRunning() {
        return this.isRunning;
    }
}
