import React, { useMemo, useState } from 'react'
import { useAppStore } from './store'
import VoiceInput from './components/VoiceInput'
import StableDiffusionPanel from './components/StableDiffusionPanel'
import ToolpathPreview from './components/ToolpathPreview'
import SerialPanel from './components/SerialPanel'
import { rasterToSVG } from './utils/ImageToSVG'
import { svgToPolylines, gcodeFromPolylines } from './utils/SVG2Gcode'

const App: React.FC = () => {
  const {
    imageDataUrl, svgContent, polylines, gcode,
    vectorOptions, gcodeSettings,
    setSvgContent, setPolylines, setGcode,
    setVectorOptions, setGcodeSettings,
  } = useAppStore()

  const [isVectorizing, setIsVectorizing] = useState(false)
  const [isGeneratingGcode, setIsGeneratingGcode] = useState(false)

  const handleVectorize = async () => {
    if (!imageDataUrl) return
    setIsVectorizing(true)
    try {
      const svg = await rasterToSVG(imageDataUrl, vectorOptions)
      setSvgContent(svg)
      const pls = await svgToPolylines(svg, 2, 0)
      setPolylines(pls)
    } catch (e) {
      console.error(e)
      alert('Vectorization failed. See console for details.')
    } finally {
      setIsVectorizing(false)
    }
  }

  const handleGcode = async () => {
    if (!svgContent) return
    setIsGeneratingGcode(true)
    try {
      const pls = polylines.length ? polylines : await svgToPolylines(svgContent, 2, gcodeSettings.minSegmentLength)
      const code = gcodeFromPolylines(pls, gcodeSettings)
      setGcode(code)
    } catch (e) {
      console.error(e)
      alert('G-code generation failed. See console for details.')
    } finally {
      setIsGeneratingGcode(false)
    }
  }

  const downloadGcode = () => {
    if (!gcode) return
    const blob = new Blob([gcode], { type: 'text/plain' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = 'output.gcode'
    a.click()
    URL.revokeObjectURL(url)
  }

  const handleVectorOptionChange = (field: 'colors' | 'pathomit' | 'blurradius', value: number) => {
    setVectorOptions({ ...vectorOptions, [field]: value })
  }

  const handleGcodeSettingChange = (field: string, value: number | boolean | string) => {
    setGcodeSettings({ ...gcodeSettings, [field]: value } as any)
  }

  const svgPreview = useMemo(() => (
    <div className="panel">
      <div className="panel-title">SVG Preview</div>
      <div className="panel-body svg-preview" dangerouslySetInnerHTML={{ __html: svgContent || '' }} />
    </div>
  ), [svgContent])

  return (
    <div className="app">
      <div className="sidebar">
        <h2>voice2plot</h2>
        <VoiceInput />
        <StableDiffusionPanel />
        <div className="section">
          <h3>Vectorization</h3>
          <label>
            Colors
            <input type="number" min={1} max={32} value={vectorOptions.colors}
              onChange={e=>handleVectorOptionChange('colors', Number(e.target.value))} />
          </label>
          <label>
            Threshold (pathomit)
            <input type="number" min={0} max={50} value={vectorOptions.pathomit}
              onChange={e=>handleVectorOptionChange('pathomit', Number(e.target.value))} />
          </label>
          <label>
            Blur radius
            <input type="number" min={0} max={5} step={0.5} value={vectorOptions.blurradius}
              onChange={e=>handleVectorOptionChange('blurradius', Number(e.target.value))} />
          </label>
          <button disabled={!imageDataUrl || isVectorizing} onClick={handleVectorize}>
            {isVectorizing ? 'Vectorizing…' : 'Vectorize Image'}
          </button>
        </div>

        <div className="section">
          <h3>G-code Settings</h3>
          <label>
            Units
            <select value={gcodeSettings.units}
              onChange={e=>handleGcodeSettingChange('units', e.target.value)}>
              <option value="G21">G21 (mm)</option>
              <option value="G20">G20 (inch)</option>
            </select>
          </label>
          <label>
            Absolute mode
            <input type="checkbox" checked={gcodeSettings.absolute}
              onChange={e=>handleGcodeSettingChange('absolute', e.target.checked)} />
          </label>
          <label>
            Feed rate (XY)
            <input type="number" value={gcodeSettings.feedRate}
              onChange={e=>handleGcodeSettingChange('feedRate', Number(e.target.value))} />
          </label>
          <label>
            Z Up
            <input type="number" value={gcodeSettings.zUp}
              onChange={e=>handleGcodeSettingChange('zUp', Number(e.target.value))} />
          </label>
          <label>
            Z Down
            <input type="number" value={gcodeSettings.zDown}
              onChange={e=>handleGcodeSettingChange('zDown', Number(e.target.value))} />
          </label>
          <label>
            Dwell (ms)
            <input type="number" value={gcodeSettings.dwellMs}
              onChange={e=>handleGcodeSettingChange('dwellMs', Number(e.target.value))} />
          </label>
          <label>
            Min segment length
            <input type="number" step={0.1} value={gcodeSettings.minSegmentLength}
              onChange={e=>handleGcodeSettingChange('minSegmentLength', Number(e.target.value))} />
          </label>
          <button disabled={!svgContent || isGeneratingGcode} onClick={handleGcode}>
            {isGeneratingGcode ? 'Generating…' : 'Generate G-code'}
          </button>
          <button disabled={!gcode} onClick={downloadGcode}>Download .gcode</button>
        </div>
      </div>

      <div className="main">
        <div className="panels">
          <div className="panel">
            <div className="panel-title">Image Preview</div>
            <div className="panel-body image-preview">
              {imageDataUrl ? <img src={imageDataUrl} alt="input" /> : <div className="placeholder">No image</div>}
            </div>
          </div>
          {svgPreview}
          <div className="panel">
            <div className="panel-title">Toolpath Preview</div>
            <div className="panel-body toolpath-preview">
              <ToolpathPreview />
            </div>
          </div>
        </div>

        <div className="console">
          <SerialPanel />
        </div>
      </div>
    </div>
  )
}

export default App

