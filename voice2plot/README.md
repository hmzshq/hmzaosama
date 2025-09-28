# voice2plot

Vite + React + TypeScript single-page app to go from voice → image → SVG → G-code and stream to a GRBL CNC via Web Serial. Stable Diffusion via local Automatic1111 API.

## Features
- Voice input (English/Arabic) via Web Speech API (`webkitSpeechRecognition`)
- Stable Diffusion txt2img via local Automatic1111 at `http://127.0.0.1:7860/sdapi/v1/txt2img`
- Manual image upload fallback
- Browser vectorization with ImageTracer.js
- SVG → G-code converter with feed rates, Z up/down, dwell, min segment length
- Live previews: image, SVG, toolpath
- Web Serial connection to GRBL with unlock/home/send/pause/resume/stop
- Download generated `.gcode`

## Getting started

1. Install and run the app:

```bash
npm install
npm run dev
```

2. Enable Web Serial API:
- Use Chrome or Edge. Ensure the Web Serial feature is enabled (usually on by default). If needed, visit `chrome://flags` and search for "Experimental Web Platform features".

3. Run Automatic1111 with API enabled:
- Start your Stable Diffusion WebUI with `--api` (e.g., `./webui.sh --api`).
- App expects: `http://127.0.0.1:7860/sdapi/v1/txt2img`.

4. Use the app:
- In the sidebar:
  - Start voice capture, choose language, and view the transcript.
  - Enter or reuse transcript as the Stable Diffusion prompt, set steps/size/sampler, click Generate.
  - Or upload an image instead.
  - Adjust vectorization options, click Vectorize to generate SVG.
  - Set G-code parameters and Generate G-code.
- In the main panel: view Image, SVG, and Toolpath previews.

5. Connect to GRBL via Web Serial:
- Click Connect, choose your Arduino/GRBL serial port from the browser picker.
- On connect the app sends `\r\n` to wake GRBL and shows the banner.
- Use buttons: Unlock (`$X`), Home (`$H`), Send G-code, Pause/Resume, Stop.
- G-code is streamed line by line, waiting for `ok`.

6. Download G-code:
- Click "Download .gcode" to save the generated program.

## Tech stack
- Vite + React + TypeScript
- Zustand for state
- ImageTracer.js in-browser vectorization
- Web Serial API for GRBL streaming

## Notes
- Web Speech API uses `webkitSpeechRecognition` and may require Chrome-based browsers.
- ImageTracer runs fully client-side; heavy images may be slow.
- SVG units are treated as mm in conversion for simplicity; scale input images accordingly upstream if needed.
- Use caution when running CNC machines. Verify paths and run air-cuts first.