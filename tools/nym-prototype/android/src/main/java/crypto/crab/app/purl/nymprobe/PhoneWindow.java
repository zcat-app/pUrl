package crypto.crab.app.purl.nymprobe;

/** Policy for one measured interval. Unsupported/charging/truncated data never becomes zero cost. */
final class PhoneWindow {
    private final long began,tx,rx,charge;
    private final long duration,byteCap;
    private long lastTime,lastTx,lastRx,lastCharge;
    private boolean invalidTraffic,invalidBattery;
    PhoneWindow(long at,long tx,long rx,long charge,boolean unplugged,long duration,long byteCap) {
        if(duration<1000 || duration>600000 || byteCap<1)throw new IllegalArgumentException("Finite measurement bounds required");
        this.began=at;this.tx=tx;this.rx=rx;this.charge=charge;this.duration=duration;this.byteCap=byteCap;
        lastTime=at;lastTx=tx;lastRx=rx;lastCharge=charge;invalidTraffic=tx<0||rx<0;invalidBattery=!unplugged||charge<=0;
    }
    synchronized boolean sample(long at,long tx,long rx,long charge,boolean unplugged) {
        if(at<lastTime || tx<lastTx || rx<lastRx || tx<0 || rx<0)invalidTraffic=true;
        if(!unplugged || charge<=0 || charge>lastCharge)invalidBattery=true;
        lastTime=at;lastTx=tx;lastRx=rx;lastCharge=charge;
        return invalidTraffic || at-began>=duration || (!invalidTraffic && (tx-this.tx)+(rx-this.rx)>=byteCap);
    }
    synchronized boolean trafficValid() { return !invalidTraffic; }
    synchronized boolean durationComplete() { return lastTime-began>=duration; }
    synchronized boolean batteryComparable() { return !invalidBattery && !invalidTraffic && durationComplete(); }
    synchronized long bytes() { if(invalidTraffic)throw new IllegalStateException("Unknown traffic"); return (lastTx-tx)+(lastRx-rx); }
}
