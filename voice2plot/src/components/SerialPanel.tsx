import React, { useEffect, useRef, useState } from 'react';
import { useAppStore } from '../store/store';

type PortState = {
  port: SerialPort | null;
  writer: WritableStreamDefaultWriter<Uint8Array> | null;
  reader: ReadableStreamDefaultReader<Uint8Array> | null;
};

export const SerialPanel: React.FC = () => {
  const consoleLines = useAppStore((s) => s.serialConsole);
  const pushSerial = useAppStore((s) => s.pushSerial);
  const gcode = useAppStore((s) => s.gcode);
  const [portState, setPortState] = useState<PortState>({ port: null, writer: null, reader: null });
  const [busy, setBusy] = useState(false);
  const [paused, setPaused] = useState(false);
  const queueRef = useRef<string[]>([]);

  useEffect(() => {
    return () => {
      if (portState.reader) portState.reader.releaseLock();
      if (portState.writer) portState.writer.releaseLock();
      if (portState.port) portState.port.close();
    };
  }, [portState]);

  const connect = async () => {
    if (!('serial' in navigator)) {
      pushSerial('Web Serial not supported. Use Chrome/Edge with flag enabled.');
      return;
    }
    try {
      const port = await (navigator as any).serial.requestPort();
      await port.open({ baudRate: 115200 });
      const textDecoder = new TextDecoderStream();
      const textEncoder = new TextEncoder();
      const writable = port.writable as WritableStream<Uint8Array>;
      const readable = port.readable as ReadableStream<Uint8Array>;
      const reader = readable.getReader();
      const writer = writable.getWriter();
      setPortState({ port, reader, writer });

      // Wake GRBL
      await writer.write(textEncoder.encode('\r\n'));
      pushSerial('Sent wake signal');

      // Start reading
      (async () => {
        let buffer = '';
        while (true) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += new TextDecoder().decode(value);
          let idx;
          while ((idx = buffer.indexOf('\n')) >= 0) {
            const line = buffer.slice(0, idx).trim();
            buffer = buffer.slice(idx + 1);
            if (line) pushSerial(line);
            if (line === 'ok') {
              sendNextLine();
            }
          }
        }
      })();
    } catch (e: any) {
      pushSerial('Connect error: ' + e.message);
    }
  };

  const sendLine = async (line: string) => {
    if (!portState.writer) return;
    const enc = new TextEncoder();
    await portState.writer.write(enc.encode(line + '\n'));
  };

  const sendNextLine = () => {
    if (paused || !queueRef.current.length) {
      setBusy(false);
      return;
    }
    const line = queueRef.current.shift()!;
    sendLine(line);
  };

  const streamGcode = async () => {
    if (!gcode) return;
    const lines = gcode.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
    queueRef.current = [...lines];
    setBusy(true);
    sendNextLine();
  };

  return (
    <section style={{ padding: 12 }}>
      <h3>GRBL Serial</h3>
      <div className="row">
        <button onClick={connect} disabled={!!portState.port}>Connect</button>
        <button onClick={() => sendLine('$X')} disabled={!portState.port}>Unlock ($X)</button>
        <button onClick={() => sendLine('$H')} disabled={!portState.port}>Home ($H)</button>
        <button onClick={streamGcode} disabled={!portState.port || !gcode || busy}>Send G-code</button>
        <button onClick={() => setPaused((p) => !p)} disabled={!busy}>{paused ? 'Resume' : 'Pause'}</button>
        <button onClick={() => { queueRef.current = []; setBusy(false); }} disabled={!busy}>Stop</button>
      </div>
      <div style={{ height: 160, overflow: 'auto', border: '1px solid #4443', padding: 8, marginTop: 8, background: '#0002' }}>
        {consoleLines.slice(-500).map((l, i) => (
          <div key={i} style={{ fontFamily: 'ui-monospace, SFMono-Regular, Menlo, monospace', fontSize: 12 }}>{l}</div>
        ))}
      </div>
    </section>
  );
};

