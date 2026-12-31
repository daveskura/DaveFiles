# DaveFiles

A file manager for Android that works like File Explorer on Windows: This PC, an address bar, Back, Forward
and Up buttons, and Cut, Copy and Paste.

The app does not ask for Android's internet permission, so it cannot go online.

<p>
  <img src="docs/home.png" width="24%" alt="This PC page with drives and folders">
  <img src="docs/list.png" width="24%" alt="A folder with one file selected">
</p>
<p>
  <img src="docs/land.png" width="60%" alt="Landscape view in dark mode with side panel and columns">
</p>

## Install

You need an Android phone or tablet running Android 8 or newer. It has been tested on Android 16.

1. On the phone, download the APK from the [latest release](https://github.com/daveskura/DaveFiles/releases/latest).
2. Open it, and allow installs from your browser if Android asks. It may warn that the
   developer is unknown, which is normal for apps from outside the Play Store.
3. Open DaveFiles, tap **Allow access** and turn on file access for it.

## How to use it

- **Open** a file or folder by tapping it.
- **Select** by pressing and holding. Then tap more items to add them.
- **Copy or move:** select, tap Copy or Cut, open the destination and tap Paste. If a name already exists you
  can replace, skip or keep both.
- **Sort** by tapping a column heading. Tap it again to reverse the order.
- **Search** looks in the open folder and everything inside it.
- **View** switches between details and large icons, and shows hidden items.
- **More (…)** has Select all, Open with and Properties.

On a phone held upright, the side panel is behind the ☰ button. Turn the phone sideways, or use a tablet, to
see it all the time.

## Good to know

- **Delete is permanent.** There is no Recycle Bin. The app always asks first.
- Android does not let apps like this open `Android/data` or `Android/obb`.
- Keep the app open during big copies. If Android closes it partway, the copy stops. The originals are safe,
  but a temporary file named `.davefiles-tmp-…` may be left behind.

## Build it yourself

Open the project in Android Studio and press Run, or use `./gradlew assembleDebug`.

## Check that an APK is genuine

Every official release is signed with the same key. You can check that a copy is genuine by comparing its
certificate fingerprint with this one:

- Package name: `io.github.daveskura.davefiles`
- Certificate SHA-256:

```
47:8A:C1:C8:7F:3F:C8:EA:83:8F:C4:C0:55:22:C3:DF:8E:8E:58:E7:59:1E:EF:2F:58:24:58:D6:16:7E:29:98
```

To see the fingerprint of an APK, run `apksigner verify --print-certs DaveFiles.apk` (`apksigner` comes with the
Android SDK build tools). It prints the same value in lowercase without the colons. This is not the file
checksum that GitHub shows beside a download.

## Licence

[MIT](LICENSE)
