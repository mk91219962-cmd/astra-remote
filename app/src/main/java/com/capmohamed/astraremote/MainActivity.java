package com.capmohamed.astraremote;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private ConsumerIrManager irManager;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        irManager = (ConsumerIrManager) getSystemService(Context.CONSUMER_IR_SERVICE);

        WebView webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);

        webView.addJavascriptInterface(new IRBridge(), "AndroidIR");
        webView.loadUrl("file:///android_asset/index.html");

        setContentView(webView);
    }

    public class IRBridge {
        @JavascriptInterface
        public void sendNEC(String addressHex, String commandHex) {
            if (irManager == null || !irManager.hasIrEmitter()) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "الجهاز لا يدعم IR", Toast.LENGTH_SHORT).show());
                return;
            }

            try {
                int addr = Integer.parseInt(addressHex.replace("0x", ""), 16);
                int cmd = Integer.parseInt(commandHex.replace("0x", ""), 16);
                int[] pattern = buildNecPattern(addr, cmd);
                irManager.transmit(38000, pattern);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private int[] buildNecPattern(int address, int command) {
        int[] pulses = new int[67];
        int idx = 0;

        // Leader pulse (9ms ON, 4.5ms OFF)
        pulses[idx++] = 9000;
        pulses[idx++] = 4500;

        // Standard NEC LSB-first bit order
        int[] bytes = new int[] {
            (address >> 8) & 0xFF,
            address & 0xFF,
            command & 0xFF,
            (~command) & 0xFF
        };

        for (int b : bytes) {
            for (int bit = 0; bit < 8; bit++) {
                pulses[idx++] = 560;
                pulses[idx++] = (((b >> bit) & 1) == 1) ? 1690 : 560;
            }
        }

        // Stop bit
        pulses[idx] = 560;
        return pulses;
    }
}
