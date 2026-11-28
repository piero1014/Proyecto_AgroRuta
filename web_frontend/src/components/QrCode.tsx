import { useEffect, useState } from 'react';
import QRCode from 'qrcode';

/** QR de la URL pública del lote, exactamente `publicTraceabilityUrl` del backend (§2.1). */
export function QrCode({ value, size = 180 }: { value: string; size?: number }) {
  const [src, setSrc] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let alive = true;
    QRCode.toDataURL(value, { width: size, margin: 1, errorCorrectionLevel: 'M' }).then(
      (url) => alive && setSrc(url),
      () => alive && setFailed(true),
    );
    return () => {
      alive = false;
    };
  }, [value, size]);
  if (failed) return <p className="error">No se pudo generar el QR.</p>;
  if (!src) return <div style={{ width: size, height: size }} aria-busy="true" />;
  return <img src={src} width={size} height={size} alt={`Código QR de ${value}`} />;
}
