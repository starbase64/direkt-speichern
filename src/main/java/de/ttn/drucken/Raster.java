package de.ttn.drucken;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

final class Raster {
    // PWG Raster v2, sGray, 300 dpi A4. Encode one scan line at a time.
    static void convert(File pdf,File dest)throws IOException{
        final int width=2480,height=3508;
        try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(pdf,ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer doc=new PdfRenderer(fd);
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(dest)))){
            out.writeBytes("RaS2");
            for(int i=0;i<doc.getPageCount();i++)try(PdfRenderer.Page page=doc.openPage(i)){
                ByteBuffer h=ByteBuffer.allocate(1796);
                h.put("PwgRaster".getBytes(StandardCharsets.US_ASCII));
                h.putInt(276,300);h.putInt(280,300);h.putInt(340,1);
                h.putInt(352,595);h.putInt(356,842);h.putInt(372,width);h.putInt(376,height);
                h.putInt(384,8);h.putInt(388,8);h.putInt(392,width);h.putInt(400,18);
                h.putInt(420,1);h.putInt(452,doc.getPageCount());h.putInt(456,1);h.putInt(460,1);
                h.putInt(472,width);h.putInt(476,height);
                out.write(h.array());
                Bitmap band=Bitmap.createBitmap(width,64,Bitmap.Config.ARGB_8888);
                int[] rgb=new int[width];byte[] gray=new byte[width];
                float scale=Math.min((float)width/page.getWidth(),(float)height/page.getHeight());
                try{
                    for(int y=0;y<height;y+=64){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                        band.eraseColor(Color.WHITE);
                        Matrix matrix=new Matrix();matrix.setScale(scale,scale);
                        matrix.postTranslate((width-page.getWidth()*scale)/2,(height-page.getHeight()*scale)/2-y);
                        page.render(band,null,matrix,PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        for(int row=0;row<Math.min(64,height-y);row++){
                            band.getPixels(rgb,0,width,0,row,width,1);
                            for(int x=0;x<width;x++)gray[x]=(byte)((77*Color.red(rgb[x])+150*Color.green(rgb[x])+29*Color.blue(rgb[x]))>>8);
                            out.writeByte(0);
                            for(int x=0;x<width;){
                                int run=1;
                                while(run<128 && x+run<width && gray[x+run]==gray[x])run++;
                                if(run>1){out.writeByte(run-1);out.writeByte(gray[x]);x+=run;}
                                else{
                                    int start=x++;
                                    while(x<width && x-start<128 && (x+1==width || gray[x]!=gray[x+1]))x++;
                                    int n=x-start;out.writeByte(n==1?0:257-n);out.write(gray,start,n);
                                }
                            }
                        }
                    }
                }finally{band.recycle();}
            }
        }
    }
}
