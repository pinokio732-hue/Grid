package com.grid.team;

import android.app.*;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.IBinder;

public class GridMediaService extends Service {
    private MediaSession session;
    private boolean playing;
    private String title="GRID Audio";
    private static final int ID=8217;
    private static final String CHANNEL="grid_media_v17";
    @Override public void onCreate(){
        super.onCreate();
        NotificationChannel c=new NotificationChannel(CHANNEL,"GRID Music",NotificationManager.IMPORTANCE_LOW);
        c.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        getSystemService(NotificationManager.class).createNotificationChannel(c);
        session=new MediaSession(this,"GRID Audio");
        session.setPlaybackToLocal(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build());
        session.setSessionActivity(PendingIntent.getActivity(this,ID,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){if(!playing)command("play");}
            @Override public void onPause(){if(playing)command("play");}
            @Override public void onSeekTo(long pos){MainActivity.mediaSeek(pos);}
            @Override public void onSkipToNext(){command("next");}
            @Override public void onSkipToPrevious(){command("prev");}
        });
    }
    private void command(String cmd){if(!MainActivity.widgetCommand(cmd))stopSelf();}
    private PendingIntent action(String cmd,int id){return PendingIntent.getService(this,id,new Intent(this,GridMediaService.class).setAction(cmd),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i==null){stopSelf();return START_NOT_STICKY;}
        if(!"sync".equals(i.getAction())){command(i.getAction());return START_NOT_STICKY;}
        playing=i.getBooleanExtra("playing",false);title=i.getStringExtra("title");if(title==null||title.trim().isEmpty())title="GRID Audio";
        long duration=i.getLongExtra("duration",0),position=i.getLongExtra("position",-1);
        session.setMetadata(new MediaMetadata.Builder().putLong(MediaMetadata.METADATA_KEY_DURATION,duration>0?duration:-1).putString(MediaMetadata.METADATA_KEY_TITLE,title).putString(MediaMetadata.METADATA_KEY_ARTIST,"GRID Audio").build());
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|(duration>0?PlaybackState.ACTION_SEEK_TO:0)).setState(playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,duration>0?Math.max(0,Math.min(duration,position)):PlaybackState.PLAYBACK_POSITION_UNKNOWN,playing?1f:0f).build());
        session.setActive(true);
        Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText("GRID Audio").setContentIntent(session.getController().getSessionActivity()).setVisibility(Notification.VISIBILITY_PUBLIC).setOnlyAlertOnce(true).setOngoing(playing).setCategory(Notification.CATEGORY_TRANSPORT)
          .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous,"Previous",action("prev",8218)).build())
          .addAction(new Notification.Action.Builder(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing?"Pause":"Play",action("play",8219)).build())
          .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next,"Next",action("next",8220)).build())
          .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2)).build();
        if(playing)startForeground(ID,n);else{stopForeground(STOP_FOREGROUND_DETACH);getSystemService(NotificationManager.class).notify(ID,n);}
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){session.release();stopForeground(STOP_FOREGROUND_REMOVE);getSystemService(NotificationManager.class).cancel(ID);super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
