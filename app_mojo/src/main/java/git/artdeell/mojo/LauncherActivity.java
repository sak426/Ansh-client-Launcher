name: Build Ansh Client Launcher APK

on:
  push:
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-22.04
    env:
      CURSEFORGE_API_KEY: ${{ secrets.CURSEFORGE_API_KEY }}
    steps:
      - name: Checkout
        uses: actions/checkout@v4
        with:
          submodules: true
          fetch-depth: 50

      - name: Get LTW
        uses: dawidd6/action-download-artifact@v6
        continue-on-error: true
        with:
          github_token: ${{ github.token }}
          repo: MojoLauncher/LTW
          workflow: android.yml
          workflow_conclusion: success
          name: output-aar
          path: app_mojo/libs

      - name: Get Mesa
        uses: dawidd6/action-download-artifact@v6
        continue-on-error: true
        with:
          github_token: ${{ github.token }}
          repo: MojoLauncher/mesa-unified2
          workflow: android.yml
          workflow_conclusion: success
          branch: mojo/26.3
          name: mesa-aar
          path: app_mojo/libs

      - name: Install Pillow for Logo
        run: python3 -m pip install -q pillow

      - name: Apply Ansh Client Launcher v5 Setup
        shell: python3 {0}
        run: |
          import glob, os, re, subprocess
          from PIL import Image

          # 0. Auto-Restore ANY broken .java file from Git history
          revs = subprocess.check_output(["git", "rev-list", "HEAD"], text=True).splitlines()
          for root, _, files in os.walk("app_mojo/src/main/java"):
              for fn in files:
                  if fn.endswith(".java"):
                      fp = os.path.join(root, fn)
                      t = open(fp, encoding="utf-8", errors="ignore").read()
                      if "Build Ansh Client" in t or "import glob" in t or "gradle :app_mojo" in t:
                          for rev in revs:
                              r = subprocess.run(["git", "show", f"{rev}:{fp}"], capture_output=True, text=True, encoding="utf-8", errors="ignore")
                              if r.returncode == 0 and "import glob" not in r.stdout and "Build Ansh Client" not in r.stdout and "package " in r.stdout:
                                  open(fp, "w", encoding="utf-8").write(r.stdout)
                                  break

          # 1. Package ID & App Name
          p = "app_mojo/build.gradle"
          t = open(p, encoding="utf-8").read()
          t = t.replace("git.artdeell.mjlaunch", "com.ansh.client").replace("justicia-", "AnshClientLauncher-")
          open(p, "w", encoding="utf-8").write(t)

          for p in glob.glob("app_mojo/src/main/res/values*/strings.xml"):
              t = open(p, encoding="utf-8").read()
              u = re.sub(r'(<string\s+name="app_(?:short_)?name"[^>]*>)[^<]*(</string>)', r'\1Ansh Client Launcher\2', t)
              if u != t:
                  open(p, "w", encoding="utf-8").write(u)

          # 2. Discord Link
          discord_url = "https://" + "discord.gg/xgHjk5h2aq"
          pat = re.compile(r'https?://(?:discord\.gg|discord\.com/invite|dsc\.gg)/[A-Za-z0-9_-]+')
          for root, _, files in os.walk("app_mojo/src/main"):
              for fn in files:
                  if fn.endswith((".xml", ".java")):
                      fp = os.path.join(root, fn)
                      t = open(fp, encoding="utf-8", errors="ignore").read()
                      u = pat.sub(discord_url, t)
                      if u != t:
                          open(fp, "w", encoding="utf-8").write(u)

          # 3. Upgraded 2-Finger Chat & Menu Scroll
          gui_p = "app_mojo/src/main/java/git/artdeell/mojo/game/InGUIEventProcessor.java"
          gui = open(gui_p, encoding="utf-8").read()
          gui = gui.replace("Tools.dpToPx(6)", "Tools.dpToPx(4)")
          gui = gui.replace("if(pointerCount == 1 || LauncherPreferences.PREF_DISABLE_GESTURES) {", "if(pointerCount == 1) {")
          gui = gui.replace("} else mScroller.performScroll(mTracker.getMotionVector());", "} else { if(mIsMouseDown) disableMouse(); mScroller.performScroll(mTracker.getMotionVector()); }")
          open(gui_p, "w", encoding="utf-8").write(gui)

          # 4. FPS, RAM & Display Defaults
          pref_p = "app_mojo/src/main/java/git/artdeell/mojo/prefs/LauncherPreferences.java"
          pref = open(pref_p, encoding="utf-8").read()
          flags = "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=50 -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC"
          for old, new in [
              ('getBoolean("force_english", false)', 'getBoolean("force_english", true)'),
              ('getBoolean("ignoreNotch", false)', 'getBoolean("ignoreNotch", true)'),
              ('getBoolean("bigCoreAffinity", false)', 'getBoolean("bigCoreAffinity", true)'),
              ('getBoolean("force_vsync", isDevicePowerful)', 'getBoolean("force_vsync", false)'),
              ('getBoolean("sustainedPerformance", isDevicePowerful)', 'getBoolean("sustainedPerformance", false)'),
              ('getString("javaArgs", "")', 'getString("javaArgs", "' + flags + '")'),
              ('return 2048; //Default RAM allocation for 64 bits', 'if (deviceRam < 8192) return 2048;\n        return 3072;'),
          ]:
              pref = pref.replace(old, new)
          open(pref_p, "w", encoding="utf-8").write(pref)

          for p in glob.glob("app_mojo/src/main/res/xml/*.xml"):
              t = open(p, encoding="utf-8").read()
              u = t
              for k in ["force_english", "ignoreNotch", "bigCoreAffinity"]:
                  u = re.sub(r'(android:key="' + k + r'"[^>]*?android:defaultValue=")false(")', r'\1true\2', u, flags=re.DOTALL)
              for k in ["force_vsync", "sustainedPerformance"]:
                  u = re.sub(r'(android:key="' + k + r'"[^>]*?android:defaultValue=")true(")', r'\1false\2', u, flags=re.DOTALL)
              if u != t:
                  open(p, "w", encoding="utf-8").write(u)

          # 5. Auto Custom App Logo
          imgs = [f for f in sorted(os.listdir(".")) if os.path.isfile(f) and f.lower().endswith((".png", ".jpg", ".jpeg", ".webp"))]
          if imgs:
              resamp = getattr(Image, "Resampling", Image).LANCZOS
              src = Image.open(imgs[0]).convert("RGBA")
              w, h = src.size
              m = min(w, h)
              src = src.crop(((w - m) // 2, (h - m) // 2, (w + m) // 2, (h + m) // 2))
              for d, sz in [("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96), ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]:
                  dp = os.path.join("app_mojo/src/main/res", d)
                  os.makedirs(dp, exist_ok=True)
                  for old_f in ["ic_launcher.webp", "ic_launcher_round.webp", "ic_launcher.png", "ic_launcher_round.png"]:
                      op = os.path.join(dp, old_f)
                      if os.path.exists(op):
                          os.remove(op)
                  im = src.resize((sz, sz), resamp)
                  im.save(os.path.join(dp, "ic_launcher.png"))
                  im.save(os.path.join(dp, "ic_launcher_round.png"))
              os.makedirs("app_mojo/src/main/res/drawable-nodpi", exist_ok=True)
              inner = src.resize((280, 280), resamp)
              fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
              fg.paste(inner, (76, 76), inner)
              fg.save("app_mojo/src/main/res/drawable-nodpi/ansh_custom_logo.png")
              os.makedirs("app_mojo/src/main/res/drawable", exist_ok=True)
              open("app_mojo/src/main/res/drawable/ansh_icon_bg.xml", "w", encoding="utf-8").write('<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android"><solid android:color="#0B0B0D"/></shape>\n')
              axml = '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@drawable/ansh_icon_bg"/><foreground android:drawable="@drawable/ansh_custom_logo"/></adaptive-icon>\n'
              for xp in glob.glob("app_mojo/src/main/res/mipmap-anydpi*/ic_launcher*.xml"):
                  open(xp, "w", encoding="utf-8").write(axml)

          # 6. Black + Yellow UI Theme
          for p in glob.glob("app_mojo/src/main/res/values*/colors.xml"):
              t = open(p, encoding="utf-8").read()
              def recolor(m):
                  pre, name, val, suf = m.groups()
                  n = name.lower()
                  if any(x in n for x in ["text", "white", "black", "trans", "control", "error", "red", "on_"]):
                      return m.group(0)
                  alpha = val[1:3] if len(val) == 9 else ""
                  if any(x in n for x in ["primarydark", "primary_dark", "background_app", "status_bar", "window"]):
                      return f"{pre}#{alpha}0B0B0D{suf}"
                  if "minebutton" in n or any(x in n for x in ["accent", "primary", "highlight", "active", "selected", "checked", "progress", "button", "brand", "fab"]):
                      return f"{pre}#{alpha}EAB308{suf}"
                  if any(x in n for x in ["background", "surface", "bottom_bar", "overlay", "card", "menu", "nav"]):
                      return f"{pre}#{alpha}141418{suf}"
                  if any(x in n for x in ["divider", "stroke", "border"]):
                      return f"{pre}#{alpha}FFD000{suf}"
                  return m.group(0)
              u = re.sub(r'(<color\s+name="([^"]+)"[^>]*>)(#[0-9A-Fa-f]{6,8})(</color>)', recolor, t)
              if u != t:
                  open(p, "w", encoding="utf-8").write(u)

          # 7. Built-in Modrinth Store (Mods + Resource Packs + Shaders)
          store_java = '''package git.artdeell.mojo;

          import android.app.Activity;
          import android.graphics.Color;
          import android.graphics.Typeface;
          import android.graphics.drawable.GradientDrawable;
          import android.view.Gravity;
          import android.view.ViewGroup;
          import android.widget.*;
          import androidx.appcompat.app.AlertDialog;
          import org.json.*;
          import java.io.*;
          import java.net.*;

          public class AnshModrinthStore {
              public static void attachButton(Activity act) {
                  Button btn = new Button(act);
                  btn.setText("STORE");
                  btn.setTextColor(Color.parseColor("#0B0B0D"));
                  btn.setTypeface(null, Typeface.BOLD);
                  btn.setTextSize(12);
                  GradientDrawable bg = new GradientDrawable();
                  bg.setColor(Color.parseColor("#EAB308"));
                  bg.setCornerRadius(24f);
                  btn.setBackground(bg);
                  btn.setPadding(28, 12, 28, 12);
                  FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                      ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
                  lp.setMargins(24, 0, 0, 24);
                  btn.setOnClickListener(v -> openStore(act));
                  act.addContentView(btn, lp);
              }

              public static void openStore(Activity act) {
                  final String[] cat = {"mod"};
                  LinearLayout root = new LinearLayout(act);
                  root.setOrientation(LinearLayout.VERTICAL);
                  root.setBackgroundColor(Color.parseColor("#0B0B0D"));
                  root.setPadding(28, 24, 28, 24);

                  TextView title = new TextView(act);
                  title.setText("ANSH CLIENT - MODRINTH STORE");
                  title.setTextColor(Color.parseColor("#EAB308"));
                  title.setTypeface(null, Typeface.BOLD);
                  title.setTextSize(16);
                  root.addView(title);

                  LinearLayout tabs = new LinearLayout(act);
                  tabs.setPadding(0, 14, 0, 14);
                  Button bMod = makeBtn(act, "Mods", "#EAB308", "#0B0B0D");
                  Button bPack = makeBtn(act, "Packs", "#1F1F24", "#FFFFFF");
                  Button bShade = makeBtn(act, "Shaders", "#1F1F24", "#FFFFFF");
                  tabs.addView(bMod); tabs.addView(bPack); tabs.addView(bShade);
                  root.addView(tabs);

                  LinearLayout sRow = new LinearLayout(act);
                  EditText et = new EditText(act);
                  et.setHint("Search mods, packs, shaders...");
                  et.setHintTextColor(Color.GRAY);
                  et.setTextColor(Color.WHITE);
                  et.setBackgroundColor(Color.parseColor("#141418"));
                  et.setPadding(16, 12, 16, 12);
                  et.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                  Button bGo = makeBtn(act, "Go", "#EAB308", "#0B0B0D");
                  sRow.addView(et); sRow.addView(bGo);
                  root.addView(sRow);

                  ScrollView sv = new ScrollView(act);
                  sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 750));
                  LinearLayout list = new LinearLayout(act);
                  list.setOrientation(LinearLayout.VERTICAL);
                  list.setPadding(0, 14, 0, 0);
                  sv.addView(list);
                  root.addView(sv);

                  Runnable doSearch = () -> search(act, et.getText().toString().trim(), cat[0], list);
                  bMod.setOnClickListener(v -> { cat[0] = "mod"; styleTab(bMod, bPack, bShade); doSearch.run(); });
                  bPack.setOnClickListener(v -> { cat[0] = "resourcepack"; styleTab(bPack, bMod, bShade); doSearch.run(); });
                  bShade.setOnClickListener(v -> { cat[0] = "shader"; styleTab(bShade, bMod, bPack); doSearch.run(); });
                  bGo.setOnClickListener(v -> doSearch.run());

                  new AlertDialog.Builder(act).setView(root).setNegativeButton("Close", null).show();
                  doSearch.run();
              }

              private static Button makeBtn(Activity act, String txt, String bgHex, String fgHex) {
                  Button b = new Button(act);
                  b.setText(txt);
                  b.setTextColor(Color.parseColor(fgHex));
                  b.setBackgroundColor(Color.parseColor(bgHex));
                  b.setTextSize(12);
                  LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                  lp.setMargins(0, 0, 10, 0);
                  b.setLayoutParams(lp);
                  return b;
              }

              private static void styleTab(Button active, Button o1, Button o2) {
                  active.setBackgroundColor(Color.parseColor("#EAB308")); active.setTextColor(Color.parseColor("#0B0B0D"));
                  o1.setBackgroundColor(Color.parseColor("#1F1F24")); o1.setTextColor(Color.WHITE);
                  o2.setBackgroundColor(Color.parseColor("#1F1F24")); o2.setTextColor(Color.WHITE);
              }

              private static void search(Activity act, String q, String type, LinearLayout list) {
                  list.removeAllViews();
                  TextView ld = new TextView(act); ld.setText("Loading..."); ld.setTextColor(Color.LTGRAY);
                  list.addView(ld);
                  new Thread(() -> {
                      try {
                          String url = "https://api.modrinth.com/v2/search?limit=15&query=" + URLEncoder.encode(q, "UTF-8")
                              + "&facets=" + URLEncoder.encode("[[\"project_type:" + type + "\"]]", "UTF-8");
                          JSONArray hits = new JSONObject(httpGet(url)).getJSONArray("hits");
                          act.runOnUiThread(() -> {
                              list.removeAllViews();
                              for (int i = 0; i < hits.length(); i++) {
                                  try {
                                      JSONObject h = hits.getJSONObject(i);
                                      String pid = h.getString("project_id");
                                      String name = h.getString("title");
                                      String desc = h.optString("description", "");
                                      LinearLayout card = new LinearLayout(act);
                                      card.setOrientation(LinearLayout.HORIZONTAL);
                                      card.setBackgroundColor(Color.parseColor("#141418"));
                                      card.setPadding(16, 14, 16, 14);
                                      LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                                      clp.setMargins(0, 0, 0, 10);
                                      card.setLayoutParams(clp);

                                      LinearLayout info = new LinearLayout(act);
                                      info.setOrientation(LinearLayout.VERTICAL);
                                      info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                                      TextView t1 = new TextView(act); t1.setText(name); t1.setTextColor(Color.WHITE); t1.setTypeface(null, Typeface.BOLD);
                                      TextView t2 = new TextView(act); t2.setText(desc); t2.setTextColor(Color.LTGRAY); t2.setTextSize(11); t2.setMaxLines(2);
                                      info.addView(t1); info.addView(t2);

                                      Button inst = makeBtn(act, "Install", "#EAB308", "#0B0B0D");
                                      inst.setOnClickListener(v -> install(act, pid, name, type));
                                      card.addView(info); card.addView(inst);
                                      list.addView(card);
                                  } catch (Exception ignored) {}
                              }
                          });
                      } catch (Exception e) {
                          act.runOnUiThread(() -> Toast.makeText(act, "Search error: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                      }
                  }).start();
              }

              private static void install(Activity act, String pid, String name, String type) {
                  Toast.makeText(act, "Downloading " + name + "...", Toast.LENGTH_SHORT).show();
                  new Thread(() -> {
                      try {
                          JSONArray vers = new JSONArray(httpGet("https://api.modrinth.com/v2/project/" + pid + "/version"));
                          JSONObject fileObj = vers.getJSONObject(0).getJSONArray("files").getJSONObject(0);
                          String dlUrl = fileObj.getString("url");
                          String fname = fileObj.getString("filename");
                          String sub = type.equals("mod") ? "mods" : (type.equals("shader") ? "shaderpacks" : "resourcepacks");
                          File dir = new File(new File(act.getExternalFilesDir(null), ".minecraft"), sub);
                          if (!dir.exists()) dir.mkdirs();
                          File out = new File(dir, fname);
                          HttpURLConnection c = (HttpURLConnection) new URL(dlUrl).openConnection();
                          c.setRequestProperty("User-Agent", "AnshClientLauncher/1.0");
                          try (InputStream in = c.getInputStream(); FileOutputStream fos = new FileOutputStream(out)) {
                              byte[] buf = new byte[8192]; int n;
                              while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                          }
                          act.runOnUiThread(() -> Toast.makeText(act, "Installed: " + fname, Toast.LENGTH_LONG).show());
                      } catch (Exception e) {
                          act.runOnUiThread(() -> Toast.makeText(act, "Install failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                      }
                  }).start();
              }

              private static String httpGet(String url) throws Exception {
                  HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                  c.setRequestProperty("User-Agent", "AnshClientLauncher/1.0");
                  BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                  StringBuilder sb = new StringBuilder(); String line;
                  while ((line = br.readLine()) != null) sb.append(line);
                  br.close();
                  return sb.toString();
              }
          }
          '''
          open("app_mojo/src/main/java/git/artdeell/mojo/AnshModrinthStore.java", "w", encoding="utf-8").write(store_java)

          act_p = "app_mojo/src/main/java/git/artdeell/mojo/LauncherActivity.java"
          act_t = open(act_p, encoding="utf-8").read()
          if "AnshModrinthStore.attachButton" not in act_t:
              act_t = act_t.replace("bindViews();", "bindViews();\n        AnshModrinthStore.attachButton(this);")
              open(act_p, "w", encoding="utf-8").write(act_t)
          print("Added Built-in Modrinth Store!")

      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14.5"

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'

      - name: Build Ansh Client Launcher Full APK
        run: |
          mkdir -p out
          gradle :app_mojo:assembleFullDebug
          mv app_mojo/build/outputs/apk/full/debug/app_mojo-full-debug.apk out/Ansh-Client-Launcher-v5.apk

      - name: Upload Ansh Client Launcher APK
        uses: actions/upload-artifact@v4
        with:
          name: Ansh-Client-Launcher-v5-APK
          path: out/Ansh-Client-Launcher-v5.apk
