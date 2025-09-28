import React, { useEffect, useRef, useState } from 'react';
import { useAppStore } from '../store/store';

type WebkitSpeechRecognition = typeof window extends { webkitSpeechRecognition: infer T } ? T : any;

export const VoiceInput: React.FC = () => {
  const isListening = useAppStore((s) => s.isListening);
  const setListening = useAppStore((s) => s.setListening);
  const transcript = useAppStore((s) => s.transcript);
  const appendTranscript = useAppStore((s) => s.appendTranscript);
  const clearTranscript = useAppStore((s) => s.clearTranscript);
  const language = useAppStore((s) => s.language);
  const setLanguage = useAppStore((s) => s.setLanguage);

  const recognitionRef = useRef<any>(null);
  const [supported, setSupported] = useState<boolean>(false);

  useEffect(() => {
    const w = window as any;
    if (w.webkitSpeechRecognition) {
      setSupported(true);
      const rec: any = new w.webkitSpeechRecognition();
      rec.continuous = true;
      rec.interimResults = true;
      rec.lang = language;

      rec.onresult = (event: any) => {
        let interim = '';
        for (let i = event.resultIndex; i < event.results.length; i++) {
          const result = event.results[i];
          const text = result[0].transcript;
          if (result.isFinal) {
            appendTranscript(text + ' ');
          } else {
            interim += text;
          }
        }
        setInterimText(interim);
      };
      rec.onend = () => {
        setListening(false);
      };
      recognitionRef.current = rec;
    }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (recognitionRef.current) {
      recognitionRef.current.lang = language;
    }
  }, [language]);

  const [interimText, setInterimText] = useState('');

  const start = () => {
    if (!recognitionRef.current) return;
    setInterimText('');
    recognitionRef.current.start();
    setListening(true);
  };
  const stop = () => {
    if (!recognitionRef.current) return;
    recognitionRef.current.stop();
    setListening(false);
  };

  return (
    <section>
      <h3>Voice Input</h3>
      {!supported && <p>Web Speech API not available in this browser.</p>}
      <div className="row">
        <select value={language} onChange={(e) => setLanguage(e.target.value as any)}>
          <option value="en-US">English (US)</option>
          <option value="ar-EG">Arabic (Egypt)</option>
        </select>
        <button onClick={start} disabled={!supported || isListening}>Start</button>
        <button onClick={stop} disabled={!supported || !isListening}>Stop</button>
        <button onClick={clearTranscript}>Clear</button>
      </div>
      <textarea value={transcript + (interimText ? ' ' + interimText : '')} readOnly rows={4} />
    </section>
  );
};

