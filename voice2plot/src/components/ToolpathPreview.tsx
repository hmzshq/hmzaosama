import React, { useMemo } from 'react';
import { useAppStore } from '../store/store';

type Segment = { x: number; y: number; penDown: boolean };

function parseGcode(gcode?: string | null): Segment[] {
  if (!gcode) return [];
  const lines = gcode.split(/\r?\n/);
  let x = 0, y = 0, z = 0, penDown = false;
  const segs: Segment[] = [];
  for (const line of lines) {
    const l = line.trim();
    if (l.startsWith('(') || l.startsWith(';') || l === '') continue;
    const mX = l.match(/\bX(-?\d+(?:\.\d+)?)/i);
    const mY = l.match(/\bY(-?\d+(?:\.\d+)?)/i);
    const mZ = l.match(/\bZ(-?\d+(?:\.\d+)?)/i);
    if (mZ) {
      z = parseFloat(mZ[1]);
      penDown = z < 0; // heuristic
    }
    if (mX) x = parseFloat(mX[1]);
    if (mY) y = parseFloat(mY[1]);
    if (/\bG0\b|\bG1\b/.test(l) && (mX || mY)) {
      segs.push({ x, y, penDown });
    }
  }
  return segs;
}

export const ToolpathPreview: React.FC = () => {
  const gcode = useAppStore((s) => s.gcode);
  const segs = useMemo(() => parseGcode(gcode), [gcode]);

  if (!segs.length) return <div className="placeholder">No toolpath</div>;

  const xs = segs.map((s) => s.x);
  const ys = segs.map((s) => s.y);
  const minX = Math.min(...xs), maxX = Math.max(...xs);
  const minY = Math.min(...ys), maxY = Math.max(...ys);
  const width = Math.max(1, maxX - minX);
  const height = Math.max(1, maxY - minY);

  const pathDown: string[] = [];
  const pathUp: string[] = [];
  let lastDown = false;
  segs.forEach((p, i) => {
    const cmd = `${i === 0 || lastDown !== p.penDown ? 'M' : 'L'} ${p.x - minX},${p.y - minY}`;
    (p.penDown ? pathDown : pathUp).push(cmd);
    lastDown = p.penDown;
  });

  return (
    <svg viewBox={`0 0 ${width} ${height}`} width="100%" height="300">
      <rect x={0} y={0} width={width} height={height} fill="#0000" stroke="#8884" />
      <path d={pathUp.join(' ')} fill="none" stroke="#888" strokeWidth={0.5} />
      <path d={pathDown.join(' ')} fill="none" stroke="#0a0" strokeWidth={0.8} />
    </svg>
  );
};

