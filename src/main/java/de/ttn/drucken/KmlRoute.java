package de.ttn.drucken;
import java.io.*;
import java.util.*;
import javax.xml.parsers.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

final class KmlRoute extends DefaultHandler {
    final List<List<double[]>> segments=new ArrayList<>();
    private List<double[]> track;
    private StringBuilder buffer;
    long earliest=Long.MAX_VALUE,latest=Long.MIN_VALUE;
    private int count;
    static KmlRoute read(InputStream input)throws Exception{
        SAXParserFactory factory=SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XMLReader reader=factory.newSAXParser().getXMLReader();
        reader.setFeature("http://xml.org/sax/features/external-general-entities", false);
        reader.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        reader.setEntityResolver((pub,sys)->{throw new SAXException("External entity");});
        KmlRoute route=new KmlRoute();
        reader.setContentHandler(route);
        reader.parse(new InputSource(input));
        if(route.count==0)throw new IOException("No coordinates");
        return route;
    }
    public void startElement(String uri,String local,String q,Attributes attrs)throws SAXException{
        if(local.equals("trkseg")||local.equals("rte")||local.equals("Track"))track=new ArrayList<>();
        if((local.equals("trkpt")||local.equals("rtept"))&&track!=null)add(track,new String[]{attrs.getValue("lon"),attrs.getValue("lat")});
        if(local.equals("coordinates") || local.equals("coord") || (track!=null && (local.equals("time")||local.equals("when"))))buffer=new StringBuilder();
    }
    public void characters(char[] ch,int start,int length)throws SAXException{
        if(buffer==null)return;
        if(buffer.length()+length>12000000)throw new SAXException("Too many coordinates");
        buffer.append(ch,start,length);
    }
    public void endElement(String uri,String local,String q)throws SAXException{
        if(buffer!=null && (local.equals("time")||local.equals("when"))){
            try{long ms=java.time.Instant.parse(buffer.toString().trim()).toEpochMilli();earliest=Math.min(earliest,ms);latest=Math.max(latest,ms);}catch(java.time.DateTimeException ignored){}
            buffer=null;
        }
        if((local.equals("Track")||local.equals("trkseg")||local.equals("rte")) && track!=null){
            if(!track.isEmpty())segments.add(track);
            track=null;
        }
        if(buffer==null || !(local.equals("coordinates") || local.equals("coord")))return;
        String raw=buffer.toString();buffer=null;
        if(local.equals("coord")){
            if(track!=null)add(track,raw.trim().split("\\s+"));
        }else{
            List<double[]> points=new ArrayList<>();
            StringTokenizer tokens=new StringTokenizer(raw);
            while(tokens.hasMoreTokens())add(points,tokens.nextToken().split(","));
            if(!points.isEmpty())segments.add(points);
        }
    }
    private void add(List<double[]> points,String[] parts)throws SAXException{
        if(parts.length<2||parts[0]==null||parts[1]==null)return;
        try{
            double x=Double.parseDouble(parts[0]),y=Double.parseDouble(parts[1]);
            if(Math.abs(x)<=180 && Math.abs(y)<=90){
                if(++count>200000)throw new SAXException("Too many points");
                points.add(new double[]{x,y});
            }
        }catch(NumberFormatException ignored){}
    }
}
