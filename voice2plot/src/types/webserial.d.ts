export {};

declare global {
  interface SerialPort {
    open(options: { baudRate: number }): Promise<void>;
    close(): Promise<void>;
    readable: ReadableStream<Uint8Array>;
    writable: WritableStream<Uint8Array>;
  }

  interface NavigatorSerial {
    requestPort(): Promise<SerialPort>;
  }

  interface Navigator {
    serial?: NavigatorSerial;
  }

  interface Window {
    webkitSpeechRecognition?: any;
  }
}

