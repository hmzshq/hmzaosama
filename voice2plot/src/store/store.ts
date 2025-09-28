import { create } from 'zustand';

export type SpeechLanguage = 'en-US' | 'ar-EG';

type AppState = {
  // Voice
  isListening: boolean;
  transcript: string;
  language: SpeechLanguage;

  // Images and SVG
  rasterImageUrl: string | null;
  svgString: string | null;

  // G-code
  gcode: string | null;

  // SD settings
  sdPrompt: string;
  sdNegative: string;
  sdSteps: number;
  sdWidth: number;
  sdHeight: number;
  sdSampler: string;

  // Vectorization options
  traceColors: number;
  traceBlur: number;
  traceThreshold: number;

  // G-code settings
  units: 'G21';
  absolute: 'G90';
  feedRateXY: number;
  feedRateZ: number;
  zUp: number;
  zDown: number;
  dwellMs: number;
  minSegmentLength: number;

  // Serial
  serialConsole: string[];

  // Actions
  setListening: (v: boolean) => void;
  appendTranscript: (t: string) => void;
  clearTranscript: () => void;
  setLanguage: (lang: SpeechLanguage) => void;
  setRasterImageUrl: (u: string | null) => void;
  setSvgString: (s: string | null) => void;
  setGcode: (g: string | null) => void;
  pushSerial: (line: string) => void;
  setSdSettings: (p: Partial<Pick<AppState, 'sdPrompt' | 'sdNegative' | 'sdSteps' | 'sdWidth' | 'sdHeight' | 'sdSampler'>>) => void;
  setTraceSettings: (p: Partial<Pick<AppState, 'traceColors' | 'traceBlur' | 'traceThreshold'>>) => void;
  setGcodeSettings: (p: Partial<Pick<AppState, 'feedRateXY' | 'feedRateZ' | 'zUp' | 'zDown' | 'dwellMs' | 'minSegmentLength'>>) => void;
};

export const useAppStore = create<AppState>((set) => ({
  isListening: false,
  transcript: '',
  language: 'en-US',

  rasterImageUrl: null,
  svgString: null,
  gcode: null,

  sdPrompt: '',
  sdNegative: '',
  sdSteps: 20,
  sdWidth: 512,
  sdHeight: 512,
  sdSampler: 'Euler a',

  traceColors: 8,
  traceBlur: 0,
  traceThreshold: 128,

  units: 'G21',
  absolute: 'G90',
  feedRateXY: 1200,
  feedRateZ: 300,
  zUp: 5,
  zDown: -1,
  dwellMs: 200,
  minSegmentLength: 0.1,

  serialConsole: [],

  setListening: (v) => set({ isListening: v }),
  appendTranscript: (t) => set((s) => ({ transcript: s.transcript + t })),
  clearTranscript: () => set({ transcript: '' }),
  setLanguage: (lang) => set({ language: lang }),
  setRasterImageUrl: (u) => set({ rasterImageUrl: u }),
  setSvgString: (sstr) => set({ svgString: sstr }),
  setGcode: (g) => set({ gcode: g }),
  pushSerial: (line) => set((s) => ({ serialConsole: [...s.serialConsole, line] })),
  setSdSettings: (p) => set(p),
  setTraceSettings: (p) => set(p),
  setGcodeSettings: (p) => set(p),
}));

