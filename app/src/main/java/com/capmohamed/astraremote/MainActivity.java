package com.capmohamed.astraremote;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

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
        private BluetoothSocket btSocket;
        private OutputStream btOut;
        private static final UUID SPP_UUID =
                UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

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

        @JavascriptInterface
        public void sendBT(String payload) {
            new Thread(() -> {
                try {
                    if (btSocket == null || !btSocket.isConnected()) {
                        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                        if (adapter == null || !adapter.isEnabled()) {
                            runOnUiThread(() -> Toast.makeText(MainActivity.this,
                                    "شغّل البلوتوث أولاً", Toast.LENGTH_SHORT).show());
                            return;
                        }
                        BluetoothDevice targetDevice = null;
                        for (BluetoothDevice dev : adapter.getBondedDevices()) {
                            if ("AstraRemote_ESP32".equals(dev.getName())) {
                                targetDevice = dev;
                                break;
                            }
                        }
                        if (targetDevice == null) {
                            runOnUiThread(() -> Toast.makeText(MainActivity.this,
                                    "اعمل Pair مع AstraRemote_ESP32 أولاً", Toast.LENGTH_SHORT).show());
                            return;
                        }
                        btSocket = targetDevice.createRfcommSocketToServiceRecord(SPP_UUID);
                        adapter.cancelDiscovery();
                        btSocket.connect();
                        btOut = btSocket.getOutputStream();
                    }
                    String msg = payload.endsWith("\n") ? payload : (payload + "\n");
                    btOut.write(msg.getBytes(StandardCharsets.UTF_8));
                    btOut.flush();
                } catch (Exception e) {
                    try {
                        if (btSocket != null) btSocket.close();
                    } catch (Exception ignored) {
                    }
                    btSocket = null;
                    btOut = null;
                    runOnUiThread(() -> Toast.makeText(MainActivity.this,
                            "فشل إرسال البلوتوث: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                }
            }).start();
        }
    }

    private int[] buildNecPattern(int address, int command) {
        int[] pulses = new int[67];
        int idx = 0;

        // Leader pulse (9ms ON, 4.5ms OFF)
        pulses[idx++] = 9000;
        pulses[idx++] = 4500;

        // Standard NEC LSB-first bit order
        int[] bytes = new int[]{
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
