package dev.ben.island;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.PhoneStateListener;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

/** A fixed-size, transparent status glyph. Only the owner positions the window. */
@SuppressWarnings("deprecation") // One signal listener works on Android 10 and newer.
public final class IndicatorView extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int foreground = Color.WHITE;
    private boolean showPercent;
    private int battery = -1;
    private boolean charging;
    private String number = "–";
    private int wifi;
    private int mobile;
    private boolean receiverRegistered;
    private ConnectivityManager networkManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private TelephonyManager phone;
    private PhoneStateListener phoneListener;
    private int dataSim = SubscriptionManager.INVALID_SUBSCRIPTION_ID;

    public IndicatorView(Context context) {
        super(context);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setTextAlign(Paint.Align.CENTER);
        ink.setTypeface(Typeface.DEFAULT_BOLD);
        ink.setFontFeatureSettings("tnum");
    }

    public void configure(int foregroundColor, boolean showPercent) {
        foreground = foregroundColor;
        this.showPercent = showPercent;
        invalidate();
    }

    private void refresh() {
        setContentDescription("电量 " + (battery < 0 ? "未知" : number + "%")
                + (charging ? "，充电中" : "")
                + (wifi == 0 ? "，Wi-Fi 未连接" : "，Wi-Fi 信号 " + wifi + "/3")
                + (mobile == 0 ? "，蜂窝信号不可用" : "，蜂窝信号 " + mobile + "/4"));
        invalidate();
    }

    private void batteryChanged(Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0);
        int next = level < 0 || scale <= 0 ? -1 : Math.min(100, Math.round(100f * level / scale));
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean powered = status == BatteryManager.BATTERY_STATUS_CHARGING
                || (status == BatteryManager.BATTERY_STATUS_FULL
                && intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0);
        if (next == battery && powered == charging) return;
        battery = next;
        charging = powered;
        number = battery < 0 ? "–" : Integer.toString(battery);
        refresh();
    }

    private final BroadcastReceiver state = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!receiverRegistered) return;
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) batteryChanged(intent);
            observeDataSim();
        }
    };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        filter.addAction(SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED);
        Context context = getContext();
        Intent sticky = Build.VERSION.SDK_INT >= 33
                ? context.registerReceiver(state, filter, Context.RECEIVER_NOT_EXPORTED)
                : context.registerReceiver(state, filter);
        receiverRegistered = true;
        if (sticky != null && Intent.ACTION_BATTERY_CHANGED.equals(sticky.getAction())) {
            batteryChanged(sticky);
        }
        observeDataSim();
        observeNetworks();
        refresh();
    }

    @Override protected void onDetachedFromWindow() {
        if (receiverRegistered) {
            receiverRegistered = false;
            getContext().unregisterReceiver(state);
        }
        if (networkCallback != null) {
            try {
                networkManager.unregisterNetworkCallback(networkCallback);
            } catch (RuntimeException ignored) {
                // The system may have already dropped the callback.
            }
            networkCallback = null;
        }
        wifi = 0;
        releasePhone();
        super.onDetachedFromWindow();
    }

    private void releasePhone() {
        if (phoneListener != null) {
            try {
                phone.listen(phoneListener, PhoneStateListener.LISTEN_NONE);
            } catch (RuntimeException ignored) {
                // A removed SIM can leave an invalid subscription.
            }
        }
        phoneListener = null;
        phone = null;
        dataSim = SubscriptionManager.INVALID_SUBSCRIPTION_ID;
        mobile = 0;
    }

    private void setSignal(SignalStrength signal) {
        int level = signal == null ? 0 : signal.getLevel();
        if (mobile != level) {
            mobile = level;
            refresh();
        }
    }

    private void observeDataSim() {
        int sim;
        try {
            sim = SubscriptionManager.getDefaultDataSubscriptionId();
        } catch (RuntimeException unavailable) {
            sim = SubscriptionManager.INVALID_SUBSCRIPTION_ID;
        }
        if (sim == dataSim) return;
        releasePhone();
        refresh();
        if (!SubscriptionManager.isValidSubscriptionId(sim)) return;
        dataSim = sim;
        try {
            TelephonyManager modem = getContext().getSystemService(TelephonyManager.class);
            if (modem == null) return;
            phone = modem.createForSubscriptionId(sim);
            PhoneStateListener updates = new PhoneStateListener() {
                @Override public void onSignalStrengthsChanged(SignalStrength signal) {
                    if (this == phoneListener) setSignal(signal);
                }
            };
            phone.listen(updates, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS);
            phoneListener = updates;
        } catch (RuntimeException unavailable) {
            // A tablet or restricted phone may not expose radio levels.
        }
        if (phone != null) {
            try {
                setSignal(phone.getSignalStrength());
            } catch (RuntimeException unavailable) {
                // Keep the zero-level glyph if no reading is permitted.
            }
        }
    }

    private static int wifiLevel(NetworkCapabilities capabilities) {
        int dbm = capabilities.getSignalStrength();
        if (capabilities.getTransportInfo() instanceof WifiInfo) {
            int rssi = ((WifiInfo) capabilities.getTransportInfo()).getRssi();
            if (rssi > -127 && rssi < 0) dbm = rssi;
        }
        // With no RSSI, illuminate just the connection dot.
        if (dbm >= 0 || dbm < -77) return 1;
        return dbm < -65 ? 2 : 3;
    }

    private void observeNetworks() {
        networkManager = getContext().getSystemService(ConnectivityManager.class);
        if (networkManager == null) return;
        // Observe both transports to notice data-SIM switches even when Wi-Fi is active.
        NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .build();
        networkCallback = new ConnectivityManager.NetworkCallback() {
            private final Map<Network, Integer> radios = new HashMap<>();

            @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                if (this != networkCallback) return;
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    radios.put(network, wifiLevel(caps));
                    updateWifi();
                } else {
                    observeDataSim();
                }
            }

            @Override public void onLost(Network network) {
                if (this != networkCallback) return;
                if (radios.remove(network) != null) updateWifi();
                else observeDataSim();
            }

            private void updateWifi() {
                int strongest = 0;
                for (int level : radios.values()) strongest = Math.max(strongest, level);
                if (wifi != strongest) {
                    wifi = strongest;
                    refresh();
                }
            }
        };
        try {
            networkManager.registerNetworkCallback(request, networkCallback,
                    new Handler(Looper.getMainLooper()));
        } catch (RuntimeException unavailable) {
            networkCallback = null;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        // Normalize the geometry, never offset the view as values change.
        float side = Math.min(getWidth(), getHeight());
        if (side <= 0) return;
        canvas.save();
        canvas.translate((getWidth() - side) / 2f, (getHeight() - side) / 2f);
        canvas.scale(side / 100f, side / 100f);
        int quiet = (foreground & 0x00ffffff) | ((Color.alpha(foreground) * 28 / 100) << 24);
        int accent = charging ? 0xff20c879
                : battery >= 0 && battery <= 20 ? 0xfff0474b : foreground;

        final float lo = RingGeometry.CENTER - RingGeometry.RADIUS;
        final float hi = RingGeometry.CENTER + RingGeometry.RADIUS;
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(RingGeometry.STROKE);
        ink.setColor(quiet);
        canvas.drawArc(lo, lo, hi, hi, RingGeometry.START, RingGeometry.SWEEP, false, ink);
        if (battery > 0) {
            ink.setColor(accent);
            canvas.drawArc(lo, lo, hi, hi, RingGeometry.START, RingGeometry.sweep(battery), false, ink);
        }
        ink.setStyle(Paint.Style.FILL);
        int lit = RingGeometry.litDots(mobile);
        for (int i = 0; i < RingGeometry.DOTS; i++) {
            ink.setColor(i < lit ? foreground : quiet);
            canvas.drawCircle(RingGeometry.dotX(i), RingGeometry.dotY(i), RingGeometry.DOT_RADIUS, ink);
        }

        // Reserve the lower interior for the optional battery number.
        float origin = showPercent ? 46f : 64f;
        float spacing = showPercent ? 12f : 15f;
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(showPercent ? 6.2f : 7.5f);
        for (int wave = 2; wave > 0; wave--) {
            float r = spacing * wave;
            ink.setColor(wifi > wave ? foreground : quiet);
            canvas.drawArc(50f - r, origin - r, 50f + r, origin + r,
                    218f, 104f, false, ink);
        }
        ink.setStyle(Paint.Style.FILL);
        ink.setColor(wifi > 0 ? foreground : quiet);
        canvas.drawCircle(50f, origin, showPercent ? 3.9f : 4.9f, ink);

        if (showPercent) {
            ink.setTextSize(29f);
            float measured = ink.measureText(number);
            if (measured > 50f) ink.setTextSize(29f * 50f / measured);
            ink.setColor(foreground);
            canvas.drawText(number, 50f, 75f, ink);
        }
        canvas.restore();
    }
}
