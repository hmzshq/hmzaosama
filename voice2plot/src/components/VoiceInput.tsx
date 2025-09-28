import React, { useEffect, useRef, useState } from 'react'
import { useAppStore } from '../store'

type WebkitSpeechRecognition = typeof window extends any ? any : never

const VoiceInput: React.FC = () => {
  const { voiceTranscript, setVoiceTranscript } = useAppStore()
  const [listening, setListening] = useState(false)
  const recognitionRef = useRef<any>(null)

  useEffect(() => {
    const SR: any = (window as any).webkitSpeechRecognition
    if (!SR) return
    const rec = new SR()
    rec.continuous = true
    rec.interimResults = true
    rec.lang = 'ar-SA'
    rec.onresult = (event: any) => {
      let interim = ''
      let final = ''
      for (let i = event.resultIndex; i < event.results.length; i++) {
        const transcript = event.results[i][0].transcript
        if (event.results[i].isFinal) final += transcript + ' '
        else interim += transcript
      }
      setVoiceTranscript((final || interim).trim())
    }
    rec.onend = () => setListening(false)
    recognitionRef.current = rec
  }, [setVoiceTranscript])

  const start = (lang: string) => {
    const rec: any = recognitionRef.current
    if (!rec) {
      alert('Web Speech API not supported. Use Chrome-based browser.')
      return
    }
    rec.lang = lang
    setListening(true)
    rec.start()
  }
  const stop = () => {
    const rec: any = recognitionRef.current
    if (rec) rec.stop()
  }

  return (
    <div className="section">
      <h3>Voice Input</h3>
      <div className="row">
        <button onClick={()=>start('ar-SA')} disabled={listening}>Start (AR)</button>
        <button onClick={()=>start('en-US')} disabled={listening}>Start (EN)</button>
        <button onClick={stop} disabled={!listening}>Stop</button>
      </div>
      <textarea value={voiceTranscript} readOnly rows={3} placeholder="Transcript appears here..." />
    </div>
  )
}

export default VoiceInput

