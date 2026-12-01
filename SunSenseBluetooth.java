
package com.example.sunsense.bluetooth;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

public class SunSenseBluetooth {

    private final Activity activity;
    private BluetoothAdapter adapter;
    private BluetoothLeScanner scanner;
    private ScanCallback callback;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean scanning = false;
    private ScanListener listener;

    public interface ScanListener {
        void onDeviceFound(BluetoothDevice device);
        void onScanFinished();
        void onError(String message);
    }

    public SunSenseBluetooth(Activity activity) {
        this.activity = activity;

        BluetoothManager manager =
                (BluetoothManager) activity.getSystemService(
                        Context.BLUETOOTH_SERVICE);

        if (manager != null) {
            adapter = manager.getAdapter();
        }
    }

    public void startScan(ScanListener listener) {
        this.listener = listener;

        if (adapter == null) {
            listener.onError("Bluetooth is not supported.");
            return;
        }

        if (Build.VERSION.SDK_INT >= 31 &&
                activity.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                        != PackageManager.PERMISSION_GRANTED) {
            listener.onError("Bluetooth scan permission is missing.");
            return;
        }

        if (!adapter.isEnabled()) {
            listener.onError("Please turn on Bluetooth.");
            return;
        }

        scanner = adapter.getBluetoothLeScanner();

        if (scanner == null) {
            listener.onError("Bluetooth scanner unavailable.");
            return;
        }

        stopScan();

        callback = new ScanCallback() {
            @Override
            public void onScanResult(int type, ScanResult result) {
                String name = null;

                if (result.getScanRecord() != null) {
                    name = result.getScanRecord().getDeviceName();
                }

                if ("SunSense".equals(name)) {
                    BluetoothDevice device = result.getDevice();
                    stopScan();
                    listener.onDeviceFound(device);
                }
            }

            @Override
            public void onScanFailed(int errorCode) {
                scanning = false;
                listener.onError("Scan failed: " + errorCode);
            }
        };

        try {
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build();

            scanner.startScan(null, settings, callback);
            scanning = true;

            handler.postDelayed(() -> {
                if (scanning) {
                    stopScan();
                    listener.onScanFinished();
                }
            }, 15000);

        } catch (SecurityException e) {
            listener.onError("Bluetooth permission denied.");
        }
    }

    public void stopScan() {
        handler.removeCallbacksAndMessages(null);

        if (scanning && scanner != null && callback != null) {
            try {
                scanner.stopScan(callback);
            } catch (SecurityException ignored) {
            }
        }

        scanning = false;
    }
}
