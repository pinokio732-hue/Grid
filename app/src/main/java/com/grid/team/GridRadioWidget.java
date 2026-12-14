package com.grid.team;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

public class GridRadioWidget extends AppWidgetProvider {
    static final String ACTION="com.grid.team.WIDGET_RADIO";
    private static final Handler handler=new Handler(Looper.getMainLooper());
    private static final int[] ZONES={R.id.widget_seek_0,R.id.widget_seek_1,R.id.widget_seek_2,R.id.widget_seek_3,R.id.widget_seek_4,R.id.widget_seek_5,R.id.widget_seek_6,R.id.widget_seek_7,R.id.widget_seek_8,R.id.widget_seek_9,R.id.widget_seek_10,R.id.widget_seek_11,R.id.widget_seek_12,R.id.widget_seek_13,R.id.widget_seek_14,R.id.widget_seek_15,R.id.widget_seek_16,R.id.widget_seek_17,R.id.widget_seek_18,R.id.widget_seek_19,R.id.widget_seek_20};
    private static final Bitmap[] turbines=new Bitmap[12];
    private static Context app;
    private static int frame;
    private static boolean ticking;
    private static final long FRAME_MS=650L;
    private static final Runnable tick=new Runnable(){ public void run(){
        if(app==null){ticking=false;return;}
        AppWidgetManager m=AppWidgetManager.getInstance(app);
        int[] ids=m.getAppWidgetIds(new ComponentName(app,GridRadioWidget.class));
        SharedPreferences p=prefs(app);
        if(ids.length==0||!p.getBoolean("playing",false)){ticking=false;return;}
        PowerManager pm=(PowerManager)app.getSystemService(Context.POWER_SERVICE);
        if(pm!=null&&pm.isInteractive()){
            frame=(frame+1)%12;
            for(int id:ids){RemoteViews v=new RemoteViews(app.getPackageName(),R.layout.grid_radio_widget);decorate(app,v,p);m.partiallyUpdateAppWidget(id,v);}
        }
        handler.postDelayed(this,FRAME_MS);
    }};
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("widget_radio",0);}
    private static void animate(Context c){
        app=c.getApplicationContext();
        if(!prefs(c).getBoolean("playing",false)){handler.removeCallbacks(tick);ticking=false;return;}
        if(!ticking){ticking=true;handler.postDelayed(tick,FRAME_MS);}
    }
    private static int drawable(Context c,String name){return c.getResources().getIdentifier(name,"drawable",c.getPackageName());}
    private static Bitmap marker(Context c,int n,long pos,long duration){
        final int w=600,h=80;
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas cv=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        float x=30+(w-60)*(float)(Math.max(0,Math.min(duration,pos))/(double)duration);
        p.setStrokeWidth(3);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0x7794DAEC);cv.drawLine(4,h/2f,w-4,h/2f,p);
        p.setColor(0xff65dcff);cv.drawLine(4,h/2f,x,h/2f,p);
        p.setColor(0xe5102835);cv.drawOval(new RectF(x-29,3,x+29,h-3),p);
        p.setColor(0xff65dcff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);cv.drawOval(new RectF(x-29,3,x+29,h-3),p);p.setStyle(Paint.Style.FILL);
        if(turbines[n]==null)turbines[n]=BitmapFactory.decodeResource(c.getResources(),drawable(c,"grid_turbine_"+n));
        if(turbines[n]!=null){p.setColor(0xffffffff);cv.drawBitmap(turbines[n],null,new RectF(x-27,5,x+27,h-5),p);}
        return b;
    }
    private static void decorate(Context c,RemoteViews v,SharedPreferences p){
        boolean playing=p.getBoolean("playing",false);int n=playing?frame:0;
        v.setImageViewResource(R.id.widget_wave,drawable(c,"grid_wave_"+n));
        v.setImageViewResource(R.id.widget_neon,drawable(c,"grid_neon_"+n));
        v.setImageViewResource(R.id.widget_play,drawable(c,"grid_turbine_"+n));
        long duration=p.getLong("duration",0),position=p.getLong("position",-1);
        boolean seekable=duration>0&&position>=0;
        v.setTextViewText(R.id.widget_title,seekable?"GRID MUSIC":"GRID RADIO");
        v.setTextViewText(R.id.widget_live,playing&&!seekable?"● LIVE":"");
        v.setTextColor(R.id.widget_live,frame%4==0?0xff24985d:0xff51ffa0);
        v.setViewVisibility(R.id.widget_seek_marker,seekable?View.VISIBLE:View.GONE);
        v.setViewVisibility(R.id.widget_seek_zones,seekable?View.VISIBLE:View.GONE);
        if(seekable){
            // Extrapolate at most one sync interval; actual player updates every second.
            if(playing)position+=Math.max(0,Math.min(2000,SystemClock.elapsedRealtime()-p.getLong("stamp",0)));
            v.setImageViewBitmap(R.id.widget_seek_marker,marker(c,n,position,duration));
        }
    }
    static void refresh(Context c,String station,boolean playing){refresh(c,station,playing,-1,0);}
    static void refresh(Context c,String station,boolean playing,long position,long duration){
        SharedPreferences p=prefs(c);
        boolean changed=!p.contains("station") || !station.equals(p.getString("station",""))
                || playing!=p.getBoolean("playing",false) || duration!=p.getLong("duration",0)
                || (position>=0)!=(p.getLong("position",-1)>=0);
        long previous=p.getLong("position",-1), stamp=p.getLong("stamp",0);
        long now=SystemClock.elapsedRealtime();
        long expected=previous+(playing?Math.max(0,Math.min(2000,now-stamp)):0);
        boolean jumped=position>=0 && previous>=0 && Math.abs(position-expected)>1500;
        p.edit().putString("station",station).putBoolean("playing",playing).putLong("position",position).putLong("duration",duration).putLong("stamp",now).apply();
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        for(int id:m.getAppWidgetIds(new ComponentName(c,GridRadioWidget.class))){
            if(changed)render(c,m,id);
            else if(jumped||(!playing&&position!=previous)){
                RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.grid_radio_widget);
                decorate(c,v,p);m.partiallyUpdateAppWidget(id,v);
            }
        }
        animate(c);
    }
    static void render(Context c,AppWidgetManager m,int id){
        RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.grid_radio_widget);SharedPreferences p=prefs(c);
        v.setTextViewText(R.id.widget_station,p.getString("station","Open GRID").replaceFirst("^[\\s·•-]+", ""));decorate(c,v,p);
        int[] ids={R.id.widget_prev,R.id.widget_play,R.id.widget_next};String[] cmds={"prev","play","next"};
        for(int i=0;i<3;i++){Intent b=new Intent(c,GridRadioWidget.class).setAction(ACTION).putExtra("cmd",cmds[i]);v.setOnClickPendingIntent(ids[i],PendingIntent.getBroadcast(c,i,b,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));}
        for(int i=0;i<ZONES.length;i++){Intent b=new Intent(c,GridRadioWidget.class).setAction(ACTION).putExtra("cmd","seek").putExtra("step",i);v.setOnClickPendingIntent(ZONES[i],PendingIntent.getBroadcast(c,100+i,b,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));}
        Intent open=new Intent(c,MainActivity.class);PendingIntent openPi=PendingIntent.getActivity(c,9,open,PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.widget_title,openPi);v.setOnClickPendingIntent(R.id.widget_station,openPi);m.updateAppWidget(id,v);
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)render(c,m,id);animate(c);}
    @Override public void onDisabled(Context c){handler.removeCallbacks(tick);ticking=false;super.onDisabled(c);}
    @Override public void onReceive(Context c,Intent i){super.onReceive(c,i);if(!ACTION.equals(i.getAction()))return;
        String cmd=i.getStringExtra("cmd");
        if("seek".equals(cmd)){
            long duration=prefs(c).getLong("duration",0);int step=i.getIntExtra("step",-1);
            if(duration>0&&step>=0&&step<ZONES.length)MainActivity.mediaSeek(Math.min(duration,Math.round(duration*(step/20.0))));
            return;
        }
        if(MainActivity.widgetCommand(cmd))return;
        Intent open=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);try{c.startActivity(open);}catch(Exception ignored){}
    }
}
