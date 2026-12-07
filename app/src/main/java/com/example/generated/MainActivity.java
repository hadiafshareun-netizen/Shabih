package com.example.generated;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * فعالیت اصلی برنامه برای نمایش شبیه‌سازی‌ها.
 */
public class MainActivity extends Activity {

    private SimulatorBuilder simulatorBuilder;
    private TextView statusTextView;
    private Button runButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ساخت رابط کاربری به‌صورت کد
        statusTextView = new TextView(this);
        statusTextView.setText("آماده برای شبیه‌سازی...");
        statusTextView.setTextSize(16);

        runButton = new Button(this);
        runButton.setText("شروع شبیه‌سازی");

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 32, 32, 32);
        layout.addView(statusTextView);
        layout.addView(runButton);

        setContentView(layout);

        // مقداردهی اولیه
        simulatorBuilder = new SimulatorBuilder();

        // تنظیم Listener برای دکمه
        runButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    // ساخت شبیه‌ساز پیچیده
                    Simulator complexSim =
                            simulatorBuilder.buildNewSimulator("SIM001", "Complex_System");

                    // اجرای شبیه‌ساز و نمایش گزارش
                    String report = complexSim.startSimulation();
                    statusTextView.setText(report + "\n\nشبیه‌ساز "
                            + complexSim.getName() + " با موفقیت اجرا شد.");

                } catch (IllegalArgumentException e) {
                    Toast.makeText(MainActivity.this,
                            "خطا: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        });
    }
}
