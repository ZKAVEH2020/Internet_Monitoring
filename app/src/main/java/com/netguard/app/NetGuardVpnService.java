package com.netguard.app;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Set;

/**
 * Local "black-hole" VPN. Only the apps the user blocked are routed into this tunnel,
 * and every packet that enters it is read and discarded, so those apps have no internet.
 * All other apps bypass the VPN completely. No traffic ever leaves the phone through us.
 */
public class NetGuardVpnService extends VpnService {
    public static volatile boolean active = false;
    public static volatile int blockedCount = 0;

    private ParcelFileDescriptor tun;
    private Thread drain;
    private volatile boolean running;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        apply();
        return START_STICKY;
    }

    private synchronized void apply() {
        closeTunnel();
        Set<String> blocked = BlockStore.get(this);
        if (blocked.isEmpty()) {
            stopSelf();
            return;
        }
        Builder b = new Builder();
        b.setSession("NetGuard");
        b.addAddress("10.255.255.1", 32);
        b.addAddress("fd00:ffff::1", 128);
        b.addRoute("0.0.0.0", 0);
        b.addRoute("::", 0);
        int n = 0;
        for (String pkg : blocked) {
            try {
                b.addAllowedApplication(pkg);
                n++;
            } catch (PackageManager.NameNotFoundException e) {
                // app was uninstalled: ignore
            }
        }
        if (n == 0) {
            stopSelf();
            return;
        }
        try {
            tun = b.establish();
        } catch (Exception e) {
            tun = null;
        }
        if (tun == null) {
            stopSelf();
            return;
        }
        final FileInputStream in = new FileInputStream(tun.getFileDescriptor());
        running = true;
        active = true;
        blockedCount = n;
        drain = new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] buf = new byte[32767];
                while (running) {
                    try {
                        if (in.read(buf) < 0) break;
                    } catch (IOException e) {
                        break;
                    }
                }
            }
        });
        drain.start();
    }

    private void closeTunnel() {
        running = false;
        active = false;
        blockedCount = 0;
        if (tun != null) {
            try {
                tun.close();
            } catch (IOException e) {
                // ignore
            }
            tun = null;
        }
    }

    @Override
    public void onRevoke() {
        // The user (or another VPN app) took the VPN slot away.
        closeTunnel();
        stopSelf();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        closeTunnel();
        super.onDestroy();
    }
}
