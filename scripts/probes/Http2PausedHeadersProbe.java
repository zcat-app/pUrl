import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import okhttp3.*;

/** Bounded hostile-wire discriminator, not a product implementation or heap benchmark. */
public final class Http2PausedHeadersProbe {
  static final int BLOCKS=32, VALUE_BYTES=1024;
  static final CountDownLatch paused=new CountDownLatch(1), release=new CountDownLatch(1);
  static final AtomicReference<Connection> ownedConnection=new AtomicReference<>();
  static final AtomicReference<Throwable> peerFailure=new AtomicReference<>(), callFailure=new AtomicReference<>();
  static final AtomicInteger sent=new AtomicInteger();
  static final AtomicBoolean eof=new AtomicBoolean();
  static void frame(DataOutputStream out,int type,int flags,int stream,byte[] payload)throws IOException{
    out.writeByte(payload.length>>>16);out.writeByte(payload.length>>>8);out.writeByte(payload.length);
    out.writeByte(type);out.writeByte(flags);out.writeInt(stream);out.write(payload);out.flush();
  }
  static int request(DataInputStream in)throws IOException{
    byte[] preface=in.readNBytes(24);
    if(!Arrays.equals(preface,"PRI * HTTP/2.0\r\n\r\nSM\r\n\r\n".getBytes(StandardCharsets.US_ASCII)))throw new IOException("preface");
    for(int i=0;i<16;i++){
      int length=(in.readUnsignedByte()<<16)|(in.readUnsignedByte()<<8)|in.readUnsignedByte();
      int type=in.readUnsignedByte();in.readUnsignedByte();int id=in.readInt()&0x7fffffff;
      if(length>16384 || in.readNBytes(length).length!=length)throw new IOException("frame");
      if(type==1 && id!=0)return id;
    }
    throw new IOException("no request");
  }
  static void integer(ByteArrayOutputStream out,int value){
    if(value<127){out.write(value);return;}
    out.write(127);value-=127;while(value>=128){out.write((value&127)|128);value>>>=7;}out.write(value);
  }
  static byte[] repeated(){
    var out=new ByteArrayOutputStream();out.write(0x88); // indexed :status 200
    out.write(0);byte[] name="x-probe".getBytes(StandardCharsets.US_ASCII);integer(out,name.length);out.writeBytes(name);
    integer(out,VALUE_BYTES);out.writeBytes("v".repeat(VALUE_BYTES).getBytes(StandardCharsets.US_ASCII));return out.toByteArray();
  }
  static Object field(Object o,String name)throws Exception{
    var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
  }
  static long[] queue()throws Exception{
    Connection connection=ownedConnection.get();if(connection==null)return new long[]{-1,-1};
    Object h2=field(connection,"http2Connection");if(h2==null)return new long[]{-1,-1};
    synchronized(h2){
      @SuppressWarnings("unchecked") var streams=(Map<Integer,Object>)field(h2,"streams");
      if(streams.size()!=1)throw new AssertionError("Expected sole physical exchange, got "+streams.size());
      Object stream=streams.values().iterator().next();
      synchronized(stream){
        @SuppressWarnings("unchecked") var headers=(ArrayDeque<Headers>)field(stream,"headersQueue");
        long bytes=0;for(var block:headers)for(int i=0;i<block.size();i++)bytes+=block.name(i).length()+block.value(i).length();
        return new long[]{headers.size(),bytes};
      }
    }
  }
  public static void main(String[] args)throws Exception{
    var pool=new ConnectionPool(0,1,TimeUnit.SECONDS);
    var listener=new okhttp3.EventListener(){
      @Override public void connectionAcquired(Call call,Connection connection){ownedConnection.set(connection);}
      @Override public void responseHeadersEnd(Call call,Response response){
        paused.countDown();try{if(!release.await(10,TimeUnit.SECONDS))throw new AssertionError("hold expired");}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}
      }
    };
    var client=new OkHttpClient.Builder().protocols(List.of(Protocol.H2_PRIOR_KNOWLEDGE))
      .connectionPool(pool).retryOnConnectionFailure(false).eventListener(listener)
      .connectTimeout(2,TimeUnit.SECONDS).readTimeout(5,TimeUnit.SECONDS).build();
    try(var server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
      var peer=new Thread(()->{
        try(var socket=server.accept()){
          socket.setSoTimeout(5000);var in=new DataInputStream(socket.getInputStream());var out=new DataOutputStream(socket.getOutputStream());
          int id=request(in);frame(out,4,0,0,new byte[0]);frame(out,1,4,id,new byte[]{(byte)0x88});
          if(!paused.await(5,TimeUnit.SECONDS))throw new AssertionError("no response hold");
          byte[] block=repeated();for(int i=0;i<BLOCKS;i++){frame(out,1,4,id,block);sent.incrementAndGet();}
          byte[] drain=new byte[4096];while(in.read(drain)!=-1){}eof.set(true);
        }catch(Throwable e){peerFailure.set(e);}
      },"p053-owned-http2-peer");peer.start();
      var call=client.newCall(new Request.Builder().url("http://127.0.0.1:"+server.getLocalPort()+"/owned").build());
      var request=new Thread(()->{try(var response=call.execute()){}catch(Throwable t){callFailure.set(t);}},"p053-held-call");request.start();
      try{
        if(!paused.await(5,TimeUnit.SECONDS))throw new AssertionError("response checkpoint not reached");
        long[] observed;long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        do{observed=queue();if(observed[0]==BLOCKS)break;Thread.sleep(10);}while(System.nanoTime()<until);
        if(observed[0]!=BLOCKS)throw new AssertionError("queued blocks "+Arrays.toString(observed)+" peer failure "+peerFailure.get());
        System.out.println("actual_protocol=H2_PRIOR_KNOWLEDGE local_owned_peer=true paused_at=responseHeadersEnd");
        System.out.println("repeated_blocks_sent="+sent.get()+" queued_blocks="+observed[0]+" retained_header_characters="+observed[1]);
        System.out.println("body_DATA_frames_sent=0 per_block_literal_value_bytes="+VALUE_BYTES+" wire_header_bytes="+(BLOCKS*repeated().length));
      }finally{
        call.cancel();release.countDown();request.join(5000);pool.evictAll();peer.join(5000);
      }
      if(peer.isAlive() || request.isAlive() || !eof.get())throw new AssertionError("Original transport/thread retirement not observed: "+peerFailure.get());
      if(peerFailure.get()!=null)throw new AssertionError(peerFailure.get());
      if(pool.connectionCount()!=0)throw new AssertionError("Pool still owns a connection");
      System.out.println("original_peer_EOF=true caller_retired=true peer_retired=true pool_connections=0");
    }finally{client.dispatcher().executorService().shutdownNow();pool.evictAll();}
  }
}
