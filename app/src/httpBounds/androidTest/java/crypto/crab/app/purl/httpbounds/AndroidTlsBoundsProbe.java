package crypto.crab.app.purl.httpbounds;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import okhttp3.*;
import okhttp3.internal.http2.PurlBoundsTrial;
import okhttp3.internal.concurrent.TaskQueue;
import kotlin.Unit;

/** Fixed inputs through real Android TLS; selected only by the diagnostic init script. */
final class AndroidTlsBoundsProbe {
 final CountDownLatch paused=new CountDownLatch(1), release=new CountDownLatch(1), send=new CountDownLatch(1), hold=new CountDownLatch(1), held=new CountDownLatch(1);
 final AtomicReference<Connection> connection=new AtomicReference<>();
 final AtomicReference<Object> h2=new AtomicReference<>(),stream=new AtomicReference<>(),readerQueue=new AtomicReference<>();
 final AtomicReference<Throwable> peerFailure=new AtomicReference<>(),callFailure=new AtomicReference<>();
 final AtomicReference<Call> call=new AtomicReference<>();
 final AtomicBoolean eof=new AtomicBoolean();
 final AtomicInteger window=new AtomicInteger(-1),sent=new AtomicInteger();
 Object field(Object o,String n)throws Exception{for(Class<?> c=o.getClass();c!=null;c=c.getSuperclass()){try{var f=c.getDeclaredField(n);f.setAccessible(true);return f.get(o);}catch(NoSuchFieldException next){}}throw new NoSuchFieldException(n);}
 void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 void await(CountDownLatch l,String m)throws Exception{check(l.await(8,TimeUnit.SECONDS),m);}
 byte[] readExact(DataInputStream input,int count)throws IOException{check(count>=0&&count<=16384,"Fixed frame input bound");byte[] bytes=new byte[count];input.readFully(bytes);return bytes;}
 void frame(DataOutputStream o,int type,int flags,int id,byte[] p)throws IOException{o.writeByte(p.length>>>16);o.writeByte(p.length>>>8);o.writeByte(p.length);o.writeByte(type);o.writeByte(flags);o.writeInt(id);o.write(p);}
 int request(DataInputStream in)throws IOException{
  check(Arrays.equals(readExact(in,24),"PRI * HTTP/2.0\r\n\r\nSM\r\n\r\n".getBytes(StandardCharsets.US_ASCII)),"Actual h2 preface");
  for(int i=0;i<16;i++){int n=(in.readUnsignedByte()<<16)|(in.readUnsignedByte()<<8)|in.readUnsignedByte();int t=in.readUnsignedByte();in.readUnsignedByte();int id=in.readInt()&0x7fffffff;check(n<=16384,"Request frame bound");byte[] p=readExact(in,n);check(p.length==n,"Request EOF");
   if(t==4)for(int at=0;at+6<=p.length;at+=6)if((p[at]&255)==0&&(p[at+1]&255)==4)window.set(((p[at+2]&255)<<24)|((p[at+3]&255)<<16)|((p[at+4]&255)<<8)|(p[at+5]&255));
   if(t==1&&id!=0)return id;
  }throw new IOException("No original request");
 }
 void integer(ByteArrayOutputStream o,int v){if(v<127){o.write(v);return;}o.write(127);v-=127;while(v>=128){o.write((v&127)|128);v>>>=7;}o.write(v);}
 byte[] headers(int length){var o=new ByteArrayOutputStream();o.write(0x88);o.write(0);byte[] name="x-probe".getBytes(StandardCharsets.US_ASCII);integer(o,name.length);o.write(name,0,name.length);integer(o,length);byte[] value=new byte[length];Arrays.fill(value,(byte)'v');o.write(value,0,value.length);return o.toByteArray();}
 void headerFrames(DataOutputStream out,int id,byte[] p)throws IOException{for(int at=0;at<p.length;at+=16384){int end=Math.min(p.length,at+16384);frame(out,at==0?1:9,end==p.length?4:0,id,Arrays.copyOfRange(p,at,end));}}
 long queued()throws Exception{Object s=stream.get();synchronized(s){return ((ArrayDeque<?>)field(s,"headersQueue")).size();}}
 Object hpack()throws Exception{return field(field(field(h2.get(),"readerRunnable"),"reader"),"hpackReader");}
 long number(Object o,String key)throws Exception{return ((Number)field(o,key)).longValue();}
 boolean allTasksRetired()throws Exception{
  Object c=h2.get(),runner=field(c,"taskRunner");synchronized(runner){Object original=readerQueue.get();if(original==null||field(original,"activeTask")!=null||!((List<?>)field(original,"futureTasks")).isEmpty())return false;for(String n:new String[]{"writerQueue","pushQueue","settingsListenerQueue","purlFailureQueue","purlReaderQueue"}){Object q=field(c,n);if(q==null)continue;if(field(q,"activeTask")!=null||!((List<?>)field(q,"futureTasks")).isEmpty())return false;}return true;}
 }
 void http1()throws Exception{
  var failure=new AtomicReference<Throwable>();var pool=new ConnectionPool(0,1,TimeUnit.SECONDS);var client=clientBuilder().protocols(List.of(Protocol.HTTP_1_1)).connectionPool(pool).retryOnConnectionFailure(false).build();
  try(var server=server("http/1.1")){var peer=new Thread(()->{try(var s=server.accept()){s.setSoTimeout(5000);handshake(s,"http/1.1");var input=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII));String line;int n=0;while((line=input.readLine())!=null&&!line.isEmpty())check(++n<=32,"HTTP1 header bound");s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes(StandardCharsets.US_ASCII));}catch(Throwable t){failure.set(t);android.util.Log.e("PurlHttpBounds053","Owned HTTP1 peer failure",t);}},"p053-http1-peer");peer.start();
   try(var scope=PurlBoundsTrial.begin();var response=client.newCall(new Request.Builder().url("https://p053.local:"+server.getLocalPort()+"/").build()).execute()){check(response.protocol()==Protocol.HTTP_1_1,"Actual HTTP1");check("OK".equals(response.body().string()),"HTTP1 bytes");}peer.join(5000);check(!peer.isAlive()&&failure.get()==null,"Original HTTP1 peer retired");check(pool.connectionCount()==0,"HTTP1 pool retired before eviction");android.util.Log.i("PurlHttpBounds053","case=http1 protocol=HTTP_1_1 exact_body=true original_peer_retired=true pool_connections=0");
  }finally{client.dispatcher().executorService().shutdownNow();pool.evictAll();}
 }
 void run(String mode)throws Exception{
  if(mode.equals("http1")){http1();return;}boolean bounded=!mode.equals("default");
  var pool=new ConnectionPool(0,1,TimeUnit.SECONDS);var listener=new okhttp3.EventListener(){public void connectionAcquired(Call c,Connection x){check(x.handshake()!=null,"Actual TLS handshake");check(x.protocol()==Protocol.HTTP_2,"Actual TLS ALPN h2");check(x.socket() instanceof javax.net.ssl.SSLSocket,"Actual Android TLS socket");connection.set(x);}public void responseHeadersEnd(Call c,Response r){try{Object x=field(connection.get(),"http2Connection");h2.set(x);synchronized(x){var map=(Map<?,?>)field(x,"streams");check(map.size()==1,"One original exchange");stream.set(map.values().iterator().next());}Object original=field(x,"purlReaderQueue");
 if(original==null){Object runner=field(x,"taskRunner");synchronized(runner){for(Object q:(List<?>)field(runner,"busyQueues")){Object task=field(q,"activeTask");if(task!=null&&field(task,"name").equals(field(x,"connectionName"))){check(original==null,"Unique original default reader");original=q;}}}}
 check(original!=null,"Captured actual original reader queue");readerQueue.set(original);
 paused.countDown();await(release,"Explicit fixture checkpoint release");}catch(Exception e){throw new AssertionError(e);}}};
  var client=clientBuilder().protocols(List.of(Protocol.HTTP_2,Protocol.HTTP_1_1)).connectionPool(pool).retryOnConnectionFailure(false).eventListener(listener).connectTimeout(2,TimeUnit.SECONDS).readTimeout(5,TimeUnit.SECONDS).build();
  try(var server=server("h2")){
   var peer=new Thread(()->{try(var s=server.accept()){s.setSoTimeout(8000);handshake(s,"h2");var in=new DataInputStream(s.getInputStream());var out=new DataOutputStream(s.getOutputStream());int id=request(in);frame(out,4,0,0,new byte[0]);frame(out,1,4,id,new byte[]{(byte)0x88});out.flush();await(send,"Original send gate");var bytes=new ByteArrayOutputStream();var frames=new DataOutputStream(bytes);
    switch(mode){case "default", "headers"->{for(int i=0;i<32;i++){headerFrames(frames,id,headers(1024));sent.incrementAndGet();}}
     case "characters"->{for(int i=0;i<5;i++){headerFrames(frames,id,headers(60000));sent.incrementAndGet();}}
     case "data"->{for(int i=0;i<2;i++){frame(frames,0,0,id,new byte[16384]);sent.incrementAndGet();}}
     case "control"->{for(int i=0;i<24;i++){frame(frames,6,0,0,new byte[8]);sent.incrementAndGet();}}
     case "hpack"->{var empty=new ByteArrayOutputStream();empty.write(0x88);for(int i=0;i<257;i++){empty.write(0);empty.write(0);empty.write(0);}headerFrames(frames,id,empty.toByteArray());sent.incrementAndGet();}
     case "push"->{frame(frames,5,4,id,new byte[]{0,0,0,2,(byte)0x82,(byte)0x86,(byte)0x84,1,1,'x'});sent.incrementAndGet();}
     default->throw new AssertionError("Unknown case");}
    check(bytes.size()<=400000,"Fixed wire byte bound");out.write(bytes.toByteArray());out.flush();byte[] drain=new byte[4096];while(in.read(drain)!=-1){}eof.set(true);
   }catch(Throwable t){peerFailure.set(t);android.util.Log.e("PurlHttpBounds053","Owned H2 peer failure",t);}},"p053-bounds-peer");peer.start();
   var caller=new Thread(()->{try{try(var scope=bounded?PurlBoundsTrial.begin():null){var own=client.newCall(new Request.Builder().url("https://p053.local:"+server.getLocalPort()+"/owned").build());call.set(own);try(var response=own.execute()) {}}}catch(Throwable t){callFailure.set(t);android.util.Log.e("PurlHttpBounds053","Owned H2 caller result",t);}},"p053-bounds-call");caller.start();
   try{await(paused,"Actual response checkpoint");check((field(h2.get(),"purlBounds")!=null)==bounded,"Original selected connection policy");check(window.get()==(bounded?16384:16777216),"Actual advertised window "+window.get());
    if(mode.equals("control")){TaskQueue q=(TaskQueue)field(h2.get(),"writerQueue");q.execute("P-053 owned control hold",0L,true,()->{held.countDown();try{await(hold,"Explicit original task release");}catch(Exception e){throw new AssertionError(e);}return Unit.INSTANCE;});await(held,"Original control task active");}
    send.countDown();long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);boolean observed=false;
    do{switch(mode){case "default"->observed=queued()==32;case "headers","characters"->observed=number(stream.get(),"purlHeaderRefusals")>0;case "data"->observed=field(stream.get(),"errorCode")!=null;case "control"->observed=number(field(h2.get(),"writerQueue"),"purlRefusals")>0;case "hpack"->observed=number(hpack(),"purlFieldRefusals")>0;case "push"->observed=peerFailure.get()!=null||eof.get();}if(observed)break;Thread.sleep(5);}while(System.nanoTime()<end);check(observed,"Actual resource-owner refusal, peer="+peerFailure.get());
    long blocks=number(stream.get(),"purlPeakHeaderBlocks"),chars=number(stream.get(),"purlPeakHeaderCharacters");
    if(mode.equals("hpack")){synchronized(stream.get()){check(number(hpack(),"purlPeakFields")==256,"Original HPACK exact field cap");check(((List<?>)field(hpack(),"headerList")).isEmpty(),"Refused HPACK fields cleared");}long closeUntil=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);while(!connection.get().socket().isClosed()&&System.nanoTime()<closeUntil)Thread.sleep(5);check(connection.get().socket().isClosed(),"Decoder refusal actually closed original transport");android.util.Log.i("PurlHttpBounds053","hpack_field_peak="+number(hpack(),"purlPeakFields")+" hpack_field_refusals="+number(hpack(),"purlFieldRefusals")+" retained_hpack_fields="+((List<?>)field(hpack(),"headerList")).size());}
    if(bounded){check(blocks<=8&&chars<=262144,"Exact header admission bound");if(mode.equals("headers"))check(blocks==8,"Count cap exercised");if(mode.equals("characters"))check(blocks==4&&chars>200000,"Character cap exercised");if(mode.equals("control")){check(number(field(h2.get(),"writerQueue"),"purlPeak")==16,"Exact actual task cap");
 long closeUntil=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);while(!connection.get().socket().isClosed()&&System.nanoTime()<closeUntil)Thread.sleep(5);
 check(((AtomicBoolean)field(h2.get(),"purlFailureScheduled")).get()&&connection.get().socket().isClosed(),"Original queue refusal closed transport before fixture cancellation");}if(mode.equals("data"))synchronized(stream.get()){Object source=field(stream.get(),"source");check(((okio.Buffer)field(source,"readBuffer")).size()==16384,"Positive original DATA bytes at exact cap");check("FLOW_CONTROL_ERROR".equals(String.valueOf(field(stream.get(),"errorCode"))),"Actual DATA overflow refusal cause");}if(mode.equals("push")){check(((Set<?>)field(h2.get(),"currentPushRequests")).isEmpty(),"No retained push allocation");check(number(field(h2.get(),"pushQueue"),"purlPeak")==0,"No push task was admitted");}}
    android.util.Log.i("PurlHttpBounds053","case="+mode+" advertised_window="+window.get()+" frames_or_blocks_sent="+sent.get()+" queued_headers="+queued()+" peak_header_blocks="+blocks+" peak_header_characters="+chars+" header_refusals="+number(stream.get(),"purlHeaderRefusals")+" control_peak="+number(field(h2.get(),"writerQueue"),"purlPeak")+" control_refusals="+number(field(h2.get(),"writerQueue"),"purlRefusals"));
   }finally{Call own=call.get();if(own!=null)own.cancel();release.countDown();send.countDown();hold.countDown();caller.join(5000);pool.evictAll();peer.join(5000);}
   check(!caller.isAlive()&&!peer.isAlive(),"Original caller/peer joined");check(eof.get()&&peerFailure.get()==null,"Actual original peer EOF: "+peerFailure.get());check(pool.connectionCount()==0,"Private pool empty");
   long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);while(!allTasksRetired()&&System.nanoTime()<end)Thread.sleep(5);check(allTasksRetired(),"Original reader/control tasks actually retired");
   android.util.Log.i("PurlHttpBounds053","original_peer_EOF=true caller_joined=true peer_joined=true original_reader_and_control_tasks_retired=true pool_connections=0 call_result="+(callFailure.get()==null?"closed":callFailure.get().getClass().getSimpleName()));
  }finally{client.dispatcher().executorService().shutdownNow();pool.evictAll();}
 }

 final okhttp3.tls.HeldCertificate root=new okhttp3.tls.HeldCertificate.Builder().commonName("P053 owned CA").certificateAuthority(0).build();
 final okhttp3.tls.HeldCertificate leaf=new okhttp3.tls.HeldCertificate.Builder().commonName("P053 owned leaf").addSubjectAlternativeName("p053.local").signedBy(root).build();
 final okhttp3.tls.HandshakeCertificates serverCredentials=new okhttp3.tls.HandshakeCertificates.Builder().heldCertificate(leaf,root.certificate()).build();
 final okhttp3.tls.HandshakeCertificates clientCredentials=new okhttp3.tls.HandshakeCertificates.Builder().addTrustedCertificate(root.certificate()).build();
 OkHttpClient.Builder clientBuilder(){return new OkHttpClient.Builder().sslSocketFactory(clientCredentials.sslSocketFactory(),clientCredentials.trustManager()).dns(name->{check(name.equals("p053.local"),"Only exact owned fixture DNS");return List.of(InetAddress.getByName("127.0.0.1"));});}
 javax.net.ssl.SSLServerSocket server(String alpn)throws Exception{return server(alpn,serverCredentials);}
 javax.net.ssl.SSLServerSocket server(String alpn,okhttp3.tls.HandshakeCertificates credentials)throws Exception{
  var s=(javax.net.ssl.SSLServerSocket)credentials.sslContext().getServerSocketFactory().createServerSocket(0,1,InetAddress.getByName("127.0.0.1"));
  var parameters=s.getSSLParameters();parameters.setApplicationProtocols(new String[]{alpn});s.setSSLParameters(parameters);s.setSoTimeout(8000);return s;
 }
 void handshake(Socket socket,String alpn)throws Exception{
  var tls=(javax.net.ssl.SSLSocket)socket;var parameters=tls.getSSLParameters();
  String inherited=Arrays.toString(parameters.getApplicationProtocols());
  parameters.setApplicationProtocols(new String[]{alpn});tls.setSSLParameters(parameters);
  check(Arrays.equals(new String[]{alpn},tls.getSSLParameters().getApplicationProtocols()),"Actual accepted socket ALPN configuration");
  android.util.Log.i("PurlHttpBounds053","peer_class="+tls.getClass().getName()+" inherited_alpn="+inherited+" configured_alpn="+alpn);
  tls.startHandshake();check(alpn.equals(tls.getApplicationProtocol()),"Actual peer ALPN "+tls.getApplicationProtocol());
 }
 void rejectedTls(boolean wrongHost)throws Exception{
  var cert=new okhttp3.tls.HeldCertificate.Builder().commonName("P053 negative leaf").addSubjectAlternativeName(wrongHost?"wrong.local":"p053.local");
  if(wrongHost)cert.signedBy(root);
  var negative=cert.build();
  var credentials=new okhttp3.tls.HandshakeCertificates.Builder().heldCertificate(negative,wrongHost?new java.security.cert.X509Certificate[]{root.certificate()}:new java.security.cert.X509Certificate[0]).build();
  var peerResult=new AtomicReference<Throwable>();var peerClosed=new AtomicBoolean();var pool=new ConnectionPool(0,1,TimeUnit.SECONDS);
  var client=clientBuilder().connectionPool(pool).retryOnConnectionFailure(false).connectTimeout(2,TimeUnit.SECONDS).readTimeout(5,TimeUnit.SECONDS).build();
  try(var server=server("h2",credentials)){
   var peer=new Thread(()->{try(var s=server.accept()){s.setSoTimeout(5000);try{((javax.net.ssl.SSLSocket)s).startHandshake();while(s.getInputStream().read()!=-1){}peerClosed.set(true);}catch(javax.net.ssl.SSLException alert){peerResult.set(alert);}}catch(Throwable failed){peerResult.set(failed);}},"p053-negative-tls-peer");peer.start();
   java.io.IOException refusal=null;
   try(var scope=PurlBoundsTrial.begin();var response=client.newCall(new Request.Builder().url("https://p053.local:"+server.getLocalPort()+"/").build()).execute()){throw new AssertionError("TLS negative accepted");}catch(java.io.IOException expected){refusal=expected;}
   check(wrongHost?refusal instanceof javax.net.ssl.SSLPeerUnverifiedException:refusal instanceof javax.net.ssl.SSLHandshakeException,"Actual trust/hostname refusal: "+refusal);
   peer.join(6000);check(!peer.isAlive(),"Original TLS negative peer retired");check(peerClosed.get()||peerResult.get() instanceof javax.net.ssl.SSLException,"Original TLS EOF/alert "+peerResult.get());check(pool.connectionCount()==0,"Negative private pool empty before eviction");
   android.util.Log.i("PurlHttpBounds053","negative="+(wrongHost?"wrong-host":"untrusted")+" actual_refusal="+refusal.getClass().getName()+" original_peer_retired=true pool_connections=0");
  }finally{client.dispatcher().executorService().shutdownNow();pool.evictAll();}
 }
}
