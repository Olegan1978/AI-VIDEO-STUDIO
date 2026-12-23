# AI VIDEO STUDIO

Android application foundation for prompt-driven video creation.

## Implemented
- Russian-language Compose interface.
- Prompt, aspect-ratio and duration controls.
- Local API-key settings screen.
- API credentials encrypted with AES-GCM; encryption key is held by Android Keystore.
- GitHub Actions debug APK build.

## Not implemented yet
- AI script, character bible and storyboard generation.
- A real video-provider adapter and generation job polling.
- Audio generation, clip assembly and MP4 export.

The app does not claim to generate a video until a provider is integrated and the resulting MP4 can be exported. A saved API key alone does not enable generation.

## Build
Open the Actions tab and download the **AI-VIDEO-STUDIO-debug-apk** artifact from a successful **Android APK** run.

Never commit personal API keys to this repository.
