package com.netguard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;

/** Restores blocking after a reboot (only if the VPN permission was already granted). */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (BlockStore.get(context).isEmpty()) return;
        if (VpnService.prepare(context) != null) return; // permission not granted: do nothing
        context.startService(new Intent(context, NetGuardVpnService.class));
    }
}
