// Minimal wrapper around ImageTracer.js to convert an image URL to SVG string
import ImageTracer from 'imagetracerjs';

export type TraceOptions = Partial<{
  numberofcolors: number;
  blurradius: number; // 0 disables
  blurdelta: number;
  ltres: number; // line threshold (pixel)
  qtres: number; // curve threshold
  pathomit: number; // px
}>;

export async function loadImage(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => resolve(img);
    img.onerror = reject;
    img.src = url;
  });
}

export async function traceImageUrlToSVG(url: string, options: TraceOptions = {}): Promise<string> {
  const img = await loadImage(url);
  const canvas = document.createElement('canvas');
  canvas.width = img.naturalWidth;
  canvas.height = img.naturalHeight;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas 2D context unavailable');
  ctx.drawImage(img, 0, 0);
  const imageData = ctx.getImageData(0, 0, canvas.width, canvas.height);
  const svgString: string = (ImageTracer as any).imagedataToSVG(imageData, {
    // sensible defaults
    numberofcolors: 8,
    blurradius: 0,
    blurdelta: 20,
    ltres: 1,
    qtres: 1,
    pathomit: 0,
    ...options,
  });
  return svgString;
}

