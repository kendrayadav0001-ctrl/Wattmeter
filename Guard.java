package com.kendra.watt;
import android.app.*; import android.content.*; import android.media.*; import android.os.*;

public class Guard extends Service {
  boolean done, hot;
  final BroadcastReceiver rx = new BroadcastReceiver() {
    public void onReceive(Context c, Intent i) {
      int level = i.getIntExtra("level", 0) * 100 / i.getIntExtra("scale", 100);
      boolean plugged = i.getIntExtra("plugged", 0) != 0;
      int limit = getSharedPreferences("s", 0).getInt("limit", 80);
      if (!plugged) { done = false; hot = false; return; }
      if (level >= limit && !done) { done = true; alert("Battery at " + level + "%. Unplug the charger.", 2); }
      if (i.getIntExtra("temperature", 0) >= 420 && !hot) { hot = true; alert("Phone is too hot. Unplug it.", 3); }
    }
  };
  Notification note(String ch, String msg) {
    return new Notification.Builder(this, ch).setSmallIcon(android.R.drawable.ic_lock_idle_charging).setContentTitle("Watt Meter").setContentText(msg)
      .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)).build();
  }
  void alert(String msg, int id) { getSystemService(NotificationManager.class).notify(id, note("alarm", msg)); }
  public void onCreate() {
    NotificationManager n = getSystemService(NotificationManager.class);
    n.createNotificationChannel(new NotificationChannel("run", "Monitoring", NotificationManager.IMPORTANCE_LOW));
    NotificationChannel a = new NotificationChannel("alarm", "Charge alarm", NotificationManager.IMPORTANCE_HIGH);
    a.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
    a.enableVibration(true); n.createNotificationChannel(a);
    startForeground(1, note("run", "Watching your charge"));
    registerReceiver(rx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
  }
  public void onDestroy() { unregisterReceiver(rx); }
  public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }
  public IBinder onBind(Intent i) { return null; }
}
