package crypto.crab.app.purl.model;

import java.util.concurrent.atomic.AtomicInteger;

/** Only the original IncomingIntent's phase; owns no resource, budget, session or retirement authority. */
final class OwnedIncomingRouteAdmission {
    private static final int RESERVED=0,CAPTURED=1,DISPATCHED=2,FENCED=3;
    private final long control,worker,operation,generation;
    private final AtomicInteger phase=new AtomicInteger(RESERVED);
    OwnedIncomingRouteAdmission(long control,long worker,long operation,long generation) {
        if(control<=0 || worker<=0 || operation<=0 || generation<=0)throw new IllegalArgumentException("Original route identity required");
        this.control=control;this.worker=worker;this.operation=operation;this.generation=generation;
    }
    boolean capture(long control,long worker,long operation,long generation) {return enter(RESERVED,CAPTURED,control,worker,operation,generation);}
    boolean complete(long control,long worker,long operation,long generation) {return enter(CAPTURED,DISPATCHED,control,worker,operation,generation);}
    private boolean enter(int from,int to,long control,long worker,long operation,long generation) {
        if(this.control!=control || this.worker!=worker || this.operation!=operation || this.generation!=generation
                || !phase.compareAndSet(from,to)){fence();return false;}
        return phase.get()==to;
    }
    void fence(){phase.set(FENCED);} // Never waits for a worker/monitor or permits replacement/refund.
    boolean live(){return phase.get()!=FENCED;}
    boolean captured(){return phase.get()==CAPTURED;}
    boolean dispatched(){return phase.get()==DISPATCHED;}
}
