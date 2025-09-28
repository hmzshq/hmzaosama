## voice2plot

Vite + React + TypeScript app to go from voice → prompt → image → SVG → G-code, with GRBL streaming via Web Serial.

### Features

- Voice input (Arabic/English) via Web Speech API
- Stable Diffusion via local Automatic1111 (`/sdapi/v1/txt2img`) with manual image upload fallback
- Image → SVG vectorization using ImageTracer.js (client-side)
- SVG → G-code conversion with configurable settings
- GRBL connection and G-code streaming via Web Serial API
- Download generated `.gcode`

### Run

```bash
npm install
npm run dev
```

Open the URL printed by Vite in Chrome/Edge.

### Prerequisites

- Chrome/Edge with Web Serial enabled. Visit `chrome://flags/#enable-experimental-web-platform-features` if needed.
- A GRBL device connected via USB.
- Automatic1111 Stable Diffusion running locally with `--api`:

```bash
./webui.sh --api
# or on Windows
webui-user.bat --api
```

### Usage

1. Voice: Click Start (AR/EN) to dictate a prompt; transcript appears.
2. Stable Diffusion: Enter prompt/negative prompt, steps/sampler/size, click Generate. Or Upload an image.
3. Vectorization: Adjust colors/threshold/blur, click Vectorize Image.
4. G-code: Configure units, absolute/relative, feed, Z up/down, dwell, min segment length. Click Generate G-code, then Download.
5. GRBL: Click Connect to pick the serial port. Use Unlock ($X), Home ($H), Pause/Resume, Stop, and Send G-code. Streaming waits for `ok` between lines. Console shows GRBL responses.

### Notes

- Web Speech API is experimental; best in Chrome.
- Web Serial works on HTTPS or localhost (Vite dev server is allowed).
- The Automatic1111 endpoint is `http://127.0.0.1:7860/sdapi/v1/txt2img`.

