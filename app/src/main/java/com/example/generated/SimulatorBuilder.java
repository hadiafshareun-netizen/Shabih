package com.example.generated;

import java.util.ArrayList;
import java.util.List;

/**
 * کلاس مسئول ساخت و پیکربندی شبیه‌سازها (Simulator Builder).
 * این کلاس منطق ساخت و تعریف ماژول‌ها را مدیریت می‌کند.
 */
public class SimulatorBuilder {
    private final List<Simulator> builtSimulators;

    public SimulatorBuilder() {
        this.builtSimulators = new ArrayList<Simulator>();
    }

    /**
     * ساخت یک شبیه‌ساز جدید با پارامترهای مشخص.
     * @param id شناسه یکتا
     * @param name نام شبیه‌ساز
     * @return شیء شبیه‌ساز ساخته‌شده
     */
    public Simulator buildNewSimulator(String id, String name) {
        // اعتبارسنجی ورودی
        if (id == null || name == null || id.trim().isEmpty() || name.trim().isEmpty()) {
            throw new IllegalArgumentException("شناسه و نام باید غیر خالی باشند.");
        }

        Simulator newSim = new Simulator(id, name);

        // پیکربندی ماژول‌های پیش‌فرض
        newSim.addComponent("UI_Layer");

        if (name.contains("Complex")) {
            newSim.addComponent("BusinessLogic");
            newSim.addComponent("VirtualDatabase_DB");
        } else {
            newSim.addComponent("Simple_Logic");
        }

        this.builtSimulators.add(newSim);
        return newSim;
    }

    public List<Simulator> getBuiltSimulators() {
        return new ArrayList<Simulator>(this.builtSimulators);
    }
}
