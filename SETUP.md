# SETUP – Entwicklungsumgebung der Android-App (Arch Linux, ohne Android Studio)

Entwickelt wird auf einem Arch-Rechner, getestet auf dem Pixel 7a (Android 17), CI auf einem Gitea-Runner im Homelab.
Die Einrichtung ist erledigt; dieses Dokument braucht man für einen neuen Rechner oder Runner.

## 1. Pakete

```bash
sudo pacman -Syu                                   # erst System aktualisieren (Arch: keine Teil-Updates)
sudo pacman -S --needed jdk21-openjdk git unzip openssh android-udev
sudo archlinux-java set java-21-openjdk
java -version                                      # muss 21 zeigen
```

- JDK 21: AGP braucht mindestens 17; Compose Hot Reload läuft mit JetBrains Runtime 21 (wird automatisch geladen, Abschnitt 8).
- `android-udev`: USB-Rechte für `adb`. Mit Wireless Debugging optional, schadet aber nicht.
- Gradle selbst nicht systemweit installieren; der Wrapper im Repo lädt die passende Version.

Editor (optional, Claude Code braucht keinen): VS Code mit der Extension „Kotlin by JetBrains“ (offizielles Kotlin-LSP). Die Extension liegt im Microsoft-Marketplace; mit dem Arch-Paket `code` (Open VSX) fehlt sie ggf. – dann `visual-studio-code-bin` aus dem AUR.

**Zurück:** `sudo pacman -Rns jdk21-openjdk android-udev` (Git/OpenSSH behalten).

## 2. Android SDK (Command-line Tools)

1. Auf https://developer.android.com/studio#command-tools „Command line tools only“ für Linux herunterladen.
2. In die erwartete Struktur entpacken:

```bash
mkdir -p ~/Android/Sdk/cmdline-tools
unzip ~/Downloads/commandlinetools-linux-*_latest.zip -d ~/Android/Sdk/cmdline-tools
mv ~/Android/Sdk/cmdline-tools/cmdline-tools ~/Android/Sdk/cmdline-tools/latest
```

3. Umgebungsvariablen in `~/.bashrc` bzw. `~/.zshrc`, danach neues Terminal öffnen:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
```

4. Lizenzen akzeptieren und Komponenten für Android 17 (API 37) installieren. Paketnamen vorher prüfen, weil Google sie mit Minor-Releases erweitert (z. B. `android-37` vs. `android-37.0`):

```bash
sdkmanager --licenses
sdkmanager --list | grep -E "platforms;android-37|build-tools;3[67]"
sdkmanager "platform-tools" "platforms;android-37.1" "build-tools;36.0.0"
```

`build-tools;36.0.0` ist die Standardversion von AGP 9.x. Fehlt beim Build eine Komponente, lädt Gradle sie selbst nach, sofern die Lizenzen akzeptiert sind.

**Zurück:** `rm -rf ~/Android` und die zwei `export`-Zeilen entfernen. Nichts außerhalb deines Home-Ordners betroffen.

## 3. Emulator

Kein Emulator auf diesem Laptop: getestet wird auf dem Pixel 7a.

## 4. Pixel 7a verbinden

Auf dem Handy:
1. Einstellungen → Über das Telefon → 7× auf „Build-Nummer“ tippen → Entwickleroptionen sind aktiv.
2. Einstellungen → System → Entwickleroptionen → **Kabelloses Debugging** an → „Gerät über Kopplungscode koppeln“.

Am Rechner (Handy und Rechner im selben WLAN):

```bash
adb pair <ip>:<pair-port>      # Kopplungscode vom Handy eingeben
adb connect <ip>:<port>        # Port aus „Kabelloses Debugging“ (nicht der Kopplungsport)
adb devices                    # Gerät muss als „device“ erscheinen
```

USB geht auch: Kabel anstecken, auf dem Handy „USB-Debugging zulassen“ bestätigen. Zeigt `adb devices` „no permissions“: prüfen, ob `android-udev` installiert ist, dann Kabel neu stecken.

Für den Hintergrund-Test (SPEC 6.5): Das Pixel beendet Foreground Services normalerweise nicht. Trotzdem einmal Einstellungen → Apps → Störspiel → Akku → „Nicht eingeschränkt“ testen und einmal mit Standard-Einstellung.

**Zurück:** Kabelloses Debugging und Entwickleroptionen auf dem Handy ausschalten; unter Entwickleroptionen „USB-Debugging-Autorisierungen widerrufen“.

## 5. Repo und Claude Code

Das Repo liegt auf dem Gitea im Homelab (`git remote -v`). Die Rechte für Claude Code stehen in `.claude/settings.json`;
`git push` und das Lesen der Signierdateien sind dort gesperrt.

## 6. Schrift Archivo

Archivo (SIL OFL 1.1, Lizenz in `licenses/Archivo-OFL.txt`) liegt als variable Schrift in
`ui/src/commonMain/composeResources/font/archivo_variable.ttf`. Quelle: `github.com/google/fonts`, Ordner `ofl/archivo/`.

## 7. Gitea Actions Runner (Homelab)

CI baut und testet bei jedem Push. Instrumentationstests laufen nicht in CI, sondern lokal im Phase Gate.

### 7.1 Job-Image
`android_app/ci/Dockerfile`. `nodejs` brauchen JavaScript-Actions wie `checkout`; `libgl1`, `libx11-6` und
`libfontconfig1` braucht Skiko für die Desktop-UI-Tests. Das Image muss im Docker des Runners liegen (7.2, Schritt 4).

### 7.2 Runner
1. Gitea: Repo (oder Benutzer) → Einstellungen → Actions → Runner → „Neuen Runner erstellen“; Token kopieren.
2. Runner als Stack in Dockge anlegen, Image `docker.io/gitea/runner:<aktuelle Version>`. Registrierung und `config.yml` nach der offiziellen Anleitung: https://docs.gitea.com/runner/installation/docker
3. Label setzen: `android:docker://stoerspiel-ci:21`.
4. Das `-dind`-Image hat ein eigenes Docker. Deshalb das Job-Image im Runner-Container bauen (Dienstname anpassen):
   `docker exec -i $(docker ps -qf name=<runner-dienst>) docker build -t stoerspiel-ci:21 - < android_app/ci/Dockerfile`.
   Der Container braucht `privileged: true` und ein eigenes Datenverzeichnis für `/data`.
5. Der Runner führt fremden Workflow-Code aus. Nur für eigene Repos registrieren, nicht instanzweit für fremde Nutzer.

### 7.3 Workflow
`.gitea/workflows/ci.yml`. Gitea lädt Actions je nach Instanz-Einstellung (`DEFAULT_ACTIONS_URL`) von github.com oder
aus eigenen Spiegeln; bei Bedarf die `uses:`-Zeilen anpassen.

**Zurück:** Runner in Gitea löschen, Stack in Dockge entfernen, `docker image rm stoerspiel-ci:21`.

## 8. Tägliche Befehle

Alle Gradle-Befehle und Skripte im Ordner `android_app/` ausführen.

| Zweck | Befehl |
|---|---|
| Logik-Tests | `./gradlew :core:test` |
| Screen-Tests (Desktop) | `./gradlew :ui:desktopTest` |
| Desktop-Vorschau mit Hot Reload | `./gradlew :desktop:hotRun` – heißt der Task anders: `./gradlew :desktop:tasks --all \| grep -i hot` |
| APK bauen | `./gradlew :app:assembleDebug` |
| Auf das Pixel installieren | `./gradlew :app:installDebug` |
| App-Logs | `adb logcat -s Stoerspiel` |
| Phase Gate | `./scripts/phase-check.sh` (Pixel muss verbunden sein; **deinstalliert die App**, siehe `.claude/learnings/umgebung.md`) |

Mehrere Geräte gleichzeitig: `ANDROID_SERIAL=<serial> ./gradlew :app:installDebug` (Serial aus `adb devices`).

Was ohne Android Studio fehlt: Compose-Previews, Layout Inspector, grafischer Debugger. Ersatz: Desktop-Vorschau mit Hot Reload, schnelle Installation aufs Gerät, Logging, Unit-Tests in `:core`, UI-Tests in `:ui` und `:app`.

## 9. Rückgängig machen (alles)

```bash
rm -rf ~/Android                         # SDK
rm -rf ~/.gradle                         # Gradle-Cache inkl. JetBrains Runtime (wird beim nächsten Build neu geladen)
sudo pacman -Rns jdk21-openjdk android-udev
```

Danach die `export`-Zeilen aus `~/.bashrc`/`~/.zshrc` entfernen. Repo und Gitea bleiben unberührt.
