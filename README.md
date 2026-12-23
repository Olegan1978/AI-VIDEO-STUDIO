# AI VIDEO STUDIO

Android application for preparing AI-video projects from one text prompt.

## Implemented
- Russian-language Android interface built with Kotlin and Jetpack Compose.
- Prompt input and output aspect ratios (9:16, 16:9, 1:1).
- Duration presets (15, 30 and 60 seconds).
- Deterministic storyboard template with scene timing, visual/action/camera notes. This is a structured template, **not an AI-generated script**.
- Copyable continuity-aware prompt pack with real line breaks.
- Local project history: up to 30 projects, restore and delete.
- API-key storage encrypted with AES-GCM; encryption key held in Android Keystore.
- GitHub Actions debug APK build.

## Not implemented yet
- LLM-backed script and character-bible generation.
- A working video-provider integration and asynchronous generation-job polling.
- Audio generation, clip assembly, and MP4 export.

The app does not claim to generate a video until a real provider is integrated and the resulting MP4 can be exported. Saving an API key alone does not enable generation.

## Build
Open the Actions tab and download the **AI-VIDEO-STUDIO-debug-apk** artifact from a successful **Android APK** run.

Never commit personal API keys to this repository.
