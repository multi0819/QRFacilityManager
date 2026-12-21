package kr.facilitypro.manager;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.webkit.*;
import android.print.*;
import android.provider.Settings;
import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.json.*;

public class MainActivity extends Activity {
 WebView web; WebView printWeb; boolean pageLoaded=false; ValueCallback<Uri[]> chooser; String pendingText; String pendingName;
 File file(){return new File(getFilesDir(),"facility-data.json");}
 @Override public void onCreate(Bundle b){super.onCreate(b);
  applyTheme(false);
  web=new WebView(this); setContentView(web);
  WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setTextZoom(100);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);
  web.addJavascriptInterface(new Bridge(),"Native");
  web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,String url){return true;}@Override public void onPageFinished(WebView v,String url){pageLoaded=true;openScheduleIfRequested();}});
  web.setWebChromeClient(new WebChromeClient(){
   @Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> cb,FileChooserParams p){if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;try{startActivityForResult(p.createIntent(),11);}catch(Exception e){chooser=null;cb.onReceiveValue(null);}return true;}
   @Override public boolean onJsAlert(WebView v,String u,String m,JsResult r){new AlertDialog.Builder(MainActivity.this).setMessage(m).setPositiveButton("확인",(d,x)->r.confirm()).setOnCancelListener(d->r.cancel()).show();return true;}
   @Override public boolean onJsConfirm(WebView v,String u,String m,JsResult r){new AlertDialog.Builder(MainActivity.this).setMessage(m).setPositiveButton("확인",(d,x)->r.confirm()).setNegativeButton("취소",(d,x)->r.cancel()).setOnCancelListener(d->r.cancel()).show();return true;}
  });web.loadUrl("file:///android_asset/index.html");ReminderReceiver.channel(this);ReminderReceiver.checkAsync(this);if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!ReminderReceiver.prefs(this).getBoolean("asked",false)){ReminderReceiver.prefs(this).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},41);}
 }
 void openScheduleIfRequested(){if(pageLoaded&&getIntent().getBooleanExtra("openSchedule",false)){getIntent().removeExtra("openSchedule");web.evaluateJavascript("setScheduleFilter('도래')",null);}}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);openScheduleIfRequested();}
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==41&&ReminderReceiver.allowed(this)){ReminderReceiver.checkAsync(this);}}
 void enableReminderSettings(){ReminderReceiver.channel(this);if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},41);return;}Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());startActivity(i);}
 void printReport(String name,String html){if(printWeb!=null)printWeb.destroy();printWeb=new WebView(this);printWeb.getSettings().setJavaScriptEnabled(false);printWeb.setWebViewClient(new WebViewClient(){boolean printed=false;@Override public void onPageFinished(WebView v,String url){if(printed)return;printed=true;try{PrintManager m=(PrintManager)getSystemService(PRINT_SERVICE);if(m==null)throw new Exception();m.print(name,v.createPrintDocumentAdapter(name),new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape()).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build());}catch(Exception e){js("toast","인쇄 기능을 열 수 없습니다.");}}});printWeb.loadDataWithBaseURL(null,html,"text/html","UTF-8",null);}
 void applyTheme(boolean dark){int c=dark?Color.rgb(27,38,54):Color.WHITE;getWindow().setStatusBarColor(c);getWindow().setNavigationBarColor(c);getWindow().getDecorView().setSystemUiVisibility(dark?0:android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);}
 class Bridge {
  @JavascriptInterface public void setTheme(boolean dark){runOnUiThread(()->applyTheme(dark));}
  @JavascriptInterface public synchronized String load(){try{return read(new FileInputStream(file()),80*1024*1024);}catch(Exception e){return "";}}
  @JavascriptInterface public synchronized boolean save(String data){try{new JSONObject(data);File temp=new File(getFilesDir(),"facility-data.tmp");try(FileOutputStream out=new FileOutputStream(temp)){out.write(data.getBytes(StandardCharsets.UTF_8));out.getFD().sync();}boolean ok=temp.renameTo(file());if(ok)ReminderReceiver.checkAsync(MainActivity.this);return ok;}catch(Exception e){return false;}}
  @JavascriptInterface public void exportFile(String name,String content,String mime){runOnUiThread(()->{pendingText=content;pendingName=name;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(mime);i.putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(i,12);});}
  @JavascriptInterface public void printReport(String name,String html){runOnUiThread(()->MainActivity.this.printReport(name,html));}
  @JavascriptInterface public void enableReminders(){runOnUiThread(()->enableReminderSettings());}
  @JavascriptInterface public void testReminder(){runOnUiThread(()->{if(ReminderReceiver.test(MainActivity.this))js("toast","테스트 알림을 보냈습니다.");else{js("toast","알림 권한을 허용하세요.");enableReminderSettings();}});}
  @JavascriptInterface public void exit(){runOnUiThread(()->finish());}
  @JavascriptInterface public void importFile(){runOnUiThread(()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");startActivityForResult(i,13);});}
 }
 static String read(InputStream in,int max)throws Exception{try(InputStream a=in;ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=a.read(buf))!=-1){if(b.size()+n>max)throw new IOException("파일 용량 초과");b.write(buf,0,n);}return b.toString("UTF-8");}}
 void js(String method,String data){web.evaluateJavascript(method+"("+JSONObject.quote(data)+")",null);}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
  if(request==11){if(chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));chooser=null;}return;}
  if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();
  if(request==12){try(OutputStream o=getContentResolver().openOutputStream(u)){o.write(pendingText.getBytes(StandardCharsets.UTF_8));js("toast","저장 완료: "+pendingName);}catch(Exception e){js("toast","저장 실패");}finally{pendingText=null;}return;}
  if(request==13){new Thread(()->{try{String name="";try(android.database.Cursor c=getContentResolver().query(u,null,null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(c.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME));}
  String content;if(name.toLowerCase(Locale.ROOT).endsWith(".xlsx"))content=xlsx(getContentResolver().openInputStream(u));else content=read(getContentResolver().openInputStream(u),80*1024*1024);
  String text=content;runOnUiThread(()->js("receiveImport",text));}catch(Exception e){runOnUiThread(()->js("toast","불러오기 실패: "+e.getMessage()));}}).start();}
 }
 static Document xml(String s)throws Exception{DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);return f.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8)));}
 static String xlsx(InputStream input)throws Exception{
  Map<String,String> parts=new HashMap<>();try(ZipInputStream z=new ZipInputStream(input)){ZipEntry e;int total=0;while((e=z.getNextEntry())!=null){String n=e.getName();if(n.equals("xl/sharedStrings.xml")||n.matches("xl/worksheets/sheet[0-9]+.xml")){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int k;while((k=z.read(buf))!=-1){total+=k;if(total>30*1024*1024)throw new IOException("엑셀 용량 초과");b.write(buf,0,k);}parts.put(n,b.toString("UTF-8"));}z.closeEntry();}}
  ArrayList<String> strings=new ArrayList<>();if(parts.containsKey("xl/sharedStrings.xml")){NodeList si=xml(parts.get("xl/sharedStrings.xml")).getElementsByTagName("si");for(int i=0;i<si.getLength();i++)strings.add(si.item(i).getTextContent());}
  String sheet=parts.get("xl/worksheets/sheet1.xml");if(sheet==null)throw new IOException("첫 번째 시트 없음");NodeList rows=xml(sheet).getElementsByTagName("row");StringBuilder csv=new StringBuilder();
  for(int i=0;i<rows.getLength();i++){NodeList cells=((Element)rows.item(i)).getElementsByTagName("c");int col=0;for(int j=0;j<cells.getLength();j++){Element c=(Element)cells.item(j);String ref=c.getAttribute("r");int idx=0;for(int k=0;k<ref.length()&&Character.isLetter(ref.charAt(k));k++)idx=idx*26+(ref.charAt(k)-'A'+1);idx=Math.max(1,idx);while(col<idx-1){csv.append(',');col++;}String t=c.getAttribute("t"),v="";NodeList vv=c.getElementsByTagName("v");if(vv.getLength()>0)v=vv.item(0).getTextContent();if("s".equals(t)&&!v.isEmpty())v=strings.get(Integer.parseInt(v));if("inlineStr".equals(t)){NodeList is=c.getElementsByTagName("is");if(is.getLength()>0)v=is.item(0).getTextContent();}csv.append('"').append(v.replace("\"","\"\"")).append('"').append(',');col++;}if(col>0)csv.setLength(csv.length()-1);csv.append('\n');}return csv.toString();
 }
 @Override public void onBackPressed(){web.evaluateJavascript("goBack()",null);}
}
