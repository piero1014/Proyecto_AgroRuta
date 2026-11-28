const UNIT_LABEL: Record<string, string> = { KG: 'kg', T: 't', BOX: 'cajas', UNIT: 'unidades' };

export function unitLabel(unit: string | null | undefined): string {
  return unit ? (UNIT_LABEL[unit] ?? unit) : '';
}

export function formatQuantity(value: number | null | undefined, unit: string | null | undefined): string {
  if (value === null || value === undefined) return '—';
  return `${Number(value).toLocaleString('es-PE', { maximumFractionDigits: 3 })} ${unitLabel(unit)}`.trim();
}

/** Instante ISO mostrado en hora de Perú. */
export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString('es-PE', { timeZone: 'America/Lima', dateStyle: 'short', timeStyle: 'medium' });
}

/** Fecha calendario YYYY-MM-DD (sin zona). */
export function formatDate(date: string | null | undefined): string {
  if (!date) return '—';
  const [y, m, d] = date.split('-');
  return y && m && d ? `${d}/${m}/${y}` : date;
}

export const TRANSPORT_STATUS_LABEL: Record<string, string> = {
  PENDING: 'Pendiente',
  ASSIGNED: 'Asignado',
  READY: 'Listo',
  IN_TRANSIT: 'En tránsito',
  ARRIVED: 'Llegó a destino',
  DELIVERED: 'Entregado',
  COMPLETED: 'Completado',
  CANCELLED: 'Cancelado',
};

export const EVENT_LABEL: Record<string, string> = {
  LOT_REGISTERED: 'Lote registrado',
  PRODUCED: 'Producción',
  HARVESTED: 'Cosecha',
  RECEIVED: 'Recepción',
  DISPATCHED: 'Despacho',
  IN_TRANSIT: 'En tránsito',
  MOVED: 'Traslado',
  DELIVERED: 'Entrega',
  DELIVERY_REJECTED: 'Cantidad no recibida',
  SUBDIVIDED: 'División',
  CREATED_FROM_SUBDIVISION: 'Creado por división',
  CORRECTION_RECORDED: 'Corrección',
  SALE_AGREED: 'Cantidad comprometida en venta',
  SALE_AGREEMENT_CANCELLED: 'Venta cancelada',
  TRANSFERRED: 'Transferencia de propiedad',
  CONSOLIDATED: 'Consolidación',
};

export function eventLabel(type: string): string {
  return EVENT_LABEL[type] ?? type;
}

export const SCOPE_LABEL: Record<string, string> = {
  OUTDOOR_AMBIENT: 'Ambiente exterior',
  CARGO_COMPARTMENT: 'Aire del compartimento de carga',
};

export const SOURCE_LABEL: Record<string, string> = {
  PHYSICAL_SENSOR: 'Sensor físico',
  MANUAL_READING: 'Lectura manual con instrumento',
  WEATHER_ESTIMATE: 'Estimación meteorológica',
};
