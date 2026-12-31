Avangar 0.24.0 parallel-install build triggered
Gradle dependency-resolved build 2026-12-30T19:30Z

Fallback Maven mirrors added for CodeAssist dependency resolution.
Image editor rendering moved off the UI thread with stale-render cancellation.

Bitmap lifetime fix: defer old image recycling until queued renders finish; avoid recycling worker-owned bitmaps during Activity teardown.

Unified package identity restored; version 0.24.1.

Build 0.24.1 unified artifact path corrected; rebuild after workflow fix.
