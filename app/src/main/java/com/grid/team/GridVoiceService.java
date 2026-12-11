package com.grid.team;
import android.app.*;
import android.content.*;
import android.os.*;
import android.content.pm.ServiceInfo;
public class GridVoiceService extends Service {
 private PowerManager.WakeLock lock;
 private boolean talking=false;
 private static final int ID=8201;
 private PendingIntent action(String name,int code){return PendingIntent.getService(this,code,new Intent(this,GridVoiceService.class).setAction(name),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 private Notification notice(){return new Notification.Builder(this,"grid_voice")
 .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("GRID TEAM · RADIO")
 .setContentText(talking?"Microphone requested · tap STOP TALK":"Radio connected · experimental background")
 .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).setOnlyAlertOnce(true)
 .addAction(new Notification.Action.Builder(null,talking?"STOP TALK":"TALK",action("toggle",1)).build())
 .addAction(new Notification.Action.Builder(null,"DISCONNECT",action("disconnect",2)).build()).build();}
 @Override public void onCreate(){super.onCreate();getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("grid_voice","GRID voice radio",NotificationManager.IMPORTANCE_LOW));}
 @Override public int onStartCommand(Intent i,int flags,int id){String a=i==null?null:i.getAction();if("disconnect".equals(a)){MainActivity.voiceCommand("leave");stopSelf();return START_NOT_STICKY;}if("toggle".equals(a)){talking=!talking;MainActivity.voiceCommand(talking?"on":"off");getSystemService(NotificationManager.class).notify(ID,notice());return START_NOT_STICKY;}
 if(Build.VERSION.SDK_INT>=29)startForeground(ID,notice(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE|ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);else startForeground(ID,notice());
 if(lock==null){lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"GRID:Voice");lock.acquire();}return START_NOT_STICKY;}
 @Override public void onDestroy(){MainActivity.voiceCommand("off");if(lock!=null&&lock.isHeld())lock.release();super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
