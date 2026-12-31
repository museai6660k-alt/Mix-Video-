# Mix Video — Video Format & Dual-Engine Decoder Compatibility Report

**Video Engine 1 (Primary):** AndroidX Media3 ExoPlayer `1.9.0` (Apache-2.0) + Android `MediaCodec` (preferred for fast hardware decoding & HDR10/HDR10+/Dolby Vision)  
**Video Engine 2 (Universal FFmpeg Fallback):** VideoLAN LibVLC `3.6.5` (`org.videolan.android:libvlc-all:3.6.5`, **LGPL-2.1-or-later**) bundling native FFmpeg (`libavcodec`/`libavformat`), `dav1d` (AV1), `libvpx` (VP8/VP9), `libmpeg2`, `libmatroska`, and Android `MediaCodec` acceleration.  
**App Version:** `20.9.22` (`versionCode = 200923`)  
**Packaged Native ABIs:** `arm64-v8a`, `armeabi-v7a`, `x86_64`  
**Scope Note:** Audio player & audio codec architecture are intentionally unchanged. Subtitle/CC remains removed across both engines.

## Licensing Decision

- **`org.videolan.android:libvlc-all:3.6.5`** is officially distributed under **LGPL-2.1-or-later** on Maven Central and ships real native `.so` FFmpeg/`dav1d`/`libvpx` decoder binaries inside the APK.
- Third-party Media3 FFmpeg extensions (`org.jellyfin.media3:media3-ffmpeg-decoder`, `io.github.anilbeesetti:nextlib-media3ext`) are **GPL-3.0**, so they were intentionally **not** used.

---

## 1. Root Causes Fixed in v20.9.22

1. **Missing Native FFmpeg Binaries:** Previous versions only shipped stock Media3 (`MediaCodec`) with zero bundled FFmpeg demuxers/decoders.
2. **Forced Container MIME Hints:** `MixVideoPlayerEngine.createMediaItem()` previously forced container MIME types on local files, risking extractor mismatch on misnamed containers. It now leaves MIME unset so Media3 always sniffs magic bytes.
3. **Stripped Extensions in `VideoItem.title`:** MediaStore `TITLE` omits file extensions. Both players now call `MediaFormatCatalog.resolveFileNameHint(displayName, path, title, uri)`.
4. **Silent Black Screen with Audio:** Media3 can play audio without firing `onPlayerError` when a video track has no supported `MediaCodec`. `findUnsupportedVideoMime(tracks)` now catches this and immediately hands off to LibVLC FFmpeg.
5. **SAF / `content://` Streaming in LibVLC:** `LibVlcVideoPlayerController` opens `content://` URIs via `ContentResolver.openFileDescriptor(uri, "r")` → `Media(libVLC, pfd.fileDescriptor)` without loading full videos into RAM.

---

## 2. Video Container Support Matrix

| Container / Ext | Primary Engine | Fallback / Support Notes |
|---|---|---|
| **MP4, M4V, MOV, 3GP, 3G2, F4V** | Media3 HW | Automatic fallback to LibVLC HW → LibVLC Pure FFmpeg SW |
| **MKV, WebM** | Media3 HW | Multi-track audio, HDR; LibVLC FFmpeg fallback for Hi10P/VC-1/MPEG-2 |
| **AVI, FLV** | Media3 HW | Automatic fallback to LibVLC HW → LibVLC FFmpeg SW |
| **TS, MTS, M2TS, MPEG, MPG** | Media3 HW | Broadcast/AVCHD/Blu-ray; LibVLC FFmpeg/libmpeg2 fallback |
| **WMV, ASF, RM, RMVB, DivX, MXF, DVR-MS, WTV, NSV, Y4M, NUT, IVF, AMV, MOD, TOD, VRO, GXF, PVA, OGV, VOB, MPE, MPV** | **LibVLC HW (Pre-Routed)** | Real bundled FFmpeg demuxing + automatic fallback to LibVLC Pure FFmpeg SW |
| **R3D** | Unsupported | Proprietary RED RAW cinema format requires RED SDK |

## 3. Video Codec Support Matrix

| Codec | Engine / Mode | Notes |
|---|---|---|
| **H.264 / AVC, H.265 / HEVC** | **Media3 HW** → LibVLC HW → FFmpeg SW | 8/10-bit (12-bit/Hi10P via LibVLC FFmpeg) |
| **VP8, VP9** | **Media3 HW** → LibVLC `libvpx` / FFmpeg SW | Including VP9 Profile 2 (10-bit) |
| **AV1** | **HW / `c2.android.av1`** → LibVLC `dav1d` SW | Software decoding via bundled `dav1d` |
| **MPEG-1, MPEG-2, MPEG-4 Part 2, DivX, Xvid** | **MediaCodec / LibVLC FFmpeg & `libmpeg2`** | Includes DivX/Xvid GMC/Qpel |
| **MJPEG, JPEG 2000, Theora, VC-1, WMV1/2/3, RealVideo** | **LibVLC Bundled FFmpeg** | Software decoded when HW lacks codec |
| **ProRes, DNxHD / DNxHR, CineForm** | **LibVLC Bundled FFmpeg** | Build-dependent CPU performance for high bitrates |
| **FFV1, HuffYUV, Lagarith, HAP** | **LibVLC / Build-Dependent** | Handled where compiled in LibVLC FFmpeg |
| **H.266 / VVC** | **Device / Build-Dependent** | Requires OEM MediaCodec VVC or future FFmpeg decoder build |

## 4. HDR & Color Preservation

- **SDR (BT.709 / BT.601, 8-bit):** Preserved accurately; never falsely labeled HDR.
- **HDR10 / HDR10+ / HLG (BT.2020, 10-bit):** Handled preferentially by Media3 + `MediaCodec` hardware pipeline for native display tone/color fidelity.
- **Dolby Vision:** Device/license-dependent via OEM `MediaCodec`; no software emulation.

## 5. Loop-Safe Dual-Engine Fallback Chain

1. **Media3 ExoPlayer (HW preferred)** — Fast path for modern containers & HDR.
2. **LibVLC HW (`mediacodec,all` + FFmpeg fallback)** — Pre-routed for legacy/broadcast containers, or triggered automatically on Media3 container/video error or unsupported video track. Includes a 3.5s `Vout` watchdog to catch silent black screens.
3. **LibVLC Pure FFmpeg SW (`avcodec,all`)** — Disables MediaCodec direct rendering to guarantee software decoding of tricky profiles (Hi10P, VC-1, WMV, RealVideo, ProRes, etc.).
4. **Honest Error Diagnosis** — If even pure FFmpeg fails, stops cleanly without looping and displays the exact container, codec/MIME, and failure reason.
