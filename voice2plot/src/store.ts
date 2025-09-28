import { create } from 'zustand'

export type VectorOptions = {
  colors: number
  pathomit: number
  blurradius: number
}

export type Polyline = { points: { x: number; y: number }[] }

export type GcodeSettings = {
  units: 'G21' | 'G20'
  absolute: boolean
  feedRate: number
  zUp: number
  zDown: number
  dwellMs: number
  minSegmentLength: number
}

type AppState = {
  voiceTranscript: string
  sdPrompt: string
  sdNegativePrompt: string
  sdSteps: number
  sdWidth: number
  sdHeight: number
  sdSampler: string
  imageDataUrl?: string
  svgContent?: string
  polylines: Polyline[]
  gcode: string
  vectorOptions: VectorOptions
  gcodeSettings: GcodeSettings
  setVoiceTranscript: (t: string) => void
  setImageDataUrl: (u?: string) => void
  setSvgContent: (s?: string) => void
  setPolylines: (p: Polyline[]) => void
  setGcode: (g: string) => void
  setVectorOptions: (o: VectorOptions) => void
  setGcodeSettings: (s: GcodeSettings) => void
  setSdPrompt: (s: string) => void
  setSdNegativePrompt: (s: string) => void
  setSdSteps: (n: number) => void
  setSdSize: (w: number, h: number) => void
  setSdSampler: (s: string) => void
}

export const useAppStore = create<AppState>((set) => ({
  voiceTranscript: '',
  sdPrompt: '',
  sdNegativePrompt: '',
  sdSteps: 20,
  sdWidth: 512,
  sdHeight: 512,
  sdSampler: 'Euler a',
  imageDataUrl: undefined,
  svgContent: undefined,
  polylines: [],
  gcode: '',
  vectorOptions: { colors: 2, pathomit: 2, blurradius: 0 },
  gcodeSettings: {
    units: 'G21',
    absolute: true,
    feedRate: 1000,
    zUp: 5,
    zDown: -1,
    dwellMs: 250,
    minSegmentLength: 0.5,
  },
  setVoiceTranscript: (t) => set({ voiceTranscript: t }),
  setImageDataUrl: (u) => set({ imageDataUrl: u }),
  setSvgContent: (s) => set({ svgContent: s }),
  setPolylines: (p) => set({ polylines: p }),
  setGcode: (g) => set({ gcode: g }),
  setVectorOptions: (o) => set({ vectorOptions: o }),
  setGcodeSettings: (s) => set({ gcodeSettings: s }),
  setSdPrompt: (s) => set({ sdPrompt: s }),
  setSdNegativePrompt: (s) => set({ sdNegativePrompt: s }),
  setSdSteps: (n) => set({ sdSteps: n }),
  setSdSize: (w, h) => set({ sdWidth: w, sdHeight: h }),
  setSdSampler: (s) => set({ sdSampler: s }),
}))

