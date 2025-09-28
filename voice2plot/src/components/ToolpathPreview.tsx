import React, { useEffect, useRef } from 'react'
import { useAppStore } from '../store'

const ToolpathPreview: React.FC = () => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null)
  const { polylines } = useAppStore()

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    if (!ctx) return

    const width = canvas.width
    const height = canvas.height
    ctx.clearRect(0, 0, width, height)
    ctx.fillStyle = '#1f2937'
    ctx.fillRect(0,0,width,height)
    ctx.strokeStyle = '#10b981'
    ctx.lineWidth = 1

    // Fit polylines into canvas with simple normalization
    let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity
    for (const pl of polylines) {
      for (const p of pl.points) {
        minX = Math.min(minX, p.x)
        minY = Math.min(minY, p.y)
        maxX = Math.max(maxX, p.x)
        maxY = Math.max(maxY, p.y)
      }
    }
    if (!isFinite(minX) || polylines.length === 0) return
    const pad = 10
    const scaleX = (width - 2*pad) / (maxX - minX || 1)
    const scaleY = (height - 2*pad) / (maxY - minY || 1)
    const scale = Math.min(scaleX, scaleY)

    ctx.save()
    ctx.translate(pad, height - pad)
    ctx.scale(scale, -scale)
    ctx.translate(-minX, -minY)
    for (const pl of polylines) {
      ctx.beginPath()
      for (let i = 0; i < pl.points.length; i++) {
        const p = pl.points[i]
        if (i === 0) ctx.moveTo(p.x, p.y)
        else ctx.lineTo(p.x, p.y)
      }
      ctx.stroke()
    }
    ctx.restore()
  }, [polylines])

  return (
    <canvas ref={canvasRef} width={400} height={300} />
  )
}

export default ToolpathPreview

