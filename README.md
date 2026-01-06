# Gallery to Telegram ZIP (azar-tool)

A small **desktop JavaFX app** that helps you take a folder of photos/videos (a “gallery”) and **compress it into a ZIP** that’s convenient to send via **Telegram** (size limits, easier sharing, one file instead of many).

This project is built with **Java 17**, **Maven**, and **JavaFX**. Packaging is done via **`jpackage`**.

## Why this tool exists

Sending many files to Telegram is annoying (and easy to mess up). This tool turns a folder into a **single ZIP** so you can:

- keep the original file structure,
- send one file instead of hundreds,
- split work by size (so the result fits Telegram upload limits).

## Features

- **Select an input folder** (your photo/video gallery).
- **Create a ZIP archive** from that folder.
- **Optional splitting by size** (recommended for Telegram limits).
- **Predictable output naming** (so multiple parts are easy to send in order).
- **Preserves folder structure** inside the ZIP.

> The exact wording/buttons depend on current FXML/controllers, but the flow below matches how the app is intended to be used.

## How to use (step-by-step)

1. **Launch the app**.
2. Choose the **Gallery / Input folder** (the directory that contains images/videos).
3. Choose the **Output folder** (where result ZIPs will be written).
4. (Optional) Set **Max ZIP size** / **Split size**.
   - Use this if you plan to send via Telegram and want to avoid upload errors.
5. Click **Compress / Start**.
6. Wait until the progress finishes.
7. Open the output folder and send the resulting `.zip` (or multiple part ZIPs) via Telegram.

### Recommended Telegram-friendly settings

Telegram limits can vary by client/account type. To be safe:

- Choose a max part size like **1900 MB** (≈1.9 GB) or lower.
- If you often share smaller galleries, **500–1000 MB** parts are convenient.

## Output

Depending on settings, the tool produces either:

- a single file: `something.zip`

or split archives like:

- `something.part001.zip`
- `something.part002.zip`
- `something.part003.zip`

The output should be easy to send in order.

## What it does

Typical workflow:

1. Pick a folder with media (photos/videos).
2. The app creates ZIP archive(s) suitable for sending to Telegram.
3. You send the resulting ZIP file(s).

## What it does NOT do (by design)

- It does **not** resize or re-encode photos/videos.
- It does **not** upload to Telegram automatically.
- It does **not** delete original files.

It focuses on creating a shareable ZIP safely.

## Requirements

- **Windows 10/11**
- **JDK 17+** (a full JDK, not just a JRE)
- Maven Wrapper is included (`mvnw.cmd`), so no global Maven install is required.

### Verify you have a real JDK

In PowerShell:

```powershell
where.exe java
where.exe javac
where.exe jpackage
```

You should see paths that point to something like `...\Java\jdk-17\bin\...`.

## Run in development (from Maven)

Run JavaFX app directly:

```powershell
cd C:\Users\argoa\IdeaProjects\gallery-to-telegram-zip
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
.\mvnw.cmd javafx:run
```

## Build a JAR

```powershell
cd C:\Users\argoa\IdeaProjects\gallery-to-telegram-zip
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
.\mvnw.cmd clean package
```

The jar will be in:

- `target/gallery-to-telegram-zip-1.0-SNAPSHOT.jar`

## Build a portable Windows app-image (folder with runtime)

This creates a folder you can zip/copy to another machine. The launcher exe will be inside that folder.

```powershell
cd C:\Users\argoa\IdeaProjects\gallery-to-telegram-zip
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
.\mvnw.cmd -Pwindows-exe clean package
```

Result:

- `target/dist/azar-tool/`  (portable app-image)
- `target/dist/azar-tool/azar-tool.exe` (launcher inside app-image)

## Build a real Windows installer (.exe)

Windows installer packaging via `jpackage --type exe` **requires WiX Toolset**.

### 1) Install WiX Toolset

Install WiX Toolset 3.x and make sure these are available in `PATH`:

- `candle.exe`
- `light.exe`

Verify:

```powershell
where.exe candle
where.exe light
```

### 2) Build the installer

```powershell
cd C:\Users\argoa\IdeaProjects\gallery-to-telegram-zip
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
.\mvnw.cmd -Pwindows-exe clean package
```

Installer output will appear under:

- `target/dist/` (a file ending with `.exe`)

## Troubleshooting

### “The application has failed to start because its side-by-side configuration is incorrect”

This Windows error means the **native launcher can’t load a required runtime** (usually a Visual C++ runtime / manifest binding issue).

Things to check:

1. **Run the app in dev mode** first:

   ```powershell
   .\mvnw.cmd javafx:run
   ```

2. **Make sure Visual C++ Redistributable (x64)** is installed.
   - Common fix: install **Microsoft Visual C++ 2015–2022 Redistributable (x64)**.

3. Inspect the Windows side-by-side logs:

   ```powershell
   sxstrace.exe Trace -logfile:%TEMP%\sxstrace.etl
   "C:\Users\argoa\IdeaProjects\gallery-to-telegram-zip\target\dist\azar-tool\azar-tool.exe"
   sxstrace.exe StopTrace
   sxstrace.exe Parse -logfile:%TEMP%\sxstrace.etl -outfile:%TEMP%\sxstrace.txt
   notepad %TEMP%\sxstrace.txt
   ```

4. **Icon file is empty**:
   This repo currently has `src/main/resources/app.ico` with size **0 bytes**. Replace it with a valid `.ico`.
   An invalid icon can lead to broken packaging artifacts.

## Notes for maintainers

- Packaging profile is in `pom.xml` under the Maven profile: `windows-exe`.
- `jpackage` uses dependencies copied into `target/jpackage-input/lib`.
- JavaFX modules are provided via `--module-path target/jpackage-input/lib`.

## License

Internal / personal tool. Add a license if you plan to publish this project.
