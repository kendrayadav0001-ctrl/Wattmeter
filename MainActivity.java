package com.kendra.watt;
import android.app.*; import android.content.*; import android.content.res.ColorStateList;
import android.graphics.*; import android.graphics.drawable.GradientDrawable; import android.os.*;
import android.view.*; import android.widget.*;

public class MainActivity extends Activity {
  static final double RATED_MAH = 7000, MAX_W = 68;
  static final int RED = 0xFFFF3347, GREY = 0xFF8E8A8B, CARD = 0xFF171113;
  final Handler h = new Handler(Looper.getMainLooper());
  final TextView[] v = new TextView[6];
  Gauge gauge; TextView advice, limitText; Button button; boolean micro; double peak;
  final Runnable tick = new Runnable() { public void run() { update(); h.postDelayed(this, 1000); } };

  int dp(int n) { return (int) (n * getResources().getDisplayMetrics().density); }
  GradientDrawable box(int color) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(18)); return g; }
  TextView text(LinearLayout p, String s, int size, int color) {
    TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); p.addView(t, -1, -2); return t;
  }
  LinearLayout column(int pad) { LinearLayout l = new LinearLayout(this); l.setOrientation(1); l.setPadding(dp(pad), dp(pad), dp(pad), dp(pad)); return l; }
  void add(LinearLayout p, View child, int height) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, height); lp.topMargin = dp(10); p.addView(child, lp);
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().setStatusBarColor(Color.BLACK); getWindow().setNavigationBarColor(Color.BLACK);
    LinearLayout root = column(16);
    gauge = new Gauge(this); add(root, gauge, dp(270));
    advice = text(new LinearLayout(this), "", 18, Color.WHITE);
    ((ViewGroup) advice.getParent()).removeView(advice);
    advice.setGravity(Gravity.CENTER); advice.setPadding(dp(12), dp(14), dp(12), dp(14)); add(root, advice, -2);

    String[] names = {"Health", "Capacity (est.)", "Temperature", "Charge cycles", "Voltage", "Current"};
    LinearLayout row = null;
    for (int n = 0; n < 6; n++) {
      if (n % 2 == 0) { row = new LinearLayout(this); add(root, row, -2); }
      LinearLayout card = column(14); card.setBackground(box(CARD));
      text(card, names[n], 13, GREY); v[n] = text(card, "", 20, Color.WHITE);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); if (n % 2 == 1) lp.leftMargin = dp(10);
      row.addView(card, lp);
    }

    SharedPreferences sp = getSharedPreferences("s", 0);
    LinearLayout lim = column(14); lim.setBackground(box(CARD)); add(root, lim, -2);
    limitText = text(lim, "", 16, Color.WHITE);
    SeekBar bar = new SeekBar(this); bar.setMax(40); bar.setProgress(sp.getInt("limit", 80) - 60);
    bar.setProgressTintList(ColorStateList.valueOf(RED)); bar.setThumbTintList(ColorStateList.valueOf(RED));
    add(lim, bar, dp(40));
    bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar s, int p, boolean u) { sp.edit().putInt("limit", p + 60).apply(); update(); }
      public void onStartTrackingTouch(SeekBar s) {} public void onStopTrackingTouch(SeekBar s) {}
    });

    button = new Button(this); button.setAllCaps(false); button.setTextSize(17); button.setTextColor(Color.WHITE);
    button.setOnClickListener(x -> {
      Intent s = new Intent(this, Guard.class);
      if (running()) stopService(s); else startForegroundService(s);
      h.postDelayed(this::update, 200);
    });
    add(root, button, dp(58));
    ScrollView sv = new ScrollView(this); sv.setBackgroundColor(Color.BLACK); sv.addView(root); setContentView(sv);
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
  }
  protected void onResume() { super.onResume(); h.post(tick); }
  protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

  boolean running() {
    for (ActivityManager.RunningServiceInfo s : getSystemService(ActivityManager.class).getRunningServices(50))
      if (Guard.class.getName().equals(s.service.getClassName())) return true;
    return false;
  }

  void update() {
    if (button == null) return;
    Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    BatteryManager bm = getSystemService(BatteryManager.class);
    int level = i.getIntExtra("level", 0) * 100 / i.getIntExtra("scale", 100);
    boolean plugged = i.getIntExtra("plugged", 0) != 0;
    double volts = i.getIntExtra("voltage", 0) / 1000.0, temp = i.getIntExtra("temperature", 0) / 10.0;
    long raw = Math.abs((long) bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW));
    if (raw > 100000000) raw = 0;
    if (raw > 20000) micro = true;
    double amps = raw / (micro ? 1e6 : 1e3), watts = amps * volts;
    peak = plugged ? Math.max(peak, watts) : 0;
    int limit = getSharedPreferences("s", 0).getInt("limit", 80);

    gauge.watts = watts; gauge.level = level;
    gauge.sub = plugged ? String.format("charging, peak %.1f W", peak) : "battery drain";
    gauge.invalidate();

    boolean urgent = temp >= 42 || (plugged && level >= limit);
    advice.setText(temp >= 42 ? "Too hot. Unplug now." : urgent ? "Unplug your charger now" : plugged ? (limit - level) + "% to go until your limit" : level <= 20 ? "Battery low. Plug in soon." : "No need to charge yet");
    advice.setBackground(box(urgent ? RED : CARD));

    long uah = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
    int hl = i.getIntExtra("health", 1), cycles = i.getIntExtra("android.os.extra.CYCLE_COUNT", -1);
    v[0].setText(hl == 2 ? "Good" : hl == 3 ? "Overheating" : hl == 4 ? "Dead" : hl == 5 ? "Over voltage" : hl == 7 ? "Cold" : "Unknown");
    v[1].setText(uah > 0 && level >= 20 ? Math.round(uah / 10.0 / level) + " mAh" : "Not available");
    v[2].setText(String.format("%.1f °C", temp));
    v[3].setText(cycles < 0 ? "Not available" : "" + cycles);
    v[4].setText(String.format("%.2f V", volts));
    v[5].setText(String.format("%.2f A", amps));

    boolean on = running();
    limitText.setText("Alert me at " + limit + "%");
    button.setText(on ? "Alarm is on. Tap to stop" : "Turn on charge alarm");
    button.setBackground(box(on ? 0xFF4A141B : RED));
  }

  static class Gauge extends View {
    double watts; float shown; int level; String sub = ""; final Paint p = new Paint(1);
    Gauge(Context c) { super(c); }
    protected void onDraw(Canvas c) {
      float d = getResources().getDisplayMetrics().density, x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) - 14 * d;
      float target = (float) Math.min(watts / MAX_W, 1);
      shown += (target - shown) * .15f;
      RectF o = new RectF(x - r, y - r, x + r, y + r);
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(18 * d); p.setStrokeCap(Paint.Cap.ROUND);
      p.setColor(0xFF2A0D11); c.drawArc(o, 135, 270, false, p);
      p.setColor(RED); c.drawArc(o, 135, 270 * shown, false, p);
      p.setStyle(Paint.Style.FILL); p.setTextAlign(Paint.Align.CENTER);
      p.setColor(Color.WHITE); p.setFakeBoldText(true); p.setTextSize(r * .52f); c.drawText(String.format("%.1f", watts), x, y + r * .08f, p);
      p.setFakeBoldText(false); p.setColor(GREY); p.setTextSize(r * .13f); c.drawText("watts", x, y + r * .27f, p);
      c.drawText(sub, x, y + r * .48f, p);
      p.setColor(RED); p.setFakeBoldText(true); p.setTextSize(r * .22f); c.drawText(level + "%", x, y + r * .86f, p);
      p.setFakeBoldText(false);
      if (Math.abs(target - shown) > .002f) postInvalidateOnAnimation();
    }
  }
}
