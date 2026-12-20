package crypto.crab.app.purl.ui.web;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Test-only exact size. Force a real last-frame read across a body boundary. */
final class RawLargeFixture {
    static final String LINK="http://demo.i2p/a?q=1#saved";
    static final String SECOND_LINK="http://second.i2p/b?q=2#second";
    private RawLargeFixture(){}
    static void write(OutputStream output,int mib)throws IOException{
        write(output,mib,false,false);
    }
    static void write(OutputStream output,int mib,boolean legacy)throws IOException{
        write(output,mib,legacy,false);
    }
    static void write(OutputStream output,int mib,boolean legacy,boolean twoLinks)throws IOException{
        String anchors="<a href='"+LINK+"'>I2P fixture</a>"
                +(twoLinks?"<a href='"+SECOND_LINK+"'>Second I2P fixture</a>":"");
        var prefix=("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=TEST\r\n\r\n"
                +"--TEST\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/page\r\n\r\n"
                +"<!doctype html><html><head><title>S3-"+mib+"</title><meta name='viewport' content='width=device-width'></head>"
                +"<body style='margin:0'><img width='96' height='96' src='actual.png'><img width='96' height='96' src='test.svg'><img width='96' height='96' src='test.svg'>"
                +"<!--"+("x".repeat(1000)+"\r\n").repeat(40)+"-->"
                +anchors+"<script>document.title='bad'</script></body></html>"
                +"\r\n--TEST\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\nContent-Location: actual.png\r\n"
                +(legacy?"Content-Base: https://ignored.invalid/\r\n":"")+"\r\n"
                +java.util.Base64.getMimeEncoder(76,new byte[]{13,10}).encodeToString(png())
                +"\r\n--TEST\r\nContent-Type: font/woff\r\nContent-Transfer-Encoding: binary\r\nContent-ID: <pad>\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII);
        var tail=("\r\n--TEST\r\nContent-Type: image/svg+xml\r\nContent-ID: <pixel>\r\nContent-Location: test.svg\r\n\r\n"
                +svg()+"\r\n--TEST--\r\n").getBytes(StandardCharsets.US_ASCII);
        output.write(prefix);
        byte[] chunk=new byte[32768];java.util.Arrays.fill(chunk,(byte)'x');
        for(int i=1024;i<chunk.length;i+=1024)chunk[i]='\n';
        for(int n=mib*1024*1024-prefix.length-tail.length;n>0;n-=chunk.length)output.write(chunk,0,Math.min(n,chunk.length));
        output.write(tail);
    }
    private static void chunk(java.io.DataOutputStream out,String name,byte[] data)throws IOException{
        byte[] tag=name.getBytes(StandardCharsets.US_ASCII);
        var crc=new java.util.zip.CRC32();crc.update(tag);crc.update(data);
        out.writeInt(data.length);out.write(tag);out.write(data);out.writeInt((int)crc.getValue());
    }
    /** 4,194,304 real pixels. The deterministic noisy tail spans multiple
     * authenticated frames even after compression. */
    static byte[] png()throws IOException{
        var image=new java.io.ByteArrayOutputStream();
        var out=new java.io.DataOutputStream(image);
        out.writeLong(0x89504e470d0a1a0aL);
        chunk(out,"IHDR",new byte[]{0,0,8,0,0,0,8,0,8,2,0,0,0});
        var compressed=new java.io.ByteArrayOutputStream();
        try(var output=new java.util.zip.DeflaterOutputStream(compressed)){
            var noise=new java.util.Random(122);
            byte[] row=new byte[2048*3];
            for(int i=0;i<row.length;i+=3){row[i]=(byte)255;row[i+2]=(byte)255;}
            for(int y=0;y<2048;y++){
                if(y>=2028)noise.nextBytes(row);
                output.write(0);output.write(row);
            }
        }
        chunk(out,"IDAT",compressed.toByteArray());chunk(out,"IEND",new byte[0]);
        return image.toByteArray();
    }
    static String svg(){
        return "<svg xmlns='http://www.w3.org/2000/svg' width='16384' height='16384' viewBox='0 0 1 1'>"
                +"<rect width='1' height='1' fill='#ff00ff'/></svg>";
    }
}
