package de.ttn.drucken;

import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

final class Ipp {
    static final String HOST="192.168.223.1";
    static final String PATH="/ipp/print";
    static final String URI="ipp://"+HOST+":631"+PATH;
    static final URL endpoint;
    static {try{endpoint=new URL("http://"+HOST+":631"+PATH);}catch(Exception e){throw new AssertionError(e);}}
    interface Connect {HttpURLConnection open() throws IOException;}
    static void attr(DataOutputStream out,int tag,String key,byte[] value)throws IOException{
        byte[] name=key.getBytes(StandardCharsets.US_ASCII);
        out.writeByte(tag);out.writeShort(name.length);out.write(name);
        out.writeShort(value.length);out.write(value);
    }
    static void attr(DataOutputStream out,int tag,String key,String value)throws IOException{
        attr(out,tag,key,value.getBytes(StandardCharsets.UTF_8));
    }
    static Map<String,List<String>> request(Connect net,int op,String format,String name,int copies,File file)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeShort(0x0101);out.writeShort(op);out.writeInt(1);out.writeByte(1);
            attr(out,0x47,"attributes-charset","utf-8");
            attr(out,0x48,"attributes-natural-language","en");
            attr(out,0x45,"printer-uri",URI);
            if(file!=null){
                attr(out,0x42,"job-name",name);attr(out,0x49,"document-format",format);
                out.writeByte(2);
                attr(out,0x44,"media","iso_a4_210x297mm");
                attr(out,0x44,"print-color-mode","monochrome");
                if(copies>1)attr(out,0x21,"copies",java.nio.ByteBuffer.allocate(4).putInt(copies).array());
            }else{
                attr(out,0x44,"requested-attributes","printer-make-and-model");
                attr(out,0x44,"","document-format-supported");
            }
            out.writeByte(3);
        }
        HttpURLConnection c=net.open();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(3500);c.setReadTimeout(30000);
            c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/ipp");
            c.setFixedLengthStreamingMode(bytes.size()+(file==null?0L:file.length()));
            try(OutputStream out=c.getOutputStream()){
                bytes.writeTo(out);
                if(file!=null)try(InputStream in=new FileInputStream(file)){copy(in,out);}
            }
            if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(c.getInputStream()))){
                in.readUnsignedShort();int status=in.readUnsignedShort();in.readInt();
                if(status>255)throw new IOException("IPP 0x"+Integer.toHexString(status));
                Map<String,List<String>> result=new HashMap<>();
                String key="";
                for(int fields=0;fields<4096;fields++){
                    int tag=in.readUnsignedByte();
                    if(tag==3)return result;
                    if(tag<16){key="";continue;}
                    int len=in.readUnsignedShort();
                    if(len>0){byte[] k=new byte[len];in.readFully(k);key=new String(k,StandardCharsets.UTF_8);}
                    byte[] value=new byte[in.readUnsignedShort()];in.readFully(value);
                    if(key.equals("printer-make-and-model")||key.equals("document-format-supported"))
                        result.computeIfAbsent(key,x->new ArrayList<>()).add(new String(value,StandardCharsets.UTF_8));
                }
                throw new IOException("IPP response too large");
            }
        }finally{c.disconnect();}
    }
    static void copy(InputStream in,OutputStream out)throws IOException{
        byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();out.write(b,0,n);}
    }
}
