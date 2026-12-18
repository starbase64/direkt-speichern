package de.ttn.drucken;
import android.content.Context;
import java.io.*;
import java.util.regex.*;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.*;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;
import com.tom_roush.pdfbox.text.PDFTextStripper;
final class PdfInfo {
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{N}]+(?:['’\\-][\\p{L}\\p{N}]+)*");
    static long words(String text){Matcher m=WORD.matcher(text);long n=0;while(m.find())n++;return n;}
    static File append(Context app,File input,int count,boolean[] selected,String title,String pages,String words)throws IOException{
        PDFBoxResourceLoader.init(app);
        File out=File.createTempFile("info-", ".pdf",app.getCacheDir());
        try(PDDocument doc=PDDocument.load(input)){
            long total=0;
            if(selected[1]){
                if(!doc.getCurrentAccessPermission().canExtractContent())throw new IOException("Text extraction unavailable");
                PDFTextStripper reader=new PDFTextStripper();
                for(int i=1;i<=count;i++){reader.setStartPage(i);reader.setEndPage(i);total+=words(reader.getText(doc));}
            }
            PDPage page=new PDPage();doc.addPage(page);
            try(PDPageContentStream stream=new PDPageContentStream(doc,page)){
                stream.beginText();stream.setFont(PDType1Font.HELVETICA,16);stream.setLeading(28);stream.newLineAtOffset(45,730);
                stream.showText(title);if(selected[0]){stream.newLine();stream.showText(pages+": "+count);}
                if(selected[1]){stream.newLine();stream.showText(words+": "+total);}stream.endText();
            }
            doc.save(out);return out;
        }catch(IOException|RuntimeException e){out.delete();throw e;}
    }
}