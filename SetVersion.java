import java.io.File;
import java.nio.file.*;
import com.reandroid.apk.ApkModule;
class SetVersion {
 public static void main(String[] args)throws Exception {
  ApkModule apk=ApkModule.loadApkFile(new File(args[0]));
  var manifest=apk.getAndroidManifestBlock();
  manifest.setVersionCode(8);manifest.setVersionName("1.5.1-cellular-only");
  var receiver=manifest.getApplicationElement().newElement("receiver");
  receiver.getOrCreateAndroidAttribute("name",0x01010003).setValueAsString("com.stepanic.mobilephoneproxy.ResumeProxy");
  receiver.getOrCreateAndroidAttribute("exported",0x01010010).setValueAsBoolean(false);
  receiver.newElement("intent-filter").newElement("action").getOrCreateAndroidAttribute("name",0x01010003).setValueAsString("android.intent.action.MY_PACKAGE_REPLACED");
  // ApkModule write performs the recursive refresh/alignment needed by binary XML.
  File container = new File(args[1] + ".container.apk");
  apk.writeApk(container);
  try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(container)) {
   Files.write(Path.of(args[1]), zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readAllBytes());
  }
  container.delete();
  System.out.println("Manifest: "+manifest.getVersionName()+" code "+manifest.getVersionCode());
 }
}
