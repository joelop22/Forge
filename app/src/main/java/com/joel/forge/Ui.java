package com.joel.forge;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

final class Ui {
  private static final Map<Activity, List<Dialog>> DIALOGS = new WeakHashMap<>();

  static void closeDialogs(Activity activity) {
    List<Dialog> dialogs = DIALOGS.remove(activity);
    if (dialogs != null) for (Dialog d : new ArrayList<>(dialogs)) if (d.isShowing()) d.dismiss();
  }

  static int BG = Color.rgb(16, 18, 17),
      CARD = Color.rgb(27, 31, 28),
      TEXT = Color.rgb(242, 243, 239),
      MUTED = Color.rgb(164, 173, 166),
      MINT = Color.rgb(185, 228, 201),
      LINE = Color.rgb(48, 56, 50),
      RED = Color.rgb(245, 160, 151);
  static boolean DARK = true;
  static int ON_ACCENT = 0xFF171B2A, SELECTED = 0xFFA7AEFF, ON_SELECTED = 0xFF25294C;

  static void use(ThemePalette p) {
    DARK = p.dark;
    BG = p.background;
    CARD = p.surface;
    TEXT = p.text;
    MUTED = p.muted;
    MINT = p.accent;
    LINE = p.line;
    RED = p.warning;
    ON_ACCENT = p.onAccent;
    SELECTED = p.selected;
    ON_SELECTED = p.onSelected;
  }

  static Drawable ambient(Context c) {
    GradientDrawable mist = new GradientDrawable();
    mist.setGradientType(GradientDrawable.RADIAL_GRADIENT);
    mist.setGradientCenter(.95f, .18f);
    mist.setGradientRadius(dp(c, 420));
    mist.setColors(new int[] {DARK ? 0x203F468B : 0x307B73D8, 0x00000000});
    return new LayerDrawable(new Drawable[] {new ColorDrawable(BG), mist});
  }

  static Drawable glass(Context c, int radius) {
    GradientDrawable g =
        new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            DARK ? new int[] {0xC6424762, 0xC325293C} : new int[] {0xEFFFFFFF, 0xCDECEAF8});
    g.setCornerRadius(dp(c, radius));
    g.setStroke(dp(c, 1), DARK ? 0x55D6D7F6 : 0xF4FFFFFF);
    return g;
  }

  static LinearLayout glassPanel(Context c) {
    LinearLayout l = col(c);
    pad(l, 20, 18, 20, 18);
    l.setBackground(glass(c, 22));
    l.setElevation(dp(c, DARK ? 2 : 4));
    return l;
  }

  static int dp(Context c, float v) {
    return Math.round(v * c.getResources().getDisplayMetrics().density);
  }

  static GradientDrawable bg(int color, int stroke, int radius, Context c) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(c, radius));
    if (stroke != 0) d.setStroke(dp(c, 1), stroke);
    return d;
  }

  static void pad(View v, int a, int b, int c, int d) {
    v.setPadding(
        dp(v.getContext(), a), dp(v.getContext(), b), dp(v.getContext(), c), dp(v.getContext(), d));
  }

  static LinearLayout col(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  static LinearLayout row(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  static TextView text(Context c, String s, int size, int color) {
    TextView t = new TextView(c);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setFontFeatureSettings("kern");
    t.setLineSpacing(dp(c, 2), 1);
    return t;
  }

  static TextView bold(Context c, String s, int size, int color) {
    TextView t = text(c, s, size, color);
    t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    return t;
  }

  static void space(LinearLayout l, int h) {
    View v = new View(l.getContext());
    l.addView(v, new LinearLayout.LayoutParams(1, dp(l.getContext(), h)));
  }

  static void line(LinearLayout l) {
    View v = new View(l.getContext());
    v.setBackgroundColor(LINE);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(l.getContext(), 1));
    p.topMargin = dp(l.getContext(), 12);
    p.bottomMargin = dp(l.getContext(), 12);
    l.addView(v, p);
  }

  static void grow(LinearLayout l, View v) {
    l.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
  }

  static LinearLayout panel(Context c) {
    LinearLayout l = col(c);
    pad(l, 16, 16, 16, 16);
    l.setBackground(bg(CARD, 0, 18, c));
    return l;
  }

  static void addPanel(LinearLayout parent, View child) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.bottomMargin = dp(parent.getContext(), 12);
    parent.addView(child, p);
  }

  static TextView button(Context c, String label, boolean primary, Runnable click) {
    TextView t = bold(c, label, 14, primary ? ON_ACCENT : TEXT);
    t.setGravity(Gravity.CENTER);
    t.setMinHeight(dp(c, 48));
    pad(t, 14, 8, 14, 8);
    Drawable normal = bg(primary ? MINT : CARD, primary ? 0 : LINE, 12, c);
    t.setBackground(
        new RippleDrawable(android.content.res.ColorStateList.valueOf(0x337C82D7), normal, null));
    t.setOnClickListener(v -> click.run());
    t.setContentDescription(label);
    return t;
  }

  static TextView action(Context c, String label, Runnable click) {
    TextView t = button(c, label, false, click);
    t.setBackgroundColor(Color.TRANSPARENT);
    t.setTextColor(MINT);
    return t;
  }

  static void buttons(LinearLayout p, TextView... buttons) {
    LinearLayout r = row(p.getContext());
    for (int i = 0; i < buttons.length; i++) {
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
      if (i > 0) lp.leftMargin = dp(p.getContext(), 8);
      r.addView(buttons[i], lp);
    }
    p.addView(r);
  }

  static void label(LinearLayout p, String title) {
    TextView t = bold(p.getContext(), title, 13, MUTED);
    t.setLetterSpacing(.06f);
    pad(t, 0, 8, 0, 10);
    p.addView(t);
  }

  static EditText input(Context c, String hint, String value) {
    EditText e = new EditText(c);
    e.setTextColor(TEXT);
    e.setHintTextColor(MUTED);
    e.setTextSize(16);
    e.setHint(hint);
    e.setSingleLine(true);
    e.setText(value);
    pad(e, 12, 10, 12, 10);
    e.setBackground(bg(CARD, LINE, 10, c));
    return e;
  }

  static void field(LinearLayout p, String label, View field) {
    label(p, label);
    p.addView(field, new LinearLayout.LayoutParams(-1, -2));
  }

  static Switch toggle(LinearLayout p, String title, boolean checked, Consumer<Boolean> change) {
    Switch s = new Switch(p.getContext());
    s.setText(title);
    s.setTextSize(15);
    s.setTextColor(TEXT);
    s.setMinHeight(dp(p.getContext(), 52));
    s.setChecked(checked);
    s.setThumbTintList(android.content.res.ColorStateList.valueOf(MINT));
    s.setTrackTintList(android.content.res.ColorStateList.valueOf(LINE));
    s.setOnCheckedChangeListener((b, v) -> change.accept(v));
    p.addView(s, new LinearLayout.LayoutParams(-1, -2));
    return s;
  }

  static Spinner select(LinearLayout p, String title, String[] values, int selected) {
    label(p, title);
    Spinner s = new Spinner(p.getContext());
    ArrayAdapter<String> a =
        new ArrayAdapter<>(p.getContext(), android.R.layout.simple_spinner_dropdown_item, values);
    s.setAdapter(a);
    s.setSelection(Math.max(0, selected));
    s.setMinimumHeight(dp(p.getContext(), 48));
    p.addView(s, new LinearLayout.LayoutParams(-1, -2));
    return s;
  }

  static Dialog sheet(Activity a, String title, Consumer<LinearLayout> build) {
    Dialog d = new Dialog(a);
    LinearLayout base = col(a);
    pad(base, 20, 18, 20, 16);
    base.setBackground(bg(BG, LINE, 20, a));
    LinearLayout header = row(a);
    grow(header, bold(a, title, 22, TEXT));
    TextView x = action(a, "Close", d::dismiss);
    header.addView(x);
    base.addView(header);
    space(base, 12);
    ScrollView scroll = new ScrollView(a);
    scroll.setFillViewport(false);
    LinearLayout body = col(a);
    build.accept(body);
    scroll.addView(body);
    base.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    d.setContentView(base);
    Window w = d.getWindow();
    if (w != null) {
      w.setBackgroundDrawableResource(android.R.color.transparent);
      w.setGravity(Gravity.BOTTOM);
      w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
      w.setLayout(-1, (int) (a.getResources().getDisplayMetrics().heightPixels * .88f));
    }
    d.show();
    d.setOwnerActivity(a);
    DIALOGS.computeIfAbsent(a, k -> new ArrayList<>()).add(d);
    d.setOnDismissListener(
        ignored -> {
          List<Dialog> list = DIALOGS.get(a);
          if (list != null) list.remove(d);
        });
    if (w != null)
      w.setLayout(-1, (int) (a.getResources().getDisplayMetrics().heightPixels * .88f));
    return d;
  }

  static void confirm(Activity a, String title, String message, Runnable yes) {
    new AlertDialog.Builder(a)
        .setTitle(title)
        .setMessage(message)
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Continue", (d, w) -> yes.run())
        .show();
  }

  static void toast(Context c, String message) {
    Toast.makeText(c, message, Toast.LENGTH_LONG).show();
  }

  static void insets(Activity a, View root) {
    a.getWindow().setStatusBarColor(BG);
    a.getWindow().setNavigationBarColor(BG);
    a.getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            DARK
                ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    root.setOnApplyWindowInsetsListener(
        (v, in) -> {
          if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets bars = in.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
          } else
            v.setPadding(
                in.getSystemWindowInsetLeft(),
                in.getSystemWindowInsetTop(),
                in.getSystemWindowInsetRight(),
                in.getSystemWindowInsetBottom());
          return in;
        });
    root.requestApplyInsets();
  }

  @android.annotation.SuppressLint("ViewConstructor") // Only instantiated programmatically.
  static final class Icon extends View {
    private final String name;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    Icon(Context c, String name, int color) {
      super(c);
      this.name = name;
      p.setColor(color);
      p.setStrokeWidth(dp(c, 1.8f));
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeJoin(Paint.Join.ROUND);
      setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas c) {
      super.onDraw(c);
      c.save();
      float s = Math.min(getWidth(), getHeight()) / 24f;
      c.translate((getWidth() - s * 24) / 2, (getHeight() - s * 24) / 2);
      c.scale(s, s);
      p.setStrokeWidth(1.7f);
      path.reset();
      switch (name) {
        case "plus":
          c.drawLine(12, 5, 12, 19, p);
          c.drawLine(5, 12, 19, 12, p);
          break;
        case "sun":
          c.drawCircle(12, 12, 4, p);
          for (int i = 0; i < 8; i++) {
            double r = i * Math.PI / 4;
            c.drawLine(
                (float) (12 + 7 * Math.cos(r)),
                (float) (12 + 7 * Math.sin(r)),
                (float) (12 + 10 * Math.cos(r)),
                (float) (12 + 10 * Math.sin(r)),
                p);
          }
          break;
        case "leaf":
          path.moveTo(4, 18);
          path.cubicTo(1, 6, 12, 3, 21, 3);
          path.cubicTo(21, 14, 15, 22, 5, 19);
          path.moveTo(4, 21);
          path.lineTo(15, 10);
          c.drawPath(path, p);
          break;
        case "more":
          c.drawCircle(5, 12, 1, p);
          c.drawCircle(12, 12, 1, p);
          c.drawCircle(19, 12, 1, p);
          break;
        case "grid":
          for (int x = 4; x < 19; x += 10)
            for (int y = 4; y < 19; y += 10) c.drawRoundRect(x, y, x + 6, y + 6, 1, 1, p);
          break;
        case "today":
          path.moveTo(3, 11);
          path.lineTo(12, 3);
          path.lineTo(21, 11);
          path.moveTo(5, 10);
          path.lineTo(5, 21);
          path.lineTo(10, 21);
          path.lineTo(10, 15);
          path.lineTo(14, 15);
          path.lineTo(14, 21);
          path.lineTo(19, 21);
          path.lineTo(19, 10);
          c.drawPath(path, p);
          break;
        case "schedule":
          c.drawRoundRect(4, 5, 20, 21, 2, 2, p);
          c.drawLine(4, 10, 20, 10, p);
          c.drawLine(8, 3, 8, 7, p);
          c.drawLine(16, 3, 16, 7, p);
          break;
        case "rules":
          for (int y = 6; y < 21; y += 6) {
            c.drawCircle(5, y, 1, p);
            c.drawLine(10, y, 21, y, p);
          }
          break;
        case "goals":
          c.drawCircle(12, 12, 9, p);
          c.drawCircle(12, 12, 5, p);
          c.drawCircle(12, 12, 1, p);
          break;
        case "progress":
          c.drawLine(5, 20, 5, 13, p);
          c.drawLine(12, 20, 12, 8, p);
          c.drawLine(19, 20, 19, 3, p);
          break;
        case "moon":
          path.moveTo(18, 18);
          path.cubicTo(2, 23, 0, 6, 11, 3);
          path.cubicTo(7, 13, 13, 17, 21, 14);
          path.lineTo(18, 18);
          c.drawPath(path, p);
          break;
        case "clock":
          c.drawCircle(12, 12, 9, p);
          c.drawLine(12, 6, 12, 12, p);
          c.drawLine(12, 12, 17, 14, p);
          break;
        case "phone":
          path.moveTo(5, 3);
          path.lineTo(9, 7);
          path.lineTo(7, 10);
          path.cubicTo(9, 14, 11, 16, 15, 17);
          path.lineTo(18, 15);
          path.lineTo(22, 19);
          path.cubicTo(18, 27, 1, 13, 2, 6);
          path.close();
          c.drawPath(path, p);
          break;
        case "check":
          path.moveTo(4, 12);
          path.lineTo(9, 17);
          path.lineTo(20, 6);
          c.drawPath(path, p);
          break;
        case "pause":
          c.drawLine(9, 5, 9, 19, p);
          c.drawLine(15, 5, 15, 19, p);
          break;
        case "play":
          path.moveTo(8, 4);
          path.lineTo(20, 12);
          path.lineTo(8, 20);
          path.close();
          c.drawPath(path, p);
          break;
        case "exit":
          c.drawLine(11, 4, 4, 4, p);
          c.drawLine(4, 4, 4, 20, p);
          c.drawLine(4, 20, 11, 20, p);
          c.drawLine(10, 12, 22, 12, p);
          c.drawLine(17, 7, 22, 12, p);
          c.drawLine(17, 17, 22, 12, p);
          break;
        case "settings":
          c.drawCircle(12, 12, 4, p);
          for (int i = 0; i < 8; i++) {
            double r = i * Math.PI / 4;
            c.drawLine(
                (float) (12 + 7 * Math.cos(r)),
                (float) (12 + 7 * Math.sin(r)),
                (float) (12 + 10 * Math.cos(r)),
                (float) (12 + 10 * Math.sin(r)),
                p);
          }
          break;
        case "arrow":
          c.drawLine(5, 19, 19, 5, p);
          c.drawLine(7, 5, 19, 5, p);
          c.drawLine(19, 5, 19, 17, p);
          break;
        default:
          c.drawCircle(12, 12, 8, p);
          c.drawLine(12, 8, 12, 16, p);
          c.drawLine(8, 12, 16, 12, p);
      }
      c.restore();
    }
  }

  static View icon(Context c, String name, int size, int color) {
    Icon v = new Icon(c, name, color);
    v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, size), dp(c, size)));
    return v;
  }
}
