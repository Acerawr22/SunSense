
package com.example.sunsense.bluetooth;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class SunSenseConnection {

    private static final UUID SERVICE_UUID =
            UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E");

    private static final UUID TX_UUID =
            UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E");

    private static final UUID RX_UUID =
            UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E");

    private static final UUID CCCD_UUID =
            UUID.fromString("00002902-0000-1000-8000-00805F9B34FB");

    private static final long TIME_SYNC_INTERVAL =
            15L * 60L * 1000L;

    private final Context context;

    private BluetoothGatt bluetoothGatt;
    private BluetoothGattCharacteristic rxCharacteristic;
    private ConnectionListener listener;

    private boolean serviceDiscoveryStarted = false;
    private boolean connected = false;

    private final Handler timeSyncHandler =
            new Handler(Looper.getMainLooper());

    public interface ConnectionListener {
        void onConnected();
        void onDisconnected();
        void onDataReceived(String data);
        void onError(String message);
    }

    public SunSenseConnection(Context context) {
        this.context = context.getApplicationContext();
    }

    private final Runnable timeSyncRunnable = new Runnable() {
        @Override
        public void run() {
            if (!connected || bluetoothGatt == null ||
                    rxCharacteristic == null) {
                return;
            }

            sendCurrentTime();

            timeSyncHandler.postDelayed(
                    this,
                    TIME_SYNC_INTERVAL
            );
        }
    };

    @SuppressLint("MissingPermission")
    public void connect(
            BluetoothDevice device,
            ConnectionListener listener
    ) {
        this.listener = listener;
        serviceDiscoveryStarted = false;
        connected = false;

        stopTimeSynchronization();

        if (Build.VERSION.SDK_INT >= 31 &&
                context.checkSelfPermission(
                        Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED) {
            listener.onError("Bluetooth permission missing.");
            return;
        }

        try {
            bluetoothGatt = device.connectGatt(
                    context,
                    false,
                    gattCallback,
                    BluetoothDevice.TRANSPORT_LE
            );
        } catch (SecurityException e) {
            listener.onError(
                    "Bluetooth connection permission denied."
            );
        }
    }

    private final BluetoothGattCallback gattCallback =
            new BluetoothGattCallback() {

                @SuppressLint("MissingPermission")
                @Override
                public void onConnectionStateChange(
                        BluetoothGatt gatt,
                        int status,
                        int newState
                ) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        if (listener != null) {
                            listener.onError(
                                    "Connection failed: " + status
                            );
                        }

                        closeGatt();
                        return;
                    }

                    if (newState == BluetoothProfile.STATE_CONNECTED) {

                        if (Build.VERSION.SDK_INT >=
                                Build.VERSION_CODES.LOLLIPOP) {

                            boolean requested = gatt.requestMtu(185);

                            if (!requested) {
                                discoverServices(gatt);
                            }

                        } else {
                            discoverServices(gatt);
                        }

                    } else if (newState ==
                            BluetoothProfile.STATE_DISCONNECTED) {

                        connected = false;
                        stopTimeSynchronization();

                        if (listener != null) {
                            listener.onDisconnected();
                        }

                        closeGatt();
                    }
                }

                @SuppressLint("MissingPermission")
                @Override
                public void onMtuChanged(
                        BluetoothGatt gatt,
                        int mtu,
                        int status
                ) {
                    discoverServices(gatt);
                }

                @SuppressLint("MissingPermission")
                private void discoverServices(BluetoothGatt gatt) {
                    if (serviceDiscoveryStarted) return;

                    serviceDiscoveryStarted = true;

                    try {
                        boolean started = gatt.discoverServices();

                        if (!started && listener != null) {
                            listener.onError(
                                    "Could not start BLE service discovery."
                            );
                        }

                    } catch (SecurityException e) {
                        if (listener != null) {
                            listener.onError(
                                    "Bluetooth permission denied."
                            );
                        }
                    }
                }

                @Override
                public void onServicesDiscovered(
                        BluetoothGatt gatt,
                        int status
                ) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        if (listener != null) {
                            listener.onError(
                                    "Unable to discover BLE services."
                            );
                        }
                        return;
                    }

                    android.bluetooth.BluetoothGattService service =
                            gatt.getService(SERVICE_UUID);

                    if (service == null) {
                        if (listener != null) {
                            listener.onError(
                                    "SunSense service not found."
                            );
                        }
                        return;
                    }

                    BluetoothGattCharacteristic tx =
                            service.getCharacteristic(TX_UUID);

                    rxCharacteristic =
                            service.getCharacteristic(RX_UUID);

                    if (tx == null || rxCharacteristic == null) {
                        if (listener != null) {
                            listener.onError(
                                    "BLE characteristics missing."
                            );
                        }
                        return;
                    }

                    enableNotifications(gatt, tx);
                }

                @SuppressLint("MissingPermission")
                @Override
                public void onDescriptorWrite(
                        BluetoothGatt gatt,
                        BluetoothGattDescriptor descriptor,
                        int status
                ) {
                    if (!CCCD_UUID.equals(descriptor.getUuid())) {
                        return;
                    }

                    if (status == BluetoothGatt.GATT_SUCCESS) {

                        connected = true;

                        // Send the initial phone timestamp.
                        sendCurrentTime();

                        // Continue syncing every 15 minutes.
                        startTimeSynchronization();

                        if (listener != null) {
                            listener.onConnected();
                        }

                    } else {
                        if (listener != null) {
                            listener.onError(
                                    "Unable to enable notifications."
                            );
                        }
                    }
                }

                @Override
                public void onCharacteristicChanged(
                        BluetoothGatt gatt,
                        BluetoothGattCharacteristic characteristic
                ) {
                    if (TX_UUID.equals(characteristic.getUuid())) {
                        byte[] value = characteristic.getValue();
                        handleNotification(value);
                    }
                }

                @Override
                public void onCharacteristicChanged(
                        BluetoothGatt gatt,
                        BluetoothGattCharacteristic characteristic,
                        byte[] value
                ) {
                    if (TX_UUID.equals(characteristic.getUuid())) {
                        handleNotification(value);
                    }
                }
            };

    private void handleNotification(byte[] value) {
        if (listener != null && value != null) {
            String data = new String(
                    value,
                    StandardCharsets.UTF_8
            );

            listener.onDataReceived(data);
        }
    }

    @SuppressLint("MissingPermission")
    private void enableNotifications(
            BluetoothGatt gatt,
            BluetoothGattCharacteristic tx
    ) {
        try {
            boolean enabled =
                    gatt.setCharacteristicNotification(tx, true);

            if (!enabled) {
                if (listener != null) {
                    listener.onError(
                            "Could not activate BLE notifications."
                    );
                }
                return;
            }

            BluetoothGattDescriptor descriptor =
                    tx.getDescriptor(CCCD_UUID);

            if (descriptor == null) {
                if (listener != null) {
                    listener.onError(
                            "Notification descriptor not found."
                    );
                }
                return;
            }

            if (Build.VERSION.SDK_INT >= 33) {

                int result = gatt.writeDescriptor(
                        descriptor,
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                );

                if (result != BluetoothStatusCodes.SUCCESS) {
                    if (listener != null) {
                        listener.onError(
                                "Unable to enable notifications."
                        );
                    }
                }

            } else {

                descriptor.setValue(
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                );

                boolean started = gatt.writeDescriptor(descriptor);

                if (!started && listener != null) {
                    listener.onError(
                            "Unable to start notification setup."
                    );
                }
            }

        } catch (SecurityException e) {
            if (listener != null) {
                listener.onError(
                        "Bluetooth permission denied."
                );
            }
        }
    }

    private void startTimeSynchronization() {
        stopTimeSynchronization();

        timeSyncHandler.postDelayed(
                timeSyncRunnable,
                TIME_SYNC_INTERVAL
        );
    }

    private void stopTimeSynchronization() {
        timeSyncHandler.removeCallbacks(timeSyncRunnable);
    }

    private void sendCurrentTime() {
        long unixTimestamp =
                System.currentTimeMillis() / 1000L;

        sendCommand("TIME=" + unixTimestamp);
    }

    @SuppressLint("MissingPermission")
    public void sendCommand(String command) {
        if (bluetoothGatt == null ||
                rxCharacteristic == null ||
                !connected) {

            if (listener != null) {
                listener.onError("SunSense is not connected.");
            }
            return;
        }

        try {
            byte[] data = command.getBytes(
                    StandardCharsets.UTF_8
            );

            if (Build.VERSION.SDK_INT >= 33) {

                int result = bluetoothGatt.writeCharacteristic(
                        rxCharacteristic,
                        data,
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                );

                if (result != BluetoothStatusCodes.SUCCESS &&
                        listener != null) {
                    listener.onError(
                            "Unable to send command."
                    );
                }

            } else {

                rxCharacteristic.setWriteType(
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                );

                rxCharacteristic.setValue(data);

                boolean started =
                        bluetoothGatt.writeCharacteristic(
                                rxCharacteristic
                        );

                if (!started && listener != null) {
                    listener.onError(
                            "Unable to start BLE command write."
                    );
                }
            }

        } catch (SecurityException e) {
            if (listener != null) {
                listener.onError(
                        "Bluetooth permission denied."
                );
            }
        }
    }

    @SuppressLint("MissingPermission")
    public void disconnect() {
        connected = false;
        stopTimeSynchronization();

        if (bluetoothGatt != null) {
            bluetoothGatt.disconnect();
        }
    }

    @SuppressLint("MissingPermission")
    private void closeGatt() {
        connected = false;
        stopTimeSynchronization();

        if (bluetoothGatt != null) {
            bluetoothGatt.close();
            bluetoothGatt = null;
            rxCharacteristic = null;
        }

        serviceDiscoveryStarted = false;
    }
}
