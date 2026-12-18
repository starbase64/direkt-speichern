import java.io.*;
import java.nio.file.*;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.builder.DexBuilder;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import brut.androlib.src.SmaliBuilder;
class AssembleDex {
 public static void main(String[] args) throws Exception {
  File root=new File(args[0]);
  DexBuilder dex=new DexBuilder(new Opcodes(27,-1));
  SmaliBuilder smali=new SmaliBuilder(root,27);
  try(var paths=Files.walk(root.toPath())) {
   for(Path p:paths.filter(p->p.toString().endsWith(".smali")).sorted().toList())
    smali.buildFile(root.toPath().relativize(p).toString(),dex);
  }
  dex.writeTo(new FileDataStore(new File(args[1])));
  System.out.println("DEX written: "+args[1]);
 }
}
