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

      - name: Apply Ansh Client Launcher Phase 1B Setup
        shell: python3 {0}
        run: |
          import glob, re

          # 1. Package ID aur Version Name
          gradle_path = "app_mojo/build.gradle"
          with open(gradle_path, "r", encoding="utf-8") as f:
              g = f.read()
          g = g.replace("git.artdeell.mjlaunch", "com.ansh.client")
          g = g.replace("justicia-", "AnshClientLauncher-")
          with open(gradle_path, "w", encoding="utf-8") as f:
              f.write(g)
          print("Updated app_mojo/build.gradle")

          # 2. App Name: Ansh Client Launcher
          for path in glob.glob("app_mojo/src/main/res/values*/strings.xml"):
              with open(path, "r", encoding="utf-8") as f:
                  text = f.read()
              updated = re.sub(r'(<string\s+name="app_name"[^>]*>)[^<]*(</string>)', r'\1Ansh Client Launcher\2', text)
              updated = re.sub(r'(<string\s+name="app_short_name"[^>]*>)[^<]*(</string>)', r'\1Ansh Client Launcher\2', updated)
              if updated != text:
                  with open(path, "w", encoding="utf-8") as f:
                      f.write(updated)

          # 3. Upgraded 2-Finger Chat & Menu Scroll
          gui_path = "app_mojo/src/main/java/git/artdeell/mojo/game/InGUIEventProcessor.java"
          with open(gui_path, "r", encoding="utf-8") as f:
              gui = f.read()
          gui = gui.replace("Tools.dpToPx(6)", "Tools.dpToPx(4)")
          gui = gui.replace(
              "if(pointerCount == 1 || LauncherPreferences.PREF_DISABLE_GESTURES) {",
              "if(pointerCount == 1) {"
          )
          gui = gui.replace(
              "} else mScroller.performScroll(mTracker.getMotionVector());",
              "} else { if(mIsMouseDown) disableMouse(); mScroller.performScroll(mTracker.getMotionVector()); }"
          )
          with open(gui_path, "w", encoding="utf-8") as f:
              f.write(gui)
          print("Upgraded 2-Finger Scroll in InGUIEventProcessor.java")

          # 4. Performance & Display Defaults (Force English, Sustained FPS, Full Screen)
          for path in glob.glob("app_mojo/src/main/res/xml/*.xml"):
              with open(path, "r", encoding="utf-8") as f:
                  text = f.read()
              updated = text
              for key in ["force_english", "sustainedPerformance", "ignoreNotch"]:
                  updated = re.sub(
                      r'(android:key="' + key + r'"[^>]*?android:defaultValue=")false(")',
                      r'\1true\2',
                      updated,
                      flags=re.DOTALL
                  )
              if updated != text:
                  with open(path, "w", encoding="utf-8") as f:
                      f.write(updated)
                  print("Applied defaults in:", path)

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
          mv app_mojo/build/outputs/apk/full/debug/app_mojo-full-debug.apk out/Ansh-Client-Launcher-v2.apk

      - name: Upload Ansh Client Launcher APK
        uses: actions/upload-artifact@v4
        with:
          name: Ansh-Client-Launcher-v2-APK
          path: out/Ansh-Client-Launcher-v2.apk
              
