import React, { useState } from 'react'
import { useAppStore } from '../store'

const API_URL = 'http://127.0.0.1:7860/sdapi/v1/txt2img'

const StableDiffusionPanel: React.FC = () => {
  const {
    sdPrompt, sdNegativePrompt, sdSteps, sdWidth, sdHeight, sdSampler,
    setSdPrompt, setSdNegativePrompt, setSdSteps, setSdSize, setSdSampler,
    setImageDataUrl,
  } = useAppStore()
  const [loading, setLoading] = useState(false)

  const generate = async () => {
    setLoading(true)
    try {
      const payload = {
        prompt: sdPrompt,
        negative_prompt: sdNegativePrompt,
        steps: sdSteps,
        width: sdWidth,
        height: sdHeight,
        sampler_name: sdSampler,
      }
      const res = await fetch(API_URL, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      })
      if (!res.ok) throw new Error('Automatic1111 API error: ' + res.status)
      const data = await res.json()
      if (data && data.images && data.images[0]) {
        const b64 = data.images[0]
        setImageDataUrl('data:image/png;base64,' + b64)
      }
    } catch (e) {
      console.error(e)
      alert('Stable Diffusion request failed. Ensure Automatic1111 is running with --api')
    } finally {
      setLoading(false)
    }
  }

  const onFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return
    const reader = new FileReader()
    reader.onload = () => {
      setImageDataUrl(reader.result as string)
    }
    reader.readAsDataURL(file)
  }

  return (
    <div className="section">
      <h3>Stable Diffusion</h3>
      <label>
        Prompt
        <textarea rows={3} value={sdPrompt} onChange={e=>setSdPrompt(e.target.value)} />
      </label>
      <label>
        Negative Prompt
        <textarea rows={2} value={sdNegativePrompt} onChange={e=>setSdNegativePrompt(e.target.value)} />
      </label>
      <div className="grid-2">
        <label>
          Steps
          <input type="number" min={1} max={150} value={sdSteps} onChange={e=>setSdSteps(Number(e.target.value))} />
        </label>
        <label>
          Sampler
          <select value={sdSampler} onChange={e=>setSdSampler(e.target.value)}>
            <option>Euler a</option>
            <option>Euler</option>
            <option>DDIM</option>
            <option>DPM++ 2M Karras</option>
          </select>
        </label>
        <label>
          Width
          <input type="number" min={64} step={64} value={sdWidth} onChange={e=>setSdSize(Number(e.target.value), sdHeight)} />
        </label>
        <label>
          Height
          <input type="number" min={64} step={64} value={sdHeight} onChange={e=>setSdSize(sdWidth, Number(e.target.value))} />
        </label>
      </div>
      <div className="row">
        <button onClick={generate} disabled={loading || !sdPrompt}>{loading ? 'Generating…' : 'Generate'}</button>
        <label className="file-btn">
          Upload Image
          <input type="file" accept="image/*" onChange={onFile} />
        </label>
      </div>
    </div>
  )
}

export default StableDiffusionPanel

