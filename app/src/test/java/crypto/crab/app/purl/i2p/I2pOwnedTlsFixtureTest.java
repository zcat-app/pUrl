package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.*;

/** Owned HTTP fixture controls only; never a router, Android TLS or I2P acceptance claim. */
public final class I2pOwnedTlsFixtureTest {
    private static final String NONCE="1234567890abcdef1234567890abcdef";
    private Path root;
    private Thread original;
    private final AtomicReference<Throwable> failure=new AtomicReference<>();
    @Before public void setup() throws Exception {
        root=Files.createTempDirectory("p053-debugger-fixture-");
        set("root",root);set("deadline",System.nanoTime()+TimeUnit.SECONDS.toNanos(5));
        set("debuggerNonce",NONCE);set("debuggerHold",null);set("receipts",0);set("responseBytes",0L);
    }
    @After public void cleanup() throws Exception {
        final var held=get("debuggerHold");
        if(held!=null){final var release=held.getClass().getDeclaredField("release");release.setAccessible(true);((CountDownLatch)release.get(held)).countDown();}
        if(original!=null){original.join(2000);assertFalse(original.isAlive());}
        try(final var paths=Files.walk(root)){for(final var path:paths.sorted(java.util.Comparator.reverseOrder()).toList())Files.delete(path);}
    }
    @Test public void oneOriginalBodyWaitsForOneExplicitReleaseAndRetires() throws Exception {
        final var output=hold();assertTrue(output.text().startsWith("HTTP/1.1 200"));
        assertFalse(output.text().contains("<title>"));assertTrue(original.isAlive());
        final var released=new ByteArrayOutputStream();http(0,"/debugger-release?nonce="+NONCE,released);
        assertTrue(released.toString(StandardCharsets.US_ASCII).endsWith("released"));
        original.join(2000);assertFalse(original.isAlive());assertNull(failure.get());assertNull(get("debuggerHold"));
        assertTrue(output.text().endsWith("<p>Original explicitly released I2P response</p>"));
        assertTrue(output.text().contains("<title>pURL owned I2P debugger</title>"));
        final var records=Files.readString(root.resolve("receipts.tsv"));
        assertTrue(records.contains("debugger_headers_held"));assertTrue(records.contains("debugger_body_written"));
        assertTrue(records.contains("debugger_holder_retired"));
        refused(()->http(0,"/debugger-release?nonce="+NONCE,new ByteArrayOutputStream()));
    }
    @Test public void wrongNonceCannotReleaseOrCreateAnotherOriginalHolder() throws Exception {
        final var output=hold();final var response=new ByteArrayOutputStream();
        http(0,"/debugger-release?nonce="+"0".repeat(32),response);
        assertTrue(response.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));
        assertTrue(original.isAlive());assertFalse(output.text().contains("<title>"));
        refused(()->http(0,"/debugger?nonce="+NONCE,new ByteArrayOutputStream()));
        http(0,"/debugger-release?nonce="+NONCE,new ByteArrayOutputStream());original.join(2000);
        assertFalse(original.isAlive());assertNull(failure.get());
    }
    @Test public void otherCertificateEndpointAndAbsentNonceCannotEnterDebuggerProtocol() throws Exception {
        final var response=new ByteArrayOutputStream();http(1,"/debugger?nonce="+NONCE,response);
        assertTrue(response.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));assertNull(get("debuggerHold"));
        set("debuggerNonce",null);response.reset();http(0,"/debugger?nonce="+NONCE,response);
        assertTrue(response.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));assertNull(get("debuggerHold"));
    }
    @Test public void resourceDocumentKeepsItsOriginalHoldAndExactTwoScriptlessStylesheets() throws Exception {
        final var output=hold("/debugger-resources?nonce="+NONCE);
        assertFalse(output.text().contains("rel=stylesheet"));assertTrue(original.isAlive());
        http(0,"/debugger-release?nonce="+NONCE,new ByteArrayOutputStream());
        original.join(2000);assertFalse(original.isAlive());assertNull(failure.get());
        assertTrue(output.text().contains("<link rel=stylesheet href='/debugger-style-a?nonce="+NONCE+"'>"));
        assertTrue(output.text().contains("<link rel=stylesheet href='/debugger-style-b?nonce="+NONCE+"'>"));
        assertFalse(output.text().contains("<script"));assertNull(get("debuggerHold"));
    }
    @Test public void stylesheetsRequireGoodEndpointAndExactNonceAndReturnFixedCss() throws Exception {
        for(final String resource:new String[]{"a","b"}) {
            final String path="/debugger-style-"+resource+"?nonce="+NONCE;
            final var output=new ByteArrayOutputStream();http(0,path,output);
            final String text=output.toString(StandardCharsets.US_ASCII);
            assertTrue(text.startsWith("HTTP/1.1 200"));assertTrue(text.contains("Content-Type: text/css; charset=UTF-8\r\n"));
            assertTrue(text.endsWith("p{color:"+(resource.equals("a")?"#123456":"#654321")+"}"));
            for(final boolean wrongEndpoint:new boolean[]{false,true}) {
                output.reset();http(wrongEndpoint?1:0,wrongEndpoint?path:path.replace(NONCE,"0".repeat(32)),output);
                assertTrue(output.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));
            }
        }
        final var output=new ByteArrayOutputStream();http(1,"/debugger-resources?nonce="+NONCE,output);
        assertTrue(output.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));assertNull(get("debuggerHold"));
    }
    @Test public void nativeFormAndEchoUseExactNonceActionAndOneFixedOriginalBody() throws Exception {
        final var form=new ByteArrayOutputStream();http(0,"/debugger-form?nonce="+NONCE+"&case=step",form);
        final String html=form.toString(StandardCharsets.UTF_8);
        assertTrue(html.startsWith("HTTP/1.1 200"));assertFalse(html.contains("<script"));
        assertTrue(html.contains("<form method=post action='/debugger-form-echo?nonce="+NONCE+"&case=step'>"));
        assertTrue(html.contains("name=attempt value='step'"));
        final var echo=new ByteArrayOutputStream();final byte[] body="value=pURL-owned-fixture&attempt=step".getBytes(StandardCharsets.UTF_8);
        http(0,"POST","/debugger-form-echo?nonce="+NONCE+"&case=step",body,echo);
        assertTrue(echo.toString(StandardCharsets.UTF_8).contains("<title>pURL owned I2P echo</title>"));
        final String digest=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(body));
        assertTrue(Files.readString(root.resolve("receipts.tsv")).contains("\t0\tdebugger_form_body_"+digest+"\t"+body.length+"\n"));
    }
    @Test public void earlierNativeFormAttemptBodiesKeepDistinctReceiptsFromFinalStep() throws Exception {
        for(final String attempt:new String[]{"default","declined","drop"}){
            final byte[] body=("value=pURL-owned-fixture&attempt="+attempt).getBytes(StandardCharsets.UTF_8);
            final var output=new ByteArrayOutputStream();http(0,"POST","/debugger-form-echo?nonce="+NONCE+"&case="+attempt,body,output);
            assertTrue(output.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 200"));
            assertTrue(Files.readString(root.resolve("receipts.tsv")).contains("debugger_form_body_"+java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256").digest(body))));
        }
        final String step=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(
                "value=pURL-owned-fixture&attempt=step".getBytes(StandardCharsets.UTF_8)));
        assertFalse(Files.readString(root.resolve("receipts.tsv")).contains(step));
    }
    @Test public void nativeFormRefusesForeignNonceEndpointMethodAndIncorrectBodyWithoutSuccessReceipt() throws Exception {
        for(final String body:new String[]{"","value=wrong","value=pURL-owned-fixture&attempt=drop","value=pURL-owned-fixture&attempt=step&extra=1"}){
            final var output=new ByteArrayOutputStream();http(0,"POST","/debugger-form-echo?nonce="+NONCE+"&case=step",body.getBytes(StandardCharsets.UTF_8),output);
            assertTrue(output.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 400"));
        }
        for(final String path:new String[]{"/debugger-form?nonce="+NONCE+"&case=step","/debugger-form-echo?nonce="+NONCE+"&case=step"}){
            for(final boolean foreignEndpoint:new boolean[]{false,true}){
                final var output=new ByteArrayOutputStream();http(foreignEndpoint?1:0,path.replace(NONCE,foreignEndpoint?NONCE:"0".repeat(32)),output);
                assertTrue(output.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));
            }
        }
        final var output=new ByteArrayOutputStream();http(0,"/debugger-form-echo?nonce="+NONCE+"&case=step",output);
        assertTrue(output.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));
        final byte[] body="value=pURL-owned-fixture&attempt=step".getBytes(StandardCharsets.UTF_8);
        for(final int id:new int[]{0,1}){
            output.reset();http(id,"POST","/debugger-form-echo?nonce="+(id==0?"0".repeat(32):NONCE)+"&case=step",body,output);
            assertTrue(output.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));
        }
        output.reset();http(0,"POST","/debugger-form?nonce="+NONCE+"&case=step",body,output);
        assertTrue(output.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));
        final var records=Files.readString(root.resolve("receipts.tsv"));
        assertFalse(records.matches("(?s).*debugger_form_body_[0-9a-f]{64}.*"));
    }
    @Test public void advertisedKeepaliveServesOneOriginalFollowupAndNeverAThirdRequest() throws Exception {
        reusedRequest("GET /debugger-form?nonce="+NONCE+"&case=default HTTP/1.1\r\nHost: purl-good.i2p\r\n\r\n"
                + "GET /debugger-style-a?nonce="+NONCE+" HTTP/1.1\r\nHost: purl-good.i2p\r\n\r\n", false);
        final String records=Files.readString(root.resolve("receipts.tsv"));
        assertEquals(1,records.lines().filter(l->l.contains("\tdebugger_form_default\t")).count());
        assertFalse("Connection-close follow-up cannot dispatch a third request",records.contains("debugger_style_a"));
        assertTrue(records.contains("debugger_reused_response"));assertNull(get("debuggerHold"));
    }
    @Test public void malformedFollowupFailsAndStillRetiresOriginalHolder() throws Exception {
        reusedRequest("bad\r\n\r\n", true);
        assertTrue(failure.get() instanceof IOException);
        final String records=Files.readString(root.resolve("receipts.tsv"));
        assertTrue(records.contains("debugger_holder_retired"));assertFalse(records.contains("debugger_reused_response"));
        assertNull(get("debuggerHold"));
    }
    private void reusedRequest(String next,boolean expectFailure) throws Exception {
        final var output=new HeaderOutput();
        try(final var input=new PipedInputStream(8192);final var sender=new PipedOutputStream(input)) {
            final var method=I2pOwnedTlsFixture.class.getDeclaredMethod("http",int.class,InputStream.class,OutputStream.class);method.setAccessible(true);
            sender.write(("GET /debugger?nonce="+NONCE+" HTTP/1.1\r\nHost: purl-good.i2p\r\n\r\n").getBytes(StandardCharsets.US_ASCII));sender.flush();
            original=new Thread(()->{try{method.invoke(null,0,input,output);}catch(InvocationTargetException e){failure.set(e.getCause());}catch(Throwable e){failure.set(e);}},"p053-owned-http-reuse");
            original.start();assertTrue(output.headers.await(2,TimeUnit.SECONDS));
            assertTrue(output.text().contains("Connection: keep-alive"));assertFalse(output.text().contains("<title>"));
            http(0,"/debugger-release?nonce="+NONCE,new ByteArrayOutputStream());
            sender.write(next.getBytes(StandardCharsets.US_ASCII));sender.close();original.join(2000);
            assertFalse("Exact original fixture worker retires",original.isAlive());
            if(expectFailure)assertNotNull(failure.get());else {
                assertNull(failure.get());assertTrue(output.text().contains("<title>pURL owned I2P TLS</title>"));
                assertTrue(output.text().contains("Connection: close"));
            }
        }
    }
    private HeaderOutput hold() throws Exception {
        return hold("/debugger?nonce="+NONCE);
    }
    private HeaderOutput hold(String path) throws Exception {
        final var output=new HeaderOutput();original=new Thread(()->{
            try{http(0,path,output);}catch(Throwable error){failure.set(error);}
        },"p053-owned-http-holder");original.start();assertTrue(output.headers.await(2,TimeUnit.SECONDS));return output;
    }
    private static void http(int id,String path,OutputStream output) throws Exception {
        http(id,"GET",path,new byte[0],output);
    }
    private static void http(int id,String verb,String path,byte[] body,OutputStream output) throws Exception {
        final var method=I2pOwnedTlsFixture.class.getDeclaredMethod("http",int.class,InputStream.class,OutputStream.class);method.setAccessible(true);
        final var bytes=new ByteArrayOutputStream();bytes.write((verb+" "+path+" HTTP/1.1\r\nHost: purl-good.i2p\r\nContent-Length: "+body.length+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));bytes.write(body);
        try{method.invoke(null,id,new ByteArrayInputStream(bytes.toByteArray()),output);}
        catch(InvocationTargetException failure){if(failure.getCause() instanceof Exception error)throw error;throw new AssertionError(failure.getCause());}
    }
    @Test public void exactFaviconAndCapacityObservationsKeepTheOriginalUnknownPath404Bytes() throws Exception {
        final var unknown=new ByteArrayOutputStream();http(0,"/unselected",unknown);
        for(final String path:new String[]{"/favicon.ico","/debugger-capacity/0?nonce="+NONCE,
                "/debugger-capacity/17?nonce="+NONCE,"/debugger-capacity/18?nonce="+NONCE}){
            final var response=new ByteArrayOutputStream();http(0,path,response);
            assertArrayEquals(unknown.toByteArray(),response.toByteArray());
        }
        final String records=Files.readString(root.resolve("receipts.tsv"));
        assertEquals(1,records.lines().filter(line->line.contains("\tdebugger_favicon\t")).count());
        assertEquals(3,records.lines().filter(line->line.contains("\tdebugger_capacity_path\t")).count());
        assertEquals(1,records.lines().filter(line->line.contains("\tother_path\t")).count());
    }
    @Test public void capacityObservationRequiresExactOriginalEndpointNonceMethodAndBoundedPath() throws Exception {
        for(final int id:new int[]{0,1})for(final String path:new String[]{"/debugger-capacity/0?nonce="+NONCE,
                "/debugger-capacity/19?nonce="+NONCE,"/debugger-capacity/0?nonce="+"0".repeat(32),"/favicon.ico"}){
            final var response=new ByteArrayOutputStream();http(id,"POST",path,new byte[0],response);
            assertTrue(response.toString(StandardCharsets.US_ASCII).startsWith("HTTP/1.1 404"));
            if(id==1||!path.equals("/debugger-capacity/0?nonce="+NONCE))http(id,path,new ByteArrayOutputStream());
        }
        final String records=Files.readString(root.resolve("receipts.tsv"));
        assertFalse(records.contains("\tdebugger_capacity_path\t"));
        assertEquals(1,records.lines().filter(line->line.contains("\tdebugger_favicon\t")).count());
        assertNull(get("debuggerHold"));
    }
    private static Object get(String name)throws Exception{final var field=I2pOwnedTlsFixture.class.getDeclaredField(name);field.setAccessible(true);return field.get(null);}
    private static void set(String name,Object value)throws Exception{final var field=I2pOwnedTlsFixture.class.getDeclaredField(name);field.setAccessible(true);field.set(null,value);}
    private interface Action{void run()throws Exception;}
    private static void refused(Action action)throws Exception{try{action.run();fail("Original holder/release capacity was bypassed");}catch(IOException expected){}}
    private static final class HeaderOutput extends OutputStream {
        final ByteArrayOutputStream bytes=new ByteArrayOutputStream();final CountDownLatch headers=new CountDownLatch(1);
        @Override public synchronized void write(int value){bytes.write(value);}
        @Override public synchronized void write(byte[] data,int offset,int count){bytes.write(data,offset,count);}
        @Override public void flush(){headers.countDown();}
        synchronized String text(){return bytes.toString(StandardCharsets.UTF_8);}
    }
}
