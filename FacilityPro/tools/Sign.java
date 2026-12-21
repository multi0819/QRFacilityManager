import com.android.apksig.*;
import java.io.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
class Sign {
 public static void main(String[] a)throws Exception {
  if(a[0].equals("verify")){ApkVerifier.Result r=new ApkVerifier.Builder(new File(a[1])).build().verify();System.out.println("verified="+r.isVerified()+" v2="+r.isVerifiedUsingV2Scheme()+" errors="+r.getErrors());if(!r.isVerified())System.exit(1);return;}
  char[] password=System.getenv("FACILITY_SIGN_PASSWORD").toCharArray();KeyStore ks=KeyStore.getInstance("PKCS12");try(FileInputStream in=new FileInputStream(a[1])){ks.load(in,password);}String alias="facilitypro";PrivateKey key=(PrivateKey)ks.getKey(alias,password);X509Certificate cert=(X509Certificate)ks.getCertificate(alias);
  ApkSigner.SignerConfig sc=new ApkSigner.SignerConfig.Builder("FacilityPro",key,Collections.singletonList(cert)).build();
  new ApkSigner.Builder(Collections.singletonList(sc)).setInputApk(new File(a[2])).setOutputApk(new File(a[3])).setMinSdkVersion(26).setV1SigningEnabled(true).setV2SigningEnabled(true).setV3SigningEnabled(true).build().sign();
 }
}
