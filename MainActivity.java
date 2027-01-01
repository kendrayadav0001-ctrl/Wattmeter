package com.kendra.watt;
import android.app.*; import android.content.*; import android.graphics.*; import android.os.*;
import android.view.*; import android.widget.*;

public class MainActivity extends Activity {
  static final double RATED_MAH = 7000, MAX_W = 68;
  static final int RED = 0xFFFF2D3F, GREY = 0xFF9A9A9A;
  final Handler h = new Handler(Looper.getMainLooper());
  Gauge gauge; TextView advice, stats, limitText; boolean micro;
  final Runnable tick = new Runnable() { public void run() { update(); h.postDelayed(this, 1000); } };

  int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
  TextView text(LinearLayout p, int size, int color) {
    TextView t = new TextView(this); t.setTextSize(size); t.setTextColor(color);
    t.setPadding(0, dp(8), 0, dp(8)); p.addView(t); return t;
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().setStatusBarColor(Color.BLACK); getWindow().setNavigationBarColor(Color.BLACK);
    LinearLayout root = new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(24), dp(24), dp(24), dp(24));
    text(root, 22, Color.WHITE).setText("Watt Meter");
    gauge = new Gauge(this); root.addView(gauge, -1, dp(300));
    advice = text(root, 20, RED);
    stats = text(root, 16, Color.WHITE); stats.setLineSpacing(dp(10), 1);
    limitText = text(root, 16, GREY);
    SharedPreferences sp = getSharedPreferences("s", 0);
    SeekBar bar = new SeekBar(this); bar.setMax(40); bar.setProgress(sp.getInt("limit", 80) - 60);
    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
    bar.setThumbTintList(android.content.res.ColorStateList.valueOf(RED));
    root.addView(bar);
    bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar s, int v, boolean u) { sp.edit().putInt("limit", v + 60).apply(); update(); }
      public void onStartTrackingTouch(SeekBar s) {} public void onStopTrackingTouch(SeekBar s) {}
    });
    Button start = new Button(this); start.setText("Start charge alarm"); start.setBackgroundColor(RED); start.setTextColor(Color.WHITE);
    root.addView(start);
    start.setOnClickListener(v -> { startForegroundService(new Intent(this, Guard.class)); Toast.makeText(this, "Charge alarm is on", 0).show(); });
    ScrollView sv = new ScrollView(this); sv.setBackgroundColor(Color.BLACK); sv.addView(root); setContentView(sv);
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
  }
  protected void onResume() { super.onResume(); h.post(tick); }
  protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

  void update() {
    if (limitText == null) return;
    Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    BatteryManager bm = getSystemService(BatteryManager.class);
    int level = i.getIntExtra("level", 0) * 100 / i.getIntExtra("scale", 100);
    boolean plugged = i.getIntExtra("plugged", 0) != 0;
    double volts = i.getIntExtra("voltage", 0) / 1000.0, temp = i.getIntExtra("temperature", 0) / 10.0;
    long raw = Math.abs((long) bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW));
    if (raw > 20000) micro = true;
    double amps = raw / (micro ? 1e6 : 1e3), watts = amps * volts;
    if (raw > 100000000) { amps = 0; watts = 0; }
    int limit = getSharedPreferences("s", 0).getInt("limit", 80);
    gauge.watts = watts; gauge.sub = level + "%  " + (plugged ? "plugged in" : "on battery"); gauge.invalidate();
    advice.setText(temp >= 42 ? "Too hot. Unplug now." : plugged && level >= limit ? "Unplug the charger now." : plugged ? "Charging. Stop at " + limit + "%." : level <= 20 ? "Plug in soon." : "No need to charge yet.");
    long uah = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
    String cap = "Not reported";
    if (uah > 0 && level >= 20) { double full = uah / 1000.0 / (level / 100.0); cap = Math.round(full) + " mAh (" + Math.round(full / RATED_MAH * 100) + "%)"; }
    int cycles = i.getIntExtra("android.os.extra.CYCLE_COUNT", -1);
    int hl = i.getIntExtra("health", 1);
    String health = hl == 2 ? "Good" : hl == 3 ? "Overheating" : hl == 4 ? "Dead" : hl == 5 ? "Over voltage" : hl == 7 ? "Cold" : "Unknown";
    stats.setText(String.format("Condition: %s\nEstimated capacity: %s\nCharge cycles: %s\nTemperature: %.1f °C\nVoltage: %.2f V\nCurrent: %.2f A", health, cap, cycles < 0 ? "Not reported" : cycles, temp, volts, amps));
    limitText.setText("Alarm at " + limit + "%");
  }

  static class Gauge extends View {
    double watts; String sub = ""; final Paint p = new Paint(1);
    Gauge(Context c) { super(c); }
    protected void onDraw(Canvas c) {
      float w = getWidth(), hh = getHeight(), r = Math.min(w, hh) / 2 - 30, x = w / 2, y = hh / 2;
      RectF o = new RectF(x - r, y - r, x + r, y + r);
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(34); p.setStrokeCap(Paint.Cap.ROUND);
      p.setColor(0xFF2A0A0D); c.drawArc(o, 135, 270, false, p);
      p.setColor(RED); c.drawArc(o, 135, (float) (270 * Math.min(watts / MAX_W, 1)), false, p);
      p.setStyle(Paint.Style.FILL); p.setTextAlign(Paint.Align.CENTER); p.setColor(Color.WHITE);
      p.setTextSize(r * .42f); c.drawText(String.format("%.1f W", watts), x, y + r * .08f, p);
      p.setTextSize(r * .13f); p.setColor(GREY); c.drawText(sub, x, y + r * .4f, p);
    }
  }
}
