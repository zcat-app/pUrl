package crypto.crab.app.purl.i2p;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Process;

import java.util.ArrayList;
import java.util.List;

/** Pure ActivityManager process-list verification; never reads cross-process /proc/<other_pid>. */
final class I2pPeerProcess {
    record Entry(int pid, int uid, String processName) { }

    enum WorkerPresence { ABSENT, PRESENT, UNKNOWN }
    enum PidRole { ABSENT, SAME_ROLE, OTHER_ROLE, UNKNOWN }

    private I2pPeerProcess() { }

    static List<Entry> running(Context context) {
        if (context == null) return null;
        final var manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null) return null;
        final var processes = manager.getRunningAppProcesses();
        if (processes == null) return null;
        final var entries = new ArrayList<Entry>(processes.size());
        for (final var process : processes) {
            if (process != null) entries.add(new Entry(process.pid, process.uid, process.processName));
        }
        return entries;
    }

    static boolean matchesPeer(Context context, String selfProcessName, int peerPid, String peerProcessName) {
        return matchesPeer(running(context), Process.myPid(), Process.myUid(), selfProcessName, peerPid, peerProcessName);
    }

    static boolean matchesPeer(List<Entry> entries, int selfPid, int uid, String selfProcessName,
                               int peerPid, String peerProcessName) {
        if (entries == null || selfPid <= 0 || peerPid <= 0 || peerPid == selfPid || uid < 0
                || selfProcessName == null || selfProcessName.isEmpty()
                || peerProcessName == null || peerProcessName.isEmpty()
                || selfProcessName.equals(peerProcessName)) return false;
        boolean sawSelf = false;
        int matchedPeer = 0;
        for (final var entry : entries) {
            if (entry == null) continue;
            if (entry.pid == selfPid) {
                if (entry.uid != uid || !selfProcessName.equals(entry.processName)) return false;
                sawSelf = true;
            }
            if (entry.pid == peerPid) {
                if (entry.uid != uid || !peerProcessName.equals(entry.processName)) return false;
                matchedPeer++;
            }
        }
        return sawSelf && matchedPeer == 1;
    }

    static WorkerPresence workerPresence(Context context, String selfProcessName, String workerProcessName) {
        return workerPresence(running(context), Process.myPid(), Process.myUid(), selfProcessName, workerProcessName);
    }

    /** Positive absence requires a non-null list containing our own live process and zero matching workers. */
    static WorkerPresence workerPresence(List<Entry> entries, int selfPid, int uid,
                                         String selfProcessName, String workerProcessName) {
        if (entries == null || selfPid <= 0 || uid < 0
                || selfProcessName == null || selfProcessName.isEmpty()
                || workerProcessName == null || workerProcessName.isEmpty()
                || selfProcessName.equals(workerProcessName)) return WorkerPresence.UNKNOWN;
        boolean sawSelf = false;
        boolean sawWorker = false;
        for (final var entry : entries) {
            if (entry == null) continue;
            if (entry.pid == selfPid) {
                if (entry.uid != uid || !selfProcessName.equals(entry.processName)) return WorkerPresence.UNKNOWN;
                sawSelf = true;
            }
            if (entry.uid == uid && workerProcessName.equals(entry.processName)) {
                sawWorker = true;
            }
        }
        if (!sawSelf) return WorkerPresence.UNKNOWN;
        return sawWorker ? WorkerPresence.PRESENT : WorkerPresence.ABSENT;
    }

    static PidRole classifyPid(Context context, String selfProcessName, int pid, String roleProcessName) {
        return classifyPid(running(context), Process.myPid(), Process.myUid(), selfProcessName, pid, roleProcessName);
    }

    /** Classifies a same-UID live PID using a sanity-checked AMS snapshot. */
    static PidRole classifyPid(List<Entry> entries, int selfPid, int uid, String selfProcessName,
                               int pid, String roleProcessName) {
        if (entries == null || selfPid <= 0 || pid <= 0 || uid < 0
                || selfProcessName == null || selfProcessName.isEmpty()
                || roleProcessName == null || roleProcessName.isEmpty()) return PidRole.UNKNOWN;
        boolean sawSelf = false;
        PidRole found = PidRole.ABSENT;
        for (final var entry : entries) {
            if (entry == null) continue;
            if (entry.pid == selfPid) {
                if (entry.uid != uid || !selfProcessName.equals(entry.processName)) return PidRole.UNKNOWN;
                sawSelf = true;
            }
            if (entry.pid == pid) {
                if (entry.uid != uid || entry.processName == null || entry.processName.isEmpty())
                    return PidRole.UNKNOWN;
                final PidRole next = roleProcessName.equals(entry.processName) ? PidRole.SAME_ROLE : PidRole.OTHER_ROLE;
                if (found != PidRole.ABSENT && found != next) return PidRole.UNKNOWN;
                found = next;
            }
        }
        return sawSelf ? found : PidRole.UNKNOWN;
    }
}
