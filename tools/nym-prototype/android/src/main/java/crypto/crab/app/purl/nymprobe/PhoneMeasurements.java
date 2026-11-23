package crypto.crab.app.purl.nymprobe;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.os.BatteryManager;
import android.os.SystemClock;
import org.json.JSONObject;

/** Own-UID counters and ordinary battery APIs; no files, other UIDs or package discovery. */
final class PhoneMeasurements {
    static JSONObject network(Context context) throws Exception {
        var cm=context.getSystemService(ConnectivityManager.class);var network=cm.getActiveNetwork();
        var caps=network==null?null:cm.getNetworkCapabilities(network);
        return new JSONObject().put("atMs",SystemClock.elapsedRealtime()).put("present",network!=null)
                .put("network",network==null?"":network.toString()).put("wifi",caps!=null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                .put("vpn",caps!=null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
                .put("validated",caps!=null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
    }
    static JSONObject sample(Context context) throws Exception {
        BatteryManager battery=context.getSystemService(BatteryManager.class);
        Intent state=context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int charge=battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        int current=battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        int plugged=state==null?-1:state.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1);
        int status=state==null?-1:state.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
        JSONObject result=new JSONObject().put("atMs",SystemClock.elapsedRealtime())
                .put("uid",android.os.Process.myUid()).put("txBytes",TrafficStats.getUidTxBytes(android.os.Process.myUid()))
                .put("rxBytes",TrafficStats.getUidRxBytes(android.os.Process.myUid())).put("plugged",plugged).put("batteryStatus",status)
                .put("charging",battery.isCharging()).put("level",state==null?-1:state.getIntExtra(BatteryManager.EXTRA_LEVEL,-1));
        result.put("chargeMicroAh",charge==Integer.MIN_VALUE||charge<=0?JSONObject.NULL:charge);
        // A full/unknown gauge can plateau while real discharge continues. Never call that zero cost.
        int level=result.getInt("level");
        result.put("batteryUsable",plugged==0 && !battery.isCharging() && level>=0 && level<100
                && charge!=Integer.MIN_VALUE && charge>0);
        result.put("currentMicroA",current==Integer.MIN_VALUE?JSONObject.NULL:current);
        long energy=battery.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER);
        result.put("energyNanoWh",energy==Long.MIN_VALUE?JSONObject.NULL:energy);
        return result;
    }
    private PhoneMeasurements() {}
}
