import ImageTracer from 'imagetracerjs'
import type { VectorOptions } from '../store'

export function rasterToSVG(dataUrl: string, options: VectorOptions): Promise<string> {
  return new Promise((resolve, reject) => {
    const img = new Image()
    img.crossOrigin = 'anonymous'
    img.onload = () => {
      try {
        const tracerOptions: any = {
          colorsampling: 0,
          numberofcolors: options.colors,
          blurradius: options.blurradius,
          blurdelta: 64,
          pathomit: options.pathomit,
          ltres: 1,
          qtres: 1,
          roundcoords: 2,
          desc: false,
          viewbox: true,
          scale: 1,
        }
        ;(ImageTracer as any).imageToSVG(
          img,
          (svgstr: string) => resolve(svgstr),
          tracerOptions,
        )
      } catch (err) {
        reject(err)
      }
    }
    img.onerror = (e) => reject(e)
    img.src = dataUrl
  })
}

