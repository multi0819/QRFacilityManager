package kr.facilitypro.manager;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

public class ReminderReceiver extends BroadcastReceiver {
 static final String CHANNEL="facility_due", ACTION="kr.facilitypro.manager.DUE_CHECK";
 static final int ID=701;
 static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("reminders",Context.MODE_PRIVATE);}
 static void channel(Context c){
  NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
  if(nm!=null){NotificationChannel ch=new NotificationChannel(CHANNEL,"설비 점검 및 정비 일정",NotificationManager.IMPORTANCE_HIGH);ch.setDescription("점검 도래 및 기한 초과 작업 알림");nm.createNotificationChannel(ch);}
 }
 static boolean allowed(Context c){NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);return nm!=null&&nm.areNotificationsEnabled()&&(Build.VERSION.SDK_INT<33||c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED);}
 static boolean afterMorning(){return Calendar.getInstance().get(Calendar.HOUR_OF_DAY)>=9;}
 static String today(){return new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());}
 static void schedule(Context c){
  try{AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(am==null)return;
   Calendar at=Calendar.getInstance();at.set(Calendar.HOUR_OF_DAY,9);at.set(Calendar.MINUTE,0);at.set(Calendar.SECOND,0);at.set(Calendar.MILLISECOND,0);if(at.getTimeInMillis()<=System.currentTimeMillis())at.add(Calendar.DATE,1);
   Intent i=new Intent(c,ReminderReceiver.class).setAction(ACTION);
   PendingIntent pi=PendingIntent.getBroadcast(c,702,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
   am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.getTimeInMillis(),pi);
  }catch(Exception ignored){}
 }
 static void checkAsync(Context c){Context app=c.getApplicationContext();schedule(app);new Thread(()->{if(afterMorning())notifyDue(app);else cancelDue(app);}).start();}
 static void cancelDue(Context c){NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm!=null)nm.cancel(ID);}
 static boolean activeDue(Context c){NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm!=null)for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications())if(n.getId()==ID)return true;return false;}
 static void send(Context c,String title,String msg,int n,int id,boolean quiet){
  if(!allowed(c))return;channel(c);
  Intent i=new Intent(c,MainActivity.class).putExtra("openSchedule",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent pi=PendingIntent.getActivity(c,703,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification notification=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(title).setContentText(msg).setStyle(new Notification.BigTextStyle().bigText(msg)).setAutoCancel(true).setOnlyAlertOnce(quiet).setNumber(n).setContentIntent(pi).build();
  NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm!=null)nm.notify(id,notification);
 }
 static boolean test(Context c){if(!allowed(c))return false;send(c,"설비관리 알림 테스트","점검일 및 미완료 작업 알림이 활성화되어 있습니다.",1,704,false);return true;}
 static synchronized void notifyDue(Context c){
  if(!allowed(c))return;
  try{
   JSONObject data=new JSONObject(MainActivity.read(new FileInputStream(new File(c.getFilesDir(),"facility-data.json")),80*1024*1024));
   JSONArray assets=data.optJSONArray("assets"),records=data.optJSONArray("records");if(assets==null||records==null)return;
   String now=today();Map<String,String> names=new HashMap<>();ArrayList<String> labels=new ArrayList<>(),keys=new ArrayList<>();Set<String> linkedInspections=new HashSet<>();
   for(int i=0;i<assets.length();i++){JSONObject a=assets.optJSONObject(i);if(a!=null)names.put(a.optString("id"),a.optString("name","장비"));}
   for(int i=0;i<records.length();i++){JSONObject r=records.optJSONObject(i);if(r==null)continue;String st=r.optString("progress"),aid=r.optString("assetId");if(st.isEmpty()||st.equals("완료")||!names.containsKey(aid))continue;
    String date=r.optString("deadline");String type=r.optString("type"),status=r.optString("status");
    if(date.isEmpty()&&(type.equals("고장")||status.equals("주의")||status.equals("고장")))date=r.optString("date");
    if(date.isEmpty())continue;if(type.equals("점검"))linkedInspections.add(aid+"|"+date);
    if(date.compareTo(now)<=0&&!date.equals(r.optString("reminderMutedDate"))){keys.add("r:"+r.optString("id")+":"+date);labels.add(names.get(aid)+" · "+r.optString("title","미완료 작업"));}
   }
   for(int i=0;i<assets.length();i++){JSONObject a=assets.optJSONObject(i);if(a==null)continue;String date=a.optString("due"),aid=a.optString("id");if(!date.isEmpty()&&date.compareTo(now)<=0&&!linkedInspections.contains(aid+"|"+date)&&!date.equals(a.optString("reminderMutedDate"))){keys.add("a:"+aid+":"+date);labels.add(a.optString("name","장비")+" · 정기점검");}}
   if(keys.isEmpty()){NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm!=null)nm.cancel(ID);prefs(c).edit().remove("last_notice").apply();return;}
   Collections.sort(keys);String sig=now+"|"+String.join(",",keys),old=prefs(c).getString("last_notice","");if(sig.equals(old))return;
   boolean quiet=old.startsWith(now+"|")&&new HashSet<>(Arrays.asList(old.substring(now.length()+1).split(","))).containsAll(keys);
   StringBuilder msg=new StringBuilder();for(int i=0;i<Math.min(5,labels.size());i++){if(i>0)msg.append("\n");msg.append(labels.get(i));}if(labels.size()>5)msg.append("\n외 ").append(labels.size()-5).append("건");
   if(!quiet||activeDue(c))send(c,"점검·정비 도래 "+keys.size()+"건",msg.toString(),keys.size(),ID,quiet);prefs(c).edit().putString("last_notice",sig).apply();
  }catch(Exception ignored){}
 }
 @Override public void onReceive(Context c,Intent i){final PendingResult result=goAsync();final Context app=c.getApplicationContext();new Thread(()->{try{schedule(app);if(ACTION.equals(i.getAction())||afterMorning())notifyDue(app);}finally{result.finish();}}).start();}
}
