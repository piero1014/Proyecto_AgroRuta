/** Fechas calendario de Lima (UTC-5, sin horario de verano) como YYYY-MM-DD. */

export function todayLima(now: number = Date.now()): string {
  return new Date(now - 5 * 3600 * 1000).toISOString().slice(0, 10);
}

export function addDays(date: string, days: number): string {
  const d = new Date(`${date}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

export function addMonths(date: string, months: number): string {
  const d = new Date(`${date}T12:00:00Z`);
  d.setUTCMonth(d.getUTCMonth() + months);
  return d.toISOString().slice(0, 10);
}

export type PresetKey = 'today' | '7d' | '30d' | '3m' | '6m' | '1y' | 'custom';

export const PRESETS: [PresetKey, string][] = [
  ['today', 'Hoy'],
  ['7d', '7 días'],
  ['30d', '30 días'],
  ['3m', '3 meses'],
  ['6m', '6 meses'],
  ['1y', '1 año'],
  ['custom', 'Personalizado'],
];

/** Intervalo [from, to] (ambos inclusive) de un preajuste, terminando hoy. */
export function presetRange(key: Exclude<PresetKey, 'custom'>, today: string = todayLima()): { from: string; to: string } {
  switch (key) {
    case 'today':
      return { from: today, to: today };
    case '7d':
      return { from: addDays(today, -6), to: today };
    case '30d':
      return { from: addDays(today, -29), to: today };
    case '3m':
      return { from: addDays(addMonths(today, -3), 1), to: today };
    case '6m':
      return { from: addDays(addMonths(today, -6), 1), to: today };
    case '1y':
      return { from: addDays(addMonths(today, -12), 1), to: today };
  }
}

/** Etiqueta corta de un bucket de la serie: 2026-11-26 → "26 nov"; 2026-11 → "nov 2026". */
export function bucketLabel(bucket: string): string {
  if (bucket.length === 7) {
    const [y, m] = bucket.split('-').map(Number);
    return new Date(Date.UTC(y, m - 1, 15)).toLocaleDateString('es-PE', { month: 'short', year: 'numeric', timeZone: 'UTC' });
  }
  const [y, m, d] = bucket.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d, 12)).toLocaleDateString('es-PE', { day: 'numeric', month: 'short', timeZone: 'UTC' });
}

/** Fecha y hora corta de Lima: "21/11 08:30". */
export function shortDateTime(iso: string | null | undefined): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString('es-PE', { timeZone: 'America/Lima', day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false });
}

export function longDate(iso: string | null | undefined): string {
  if (!iso) return '—';
  const d = new Date(iso.length === 10 ? `${iso}T12:00:00Z` : iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleDateString('es-PE', { timeZone: iso.length === 10 ? 'UTC' : 'America/Lima', day: 'numeric', month: 'short', year: 'numeric' });
}

export function timeOnly(iso: string | null | undefined): string {
  if (!iso) return '';
  const d = new Date(iso);
  return d.toLocaleTimeString('es-PE', { timeZone: 'America/Lima', hour: '2-digit', minute: '2-digit', hour12: false });
}

/** Fecha calendario de Lima de un instante ISO (para agrupar la línea temporal por día). */
export function limaDay(iso: string): string {
  return new Date(new Date(iso).getTime() - 5 * 3600 * 1000).toISOString().slice(0, 10);
}
