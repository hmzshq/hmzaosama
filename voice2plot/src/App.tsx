import React from 'react';
import { VoiceInput } from './components/VoiceInput';
import { StableDiffusionPanel } from './components/StableDiffusionPanel';
import { ToolpathPreview } from './components/ToolpathPreview';
import { SerialPanel } from './components/SerialPanel';
import { useAppStore } from './store/store';

export const App: React.FC = () => {
  const svgString = useAppStore((s) => s.svgString);
  const rasterImageUrl = useAppStore((s) => s.rasterImageUrl);
  const gcode = useAppStore((s) => s.gcode);

  return (
    <div className="app">
      <aside className="sidebar">
        <h1>voice2plot</h1>
        <VoiceInput />
        <StableDiffusionPanel />
      </aside>
      <main className="main">
        <section className="previews">
          <div className="panel">
            <h3>Image</h3>
            {rasterImageUrl ? (
              <img src={rasterImageUrl} alt="raster" style={{ maxWidth: '100%', maxHeight: 300 }} />
            ) : (
              <div className="placeholder">No image</div>
            )}
          </div>
          <div className="panel">
            <h3>SVG</h3>
            <div className="svg-preview" dangerouslySetInnerHTML={{ __html: svgString || '' }} />
          </div>
          <div className="panel">
            <h3>Toolpath</h3>
            <ToolpathPreview />
          </div>
        </section>
        <SerialPanel />
        <div className="downloads">
          <button
            disabled={!gcode}
            onClick={() => {
              if (!gcode) return;
              const blob = new Blob([gcode], { type: 'text/plain' });
              const url = URL.createObjectURL(blob);
              const a = document.createElement('a');
              a.href = url;
              a.download = 'output.gcode';
              a.click();
              URL.revokeObjectURL(url);
            }}
          >
            Download .gcode
          </button>
        </div>
      </main>
    </div>
  );
};

