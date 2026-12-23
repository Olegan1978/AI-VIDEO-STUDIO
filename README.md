# AI VIDEO STUDIO

Android application for preparing and generating short AI-video clips from a text prompt.

## Implemented
- Russian-language Android interface built with Kotlin and Jetpack Compose.
- Prompt input and aspect-ratio controls (9:16, 16:9, 1:1).
- Duration presets (15, 30 and 60 seconds) for storyboard planning.
- Deterministic storyboard template with scene timing, visual/action/camera notes. This is a structured template, **not an AI-generated script**.
- Copyable continuity-aware prompt pack with real line breaks.
- Local project history: up to 30 projects, restore and delete.
- API-key storage encrypted with AES-GCM; encryption key held in Android Keystore.
- Kandinsky video API adapter: create task, poll task status, download MP4.
- 15-second storyboard-guided video generation (Kandinsky 6.5 Preview T2VA) and MP4 saving to Movies/AI Video Studio.
- Provider duration validation (5, 10 or 15 seconds) and MP4 container signature check before saving.
- GitHub Actions debug APK build.

## Provider access
The Kandinsky API documentation describes a bearer-token workflow and the model `kandinsky6.5-preview-t2va`. API tokens and usage limits are issued separately by the provider; users must obtain access before generation can work. The app does not contain a bundled key or promise free/unlimited API use.

## Still in development
- LLM-backed script and character-bible generation.
- Multi-clip generation and stitching for 30/60-second projects; the current one-shot generation action is limited to 15 seconds.
- Background-safe job persistence, retry/resume, and detailed provider-state handling.
- Audio editing, transitions, subtitles, and final export controls.

The app only saves an MP4 after the provider returns a generated video. It does not substitute still images or slides for video generation.

## Build
Open the Actions tab and download the **AI-VIDEO-STUDIO-debug-apk** artifact from a successful **Android APK** run.

Never commit personal API keys to this repository.
