import React, { useState } from 'react';
import { useAppStore } from '../store/store';

async function txt2img(payload: any): Promise<string | null> {
  try {
    const res = await fetch('http://127.0.0.1:7860/sdapi/v1/txt2img', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(await res.text());
    const data = await res.json();
    if (Array.isArray(data.images) && data.images.length > 0) {
      const b64 = data.images[0];
      return `data:image/png;base64,${b64}`;
    }
  } catch (e) {
    console.error(e);
  }
  return null;
}

export const StableDiffusionPanel: React.FC = () => {
  const { sdPrompt, sdNegative, sdSteps, sdWidth, sdHeight, sdSampler } = useAppStore.getState();
  const setSdSettings = useAppStore((s) => s.setSdSettings);
  const setRasterImageUrl = useAppStore((s) => s.setRasterImageUrl);
  const transcript = useAppStore((s) => s.transcript);

  const [busy, setBusy] = useState(false);

  const onGenerate = async () => {
    setBusy(true);
    const url = await txt2img({
      prompt: useAppStore.getState().sdPrompt || transcript,
      negative_prompt: useAppStore.getState().sdNegative,
      steps: useAppStore.getState().sdSteps,
      width: useAppStore.getState().sdWidth,
      height: useAppStore.getState().sdHeight,
      sampler_name: useAppStore.getState().sdSampler,
    });
    if (url) setRasterImageUrl(url);
    setBusy(false);
  };

  const onUpload = (file: File) => {
    const reader = new FileReader();
    reader.onload = () => {
      setRasterImageUrl(reader.result as string);
    };
    reader.readAsDataURL(file);
  };

  return (
    <section>
      <h3>Stable Diffusion</h3>
      <div>
        <label>Prompt</label>
        <textarea
          rows={3}
          value={sdPrompt}
          onChange={(e) => setSdSettings({ sdPrompt: e.target.value })}
          placeholder="Use transcript if empty"
        />
      </div>
      <div>
        <label>Negative</label>
        <input
          value={sdNegative}
          onChange={(e) => setSdSettings({ sdNegative: e.target.value })}
        />
      </div>
      <div className="row">
        <label style={{ minWidth: 60 }}>Steps</label>
        <input type="number" min={1} max={100} value={sdSteps}
          onChange={(e) => setSdSettings({ sdSteps: Number(e.target.value) })} />
      </div>
      <div className="row">
        <label style={{ minWidth: 60 }}>W×H</label>
        <input type="number" min={64} step={64} value={sdWidth}
          onChange={(e) => setSdSettings({ sdWidth: Number(e.target.value) })} />
        <input type="number" min={64} step={64} value={sdHeight}
          onChange={(e) => setSdSettings({ sdHeight: Number(e.target.value) })} />
      </div>
      <div className="row">
        <label style={{ minWidth: 60 }}>Sampler</label>
        <input value={sdSampler} onChange={(e) => setSdSettings({ sdSampler: e.target.value })} />
      </div>
      <div className="row">
        <button onClick={onGenerate} disabled={busy}>{busy ? 'Generating...' : 'Generate'}</button>
        <label className="row" style={{ gap: 6 }}>
          <input type="file" accept="image/*" onChange={(e) => {
            if (e.target.files && e.target.files[0]) onUpload(e.target.files[0]);
          }} />
        </label>
      </div>
      <VectorAndGcodeControls />
    </section>
  );
};

const VectorAndGcodeControls: React.FC = () => {
  const traceColors = useAppStore((s) => s.traceColors);
  const traceBlur = useAppStore((s) => s.traceBlur);
  const traceThreshold = useAppStore((s) => s.traceThreshold);
  const setTraceSettings = useAppStore((s) => s.setTraceSettings);
  const rasterImageUrl = useAppStore((s) => s.rasterImageUrl);
  const setSvgString = useAppStore((s) => s.setSvgString);
  const setGcode = useAppStore((s) => s.setGcode);

  const feedRateXY = useAppStore((s) => s.feedRateXY);
  const feedRateZ = useAppStore((s) => s.feedRateZ);
  const zUp = useAppStore((s) => s.zUp);
  const zDown = useAppStore((s) => s.zDown);
  const dwellMs = useAppStore((s) => s.dwellMs);
  const minSegmentLength = useAppStore((s) => s.minSegmentLength);
  const setGcodeSettings = useAppStore((s) => s.setGcodeSettings);

  const [busy, setBusy] = useState(false);

  const doVectorize = async () => {
    if (!rasterImageUrl) return;
    setBusy(true);
    const { traceImageUrlToSVG } = await import('../utils/ImageToSVG');
    const svg = await traceImageUrlToSVG(rasterImageUrl, {
      numberofcolors: traceColors,
      blurradius: traceBlur,
      ltres: Math.max(0.1, traceThreshold / 100),
    });
    setSvgString(svg);
    setBusy(false);
  };

  const doGcode = async () => {
    const svgString = useAppStore.getState().svgString;
    if (!svgString) return;
    const { convertSvgToGcode } = await import('../utils/SVG2Gcode');
    const g = convertSvgToGcode(svgString, {
      feedRateXY,
      feedRateZ,
      zUp,
      zDown,
      dwellMs,
      minSegmentLength,
      units: 'G21',
      absolute: 'G90',
    });
    setGcode(g);
  };

  return (
    <div>
      <h4>Vectorization</h4>
      <div className="row">
        <label style={{ minWidth: 80 }}>Colors</label>
        <input type="number" min={2} max={32} value={traceColors}
          onChange={(e) => setTraceSettings({ traceColors: Number(e.target.value) })} />
      </div>
      <div className="row">
        <label style={{ minWidth: 80 }}>Blur</label>
        <input type="number" min={0} max={5} step={1} value={traceBlur}
          onChange={(e) => setTraceSettings({ traceBlur: Number(e.target.value) })} />
      </div>
      <div className="row">
        <label style={{ minWidth: 80 }}>Threshold</label>
        <input type="number" min={1} max={500} step={1} value={traceThreshold}
          onChange={(e) => setTraceSettings({ traceThreshold: Number(e.target.value) })} />
      </div>
      <button onClick={doVectorize} disabled={busy || !rasterImageUrl}>{busy ? 'Tracing...' : 'Vectorize'}</button>

      <h4>G-code</h4>
      <div className="row">
        <label style={{ minWidth: 80 }}>F XY</label>
        <input type="number" value={feedRateXY}
          onChange={(e) => setGcodeSettings({ feedRateXY: Number(e.target.value) })} />
        <label style={{ minWidth: 50 }}>F Z</label>
        <input type="number" value={feedRateZ}
          onChange={(e) => setGcodeSettings({ feedRateZ: Number(e.target.value) })} />
      </div>
      <div className="row">
        <label style={{ minWidth: 80 }}>Z Up</label>
        <input type="number" value={zUp}
          onChange={(e) => setGcodeSettings({ zUp: Number(e.target.value) })} />
        <label style={{ minWidth: 50 }}>Z Down</label>
        <input type="number" value={zDown}
          onChange={(e) => setGcodeSettings({ zDown: Number(e.target.value) })} />
      </div>
      <div className="row">
        <label style={{ minWidth: 80 }}>Dwell ms</label>
        <input type="number" value={dwellMs}
          onChange={(e) => setGcodeSettings({ dwellMs: Number(e.target.value) })} />
        <label style={{ minWidth: 50 }}>Min seg</label>
        <input type="number" step={0.01} value={minSegmentLength}
          onChange={(e) => setGcodeSettings({ minSegmentLength: Number(e.target.value) })} />
      </div>
      <button onClick={doGcode}>Generate G-code</button>
    </div>
  );
};

