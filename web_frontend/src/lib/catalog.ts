/**
 * Etiquetas de presentación (es-PE). No son datos del servidor: el backend solo guarda códigos.
 * El catálogo de productos replica el de la app operativa (lib/core/util/catalog.dart); un código desconocido
 * se muestra tal cual, legible, con un ícono genérico.
 */

const PRODUCTS: Record<string, [string, string]> = {
  BANANA: ['Banano', '🍌'],
  AVOCADO: ['Palta', '🥑'],
  POTATO: ['Papa', '🥔'],
  MANGO: ['Mango', '🥭'],
  TOMATO: ['Tomate', '🍅'],
  ONION: ['Cebolla', '🧅'],
  CORN: ['Maíz', '🌽'],
  LEMON: ['Limón', '🍋'],
  ORANGE: ['Naranja', '🍊'],
  GRAPE: ['Uva', '🍇'],
  APPLE: ['Manzana', '🍎'],
  CARROT: ['Zanahoria', '🥕'],
  RICE: ['Arroz', '🌾'],
  QUINOA: ['Quinua', '🌾'],
  COFFEE: ['Café', '☕'],
  CACAO: ['Cacao', '🍫'],
  BLUEBERRY: ['Arándano', '🫐'],
  CATTLE: ['Ganado vacuno', '🐄'],
  MILK: ['Leche', '🥛'],
  CHICKEN: ['Pollo', '🐔'],
};

export function productLabel(code: string | null | undefined): string {
  if (!code) return 'Producto';
  const known = PRODUCTS[code];
  if (known) return known[0];
  const s = code.replace(/_/g, ' ').toLowerCase();
  return s.charAt(0).toUpperCase() + s.slice(1);
}

export function productEmoji(code: string | null | undefined): string {
  return (code && PRODUCTS[code]?.[1]) || '📦';
}

export const ROLE_LABEL: Record<string, string> = {
  PRODUCER: 'Productor',
  CARRIER: 'Transportista',
  COLLECTOR: 'Acopiador',
};

export const ROLE_PLURAL: Record<string, string> = {
  PRODUCER: 'Productores',
  CARRIER: 'Transportistas',
  COLLECTOR: 'Acopiadores',
};

export const CAPABILITY_LABEL: Record<string, string> = {
  PRODUCER: 'Productor',
  BUYER: 'Comprador',
  SELLER: 'Vendedor',
  INTERMEDIARY: 'Intermediario',
  COLLECTOR: 'Acopiador',
  CARRIER: 'Transportista',
};

export const LISTING_STATUS_LABEL: Record<string, string> = {
  ACTIVE: 'Activo',
  FULLY_COMMITTED: 'Comprometido',
  CLOSED: 'Cerrado',
};

export const LISTING_STATUS_TONE: Record<string, string> = {
  ACTIVE: 'active',
  FULLY_COMMITTED: 'completed',
  CLOSED: 'muted',
};

/** Antigüedad de una publicación (contrato §15.2): 0–3 días, 4–7, 8–30, más de 30. */
export const AGE_LABEL: Record<string, string> = {
  RECENT: 'Reciente',
  NORMAL: 'Normal',
  OLD: 'Antiguo',
  VERY_OLD: 'Muy antiguo',
};

export const AGE_BUCKETS: [string, string][] = [
  ['LT_24H', 'Menos de 24 horas'],
  ['D1_3', '1–3 días'],
  ['D4_7', '4–7 días'],
  ['D8_30', '8–30 días'],
  ['GT_30', 'Más de 30 días'],
];

export function ageText(days: number): string {
  if (days <= 0) return 'hoy';
  return days === 1 ? 'hace 1 día' : `hace ${days} días`;
}

export const STAGE_LABEL: Record<string, string> = {
  REGISTERED: 'Registrado',
  SCHEDULED: 'Por despachar',
  IN_TRANSPORT: 'En transporte',
  DELIVERED: 'Entregado',
};

export const STAGE_TONE: Record<string, string> = {
  REGISTERED: 'muted',
  SCHEDULED: 'warn',
  IN_TRANSPORT: 'active',
  DELIVERED: 'completed',
};

export const CATEGORY_LABEL: Record<string, string> = {
  LOT: 'Lotes',
  MARKET: 'Mercado',
  NEGOTIATION: 'Negociación',
  COMMERCE: 'Acuerdos',
  TRANSPORT: 'Transporte',
  USERS: 'Usuarios',
};

export const ACTIVITY_ICON: Record<string, string> = {
  LOT: '📦',
  MARKET: '🏷️',
  NEGOTIATION: '🤝',
  COMMERCE: '📝',
  TRANSPORT: '🚚',
  USERS: '👤',
};

/** Pasos de la línea temporal del lote. */
export const TIMELINE_STAGE: Record<string, { label: string; icon: string }> = {
  ORIGIN: { label: 'Producción / origen', icon: '🌱' },
  COMMERCE: { label: 'Comercialización', icon: '🤝' },
  DISPATCH: { label: 'Salida', icon: '📤' },
  TRANSIT: { label: 'En tránsito', icon: '🚚' },
  MOVEMENT: { label: 'Traslado', icon: '🚚' },
  RECEPTION: { label: 'Recepción', icon: '🏪' },
  DELIVERY: { label: 'Entrega', icon: '🏁' },
  GENEALOGY: { label: 'División del lote', icon: '🧩' },
  CORRECTION: { label: 'Corrección', icon: '✏️' },
  OTHER: { label: 'Evento', icon: '•' },
};

export const NEGOTIATION_STATUS_LABEL: Record<string, string> = {
  PENDING: 'Esperando respuesta',
  COUNTEROFFERED: 'Con contraoferta',
  ACCEPTED: 'Aceptada',
  REJECTED: 'Rechazada',
  CANCELLED: 'Cancelada',
  EXPIRED: 'Vencida',
};

export const RECEPTION_LABEL: Record<string, string> = {
  ACCEPTED: 'Aceptada',
  ACCEPTED_WITH_OBSERVATIONS: 'Aceptada con observaciones',
  PARTIAL: 'Parcial',
  REJECTED: 'Rechazada',
};

export const AUDIT_ACTION_LABEL: Record<string, string> = {
  EXPORT: 'Exportación',
  DATA_PURGE: 'Eliminación de datos antiguos',
  USER_CREATED: 'Cuenta creada',
  USER_STATUS_CHANGED: 'Cambio de estado de cuenta',
  PARTICIPANT_CREATED: 'Participante registrado',
};

export function formatMoney(value: number | null | undefined, currency: string | null | undefined): string {
  if (value === null || value === undefined) return '—';
  const symbol = currency === 'PEN' || !currency ? 'S/' : currency;
  return `${symbol} ${Number(value).toLocaleString('es-PE', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

export function formatCount(n: number | null | undefined): string {
  return n === null || n === undefined ? '—' : n.toLocaleString('es-PE');
}
