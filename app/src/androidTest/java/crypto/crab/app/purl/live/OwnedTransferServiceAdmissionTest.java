package crypto.crab.app.purl.live;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import org.junit.Test;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** Real bound private component: main-process callers cannot become storage/consumer authority. */
public final class OwnedTransferServiceAdmissionTest {
    @Test public void actualPrivateServiceRefusesMainCallerAndPreparationBeforeRegistration() throws Exception {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 28); // Private identity refuses below28.
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var connected=new CountDownLatch(1); final IBinder[] remote={null};
        final var connection=new ServiceConnection() {
            public void onServiceConnected(ComponentName name,IBinder service) {
                assertEquals(new ComponentName(context,OwnedTransferService.class),name); remote[0]=service; connected.countDown();
            }
            public void onServiceDisconnected(ComponentName name) { }
        };
        boolean bound=false;
        try(final var storage=new OwnedLibraryClient(context)) {
            assertTrue("Actual original storage service is live",storage.isAlive());
            bound=context.bindService(new Intent(context,OwnedTransferService.class),connection,Context.BIND_AUTO_CREATE);
            assertTrue(bound); assertTrue(connected.await(10,TimeUnit.SECONDS)); assertNotNull(remote[0]);
            final var calls=new AtomicInteger();
            final var witness=new Binder() {
                @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) {
                    calls.incrementAndGet(); return false;
                }
            };
            final var boot=UUID.fromString(new String(Files.readAllBytes(new File("/proc/sys/kernel/random/boot_id").toPath()),StandardCharsets.US_ASCII).trim());
            final var job=new OwnedTransferService.Job(UUID.randomUUID(),boot,1,2,3,4,1,new byte[32]);
            final var data=Parcel.obtain(); final var reply=Parcel.obtain();
            try {
                data.writeInt(OwnedTransferService.MAGIC); OwnedServiceIdentity.Challenge.fresh(job).write(data); data.writeStrongBinder(witness);
                assertFalse(remote[0].transact(OwnedTransferService.IDENTIFY,data,reply,0)); assertEquals(0,calls.get());
                data.setDataSize(0); data.setDataPosition(0); reply.setDataSize(0); reply.setDataPosition(0);
                data.writeInt(OwnedTransferService.MAGIC);
                assertFalse(remote[0].transact(OwnedTransferService.PREPARE,data,reply,0));
                data.setDataSize(0);data.setDataPosition(0);reply.setDataSize(0);reply.setDataPosition(0);
                data.writeInt(OwnedTransferService.MAGIC);
                assertFalse(remote[0].transact(OwnedTransferService.WORKSPACE,data,reply,0)); // Reverse witness has no incoming grant.
                data.setDataPosition(0);reply.setDataSize(0);reply.setDataPosition(0);
                assertFalse(remote[0].transact(OwnedTransferService.CANCEL,data,reply,0)); // No registered parent job.
                data.setDataPosition(0);reply.setDataSize(0);reply.setDataPosition(0);
                assertFalse(remote[0].transact(OwnedTransferService.OBSERVE,data,reply,0));
                data.setDataSize(0);data.setDataPosition(0);reply.setDataSize(0);reply.setDataPosition(0);
                data.writeInt(OwnedTransferService.MAGIC);
                OwnedServiceIdentity.Challenge.fresh(OwnedTransferService.Job.incoming(UUID.randomUUID(),boot,1,2,3)).write(data);
                data.writeStrongBinder(witness);
                assertFalse(remote[0].transact(OwnedTransferService.RECEIVE_IDENTIFY,data,reply,0));assertEquals(0,calls.get());
                data.setDataSize(0);data.setDataPosition(0);reply.setDataSize(0);reply.setDataPosition(0);
                data.writeInt(OwnedTransferService.MAGIC);
                assertFalse(remote[0].transact(OwnedTransferService.PREPARE_RECEIVE,data,reply,0));
            } finally { data.recycle(); reply.recycle(); }
        } finally { if(bound) context.unbindService(connection); }
    }
    @Test public void fixedIncomingIdentityCannotBecomeOutgoingOrCarryPayloadFacts() throws Exception {
        final var job=UUID.randomUUID();final var boot=UUID.randomUUID();
        final var incoming=OwnedTransferService.Job.incoming(job,boot,1,2,3);
        final var parcel=Parcel.obtain();
        try {
            incoming.write(parcel);assertEquals(108,parcel.dataSize());parcel.setDataPosition(0);
            final var decoded=OwnedTransferService.Job.readReceive(parcel);
            assertTrue(decoded.incoming);assertTrue(incoming.same(decoded));assertEquals(0,parcel.dataAvail());
            assertEquals(0,decoded.source);assertEquals(0,decoded.length);assertArrayEquals(new byte[32],decoded.digest());
            parcel.setDataPosition(0);assertThrows(java.io.IOException.class,()->OwnedTransferService.Job.read(parcel));
            final var outgoing=new OwnedTransferService.Job(job,boot,1,2,3,4,1,new byte[32]);
            parcel.setDataSize(0);parcel.setDataPosition(0);outgoing.write(parcel);parcel.setDataPosition(0);
            assertThrows(java.io.IOException.class,()->OwnedTransferService.Job.readReceive(parcel));
            assertFalse(incoming.same(outgoing));
            for(final int offset:new int[]{32,40,48,56,64,76}) {
                parcel.setDataSize(0);parcel.setDataPosition(0);incoming.write(parcel);parcel.setDataPosition(offset);
                if(offset==76)parcel.writeInt(1);else parcel.writeLong(offset<=48?0:1);
                parcel.setDataPosition(0);assertThrows(java.io.IOException.class,()->OwnedTransferService.Job.readReceive(parcel));
            }
            assertThrows(java.io.IOException.class,()->OwnedTransferService.Job.incoming(job,boot,0,2,3));
            assertThrows(java.io.IOException.class,()->new OwnedTransferService.Job(job,boot,1,2,3,0,0,new byte[32]));
            final var challenge=OwnedServiceIdentity.Challenge.fresh(incoming);
            final var birth=new OwnedServiceIdentity.Birth(123,10001,456,boot,UUID.randomUUID());
            parcel.setDataSize(0);parcel.setDataPosition(0);
            challenge.write(parcel);birth.write(parcel);
            assertEquals(OwnedServiceIdentity.CHALLENGE_BYTES+OwnedServiceIdentity.BIRTH_BYTES,parcel.dataSize());
            parcel.setDataPosition(0);
            assertTrue(challenge.matches(OwnedServiceIdentity.Challenge.read(parcel)));
            assertEquals(birth,OwnedServiceIdentity.Birth.read(parcel));assertEquals(0,parcel.dataAvail());
            parcel.setDataPosition(0);parcel.writeInt(2);parcel.setDataPosition(0);
            assertThrows(java.io.IOException.class,()->OwnedServiceIdentity.Challenge.read(parcel));
        } finally {parcel.recycle();}
    }
}
