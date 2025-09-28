import React, { useEffect, useRef, useState } from 'react'
import { useAppStore } from '../store'

type SerialPort = any

const SerialPanel: React.FC = () => {
  const [port, setPort] = useState<SerialPort | null>(null)
  const [connected, setConnected] = useState(false)
  const [consoleLines, setConsoleLines] = useState<string[]>([])
  const [busy, setBusy] = useState(false)
  const [gcodeQueue, setGcodeQueue] = useState<string[]>([])
  const readerRef = useRef<ReadableStreamDefaultReader<Uint8Array> | null>(null)
  const writerRef = useRef<WritableStreamDefaultWriter<Uint8Array> | null>(null)
  const okResolverRef = useRef<(() => void) | null>(null)
  const stopRequestedRef = useRef<boolean>(false)
  const { gcode } = useAppStore()

  const log = (line: string) => setConsoleLines(prev => [...prev.slice(-500), line])

  useEffect(() => {
    return () => {
      readerRef.current?.releaseLock()
      writerRef.current?.releaseLock()
      port?.close?.()
    }
  }, [port])

  const connect = async () => {
    try {
      if (!(navigator as any).serial) {
        alert('Web Serial API not available. Use Chrome/Edge and enable the flag.')
        return
      }
      const p: SerialPort = await (navigator as any).serial.requestPort({})
      await p.open({ baudRate: 115200 })
      setPort(p)
      setConnected(true)

      const textDecoder = new TextDecoderStream()
      p.readable.pipeTo(textDecoder.writable)
      const reader = textDecoder.readable.getReader()
      readerRef.current = reader as any
      ;(async () => {
        try {
          while (true) {
            const { value, done } = await reader.read()
            if (done) break
            if (value) {
              for (const line of value.split('\n')) {
                if (line.trim()) log(line.trim())
                if (line.trim() === 'ok') {
                  const resolve = okResolverRef.current
                  okResolverRef.current = null
                  resolve && resolve()
                }
              }
            }
          }
        } catch (e) {
          console.error(e)
        }
      })()

      const textEncoder = new TextEncoder()
      const writer = p.writable.getWriter()
      writerRef.current = writer

      // Wake GRBL
      await writer.write(textEncoder.encode('\r\n'))
      log('> [wake]')
    } catch (e) {
      console.error(e)
      alert('Serial connection failed')
    }
  }

  const sendLine = async (line: string) => {
    if (!writerRef.current) return
    const textEncoder = new TextEncoder()
    await writerRef.current.write(textEncoder.encode(line + '\n'))
    log('> ' + line)
  }

  const cmd = async (c: string) => {
    await sendLine(c)
  }

  const streamGcode = async () => {
    if (!writerRef.current || gcodeQueue.length === 0) return
    setBusy(true)
    stopRequestedRef.current = false
    for (const line of gcodeQueue) {
      if (stopRequestedRef.current) break
      await sendLine(line)
      await new Promise<void>((resolve) => { okResolverRef.current = resolve })
    }
    setBusy(false)
  }

  const onSendGcode = () => {
    const ta = document.getElementById('gcode-input') as HTMLTextAreaElement | null
    if (!ta) return
    const lines = ta.value.split(/\r?\n/).map(l => l.trim()).filter(Boolean)
    setGcodeQueue(lines)
    streamGcode()
  }

  const onLoadGenerated = () => {
    const ta = document.getElementById('gcode-input') as HTMLTextAreaElement | null
    if (!ta) return
    ta.value = gcode
  }

  const pause = async () => {
    if (!writerRef.current) return
    await writerRef.current.write(new Uint8Array([33])) // '!'
    log('> ! [Feed Hold]')
  }

  const resume = async () => {
    if (!writerRef.current) return
    await writerRef.current.write(new Uint8Array([126])) // '~'
    log('> ~ [Resume]')
  }

  const stop = async () => {
    if (!writerRef.current) return
    stopRequestedRef.current = true
    await writerRef.current.write(new Uint8Array([24])) // Ctrl-X
    log('> ^X [Soft Reset]')
  }

  return (
    <div className="serial-panel">
      <div className="row">
        <button onClick={connect} disabled={connected}>Connect</button>
        <button onClick={()=>cmd('$X')} disabled={!connected}>Unlock ($X)</button>
        <button onClick={()=>cmd('$H')} disabled={!connected}>Home ($H)</button>
        <button onClick={onSendGcode} disabled={!connected}>Send G-code</button>
        <button onClick={pause} disabled={!connected}>Pause</button>
        <button onClick={resume} disabled={!connected}>Resume</button>
        <button onClick={stop} disabled={!connected}>Stop</button>
      </div>
      <div className="row">
        <button onClick={onLoadGenerated}>Load Generated G-code</button>
      </div>
      <textarea id="gcode-input" rows={6} placeholder="Paste or generate G-code here..."></textarea>
      <div className="console-view">
        {consoleLines.slice(-200).map((l, i)=>(<div key={i} className="console-line">{l}</div>))}
      </div>
    </div>
  )
}

export default SerialPanel

