import { useEffect, useState } from 'react';
import { ErrorBox, Loading, Pager, StatusBadge, useApi, useAsync } from '../components/common';
import { formatDate, formatDateTime, formatQuantity } from '../lib/format';
import { Link } from '../router';

type Tab = 'product' | 'transport' | 'negotiations' | 'commercial' | 'logistics';

const TABS: [Tab, string][] = [
  ['product', 'Ofertas y demandas'],
  ['transport', 'Publicaciones de transporte'],
  ['negotiations', 'Negociaciones'],
  ['commercial', 'Acuerdos comerciales'],
  ['logistics', 'Acuerdos logísticos'],
];

const LISTING_TYPE: Record<string, string> = {
  OFFER: 'Oferta',
  PURCHASE_REQUEST: 'Demanda',
  TRANSPORT_OFFER: 'Oferta de transporte',
  TRANSPORT_REQUEST: 'Solicitud de transporte',
};

const STATUS_LABEL: Record<string, string> = {
  ACTIVE: 'Activa',
  FULLY_COMMITTED: 'Comprometida',
  CLOSED: 'Cerrada',
  PENDING: 'Esperando respuesta',
  COUNTEROFFERED: 'Contraoferta',
  ACCEPTED: 'Aceptada',
  REJECTED: 'Rechazada',
  CANCELLED: 'Cancelada',
  EXPIRED: 'Vencida',
};

function Status({ status }: { status: string }) {
  return <StatusBadge status={status} label={STATUS_LABEL[status] ?? status} />;
}

/** Nombre del participante (administración: puede leer participantes). Caché por pestaña. */
const nameCache = new Map<string, Promise<string>>();
function ParticipantName({ id }: { id: string }) {
  const api = useApi();
  const [name, setName] = useState<string | null>(null);
  useEffect(() => {
    let alive = true;
    if (!nameCache.has(id)) nameCache.set(id, api.getParticipant(id).then((p) => p.displayName, () => id.slice(0, 8)));
    nameCache.get(id)!.then((n) => alive && setName(n));
    return () => {
      alive = false;
    };
  }, [api, id]);
  return <span title={id}>{name ?? '…'}</span>;
}

/**
 * Marketplace (administración, solo lectura). Los precios y montos son informativos: no hay pagos ni comisiones
 * en V1. Solo el administrador ve esta vista; los operadores negocian desde la app y el regulador no la ve.
 */
export function MarketplacePage() {
  const [tab, setTab] = useState<Tab>('product');
  return (
    <section>
      <h1>Marketplace</h1>
      <p className="muted small">Vista de administración de solo lectura. Importes informativos: los pagos ocurren fuera de la plataforma.</p>
      <div className="tabs" role="tablist">
        {TABS.map(([k, label]) => (
          <button key={k} type="button" role="tab" aria-selected={tab === k} className={tab === k ? 'active' : undefined} onClick={() => setTab(k)}>
            {label}
          </button>
        ))}
      </div>
      {tab === 'product' && <ProductListings />}
      {tab === 'transport' && <TransportListings />}
      {tab === 'negotiations' && <Negotiations />}
      {tab === 'commercial' && <CommercialAgreements />}
      {tab === 'logistics' && <LogisticsAgreements />}
    </section>
  );
}

function usePaged<T>(load: (page: number) => Promise<{ content: T[]; page: number; totalPages: number; totalElements: number }>, deps: unknown[]) {
  const [page, setPage] = useState(0);
  const state = useAsync(() => load(page), [...deps, page]);
  return { ...state, setPage };
}

function Paged<T>({ state, render }: { state: ReturnType<typeof usePaged<T>>; render: (items: T[]) => React.ReactNode }) {
  if (state.loading) return <Loading />;
  if (state.error) return <ErrorBox error={state.error} onRetry={state.reload} />;
  const d = state.data!;
  return (
    <>
      {d.content.length === 0 ? <p className="muted">Sin registros.</p> : <div className="table-wrap">{render(d.content)}</div>}
      <Pager page={d.page} totalPages={d.totalPages} totalElements={d.totalElements} onPage={state.setPage} />
    </>
  );
}

function ProductListings() {
  const api = useApi();
  const s = usePaged((p) => api.productListings(p, 20), [api]);
  return (
    <Paged
      state={s}
      render={(items) => (
        <table>
          <thead>
            <tr>
              <th>Tipo</th>
              <th>Producto</th>
              <th>Cantidad</th>
              <th>Disponible</th>
              <th>Lugar</th>
              <th>Publicado por</th>
              <th>Precio (informativo)</th>
              <th>Estado</th>
              <th>Publicado</th>
            </tr>
          </thead>
          <tbody>
            {items.map((l) => (
              <tr key={l.id}>
                <td>{LISTING_TYPE[l.listingType]}</td>
                <td>
                  {l.productType}
                  {l.variety ? ` · ${l.variety}` : ''}
                  {l.lotCount > 0 && <div className="small muted">{l.lotCount} lote(s)</div>}
                </td>
                <td className="num">{formatQuantity(l.quantity, l.unit)}</td>
                <td className="num">{formatQuantity(l.availableQuantity, l.unit)}</td>
                <td>{l.locationDescription}</td>
                <td>
                  <ParticipantName id={l.participantId} /> <span className="muted small">({l.actingCapability})</span>
                </td>
                <td className="num">{l.price !== null ? `${l.price} ${l.currency ?? ''}` : l.priceMode ?? '—'}</td>
                <td>
                  <Status status={l.status} />
                </td>
                <td>{formatDateTime(l.createdAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    />
  );
}

function TransportListings() {
  const api = useApi();
  const s = usePaged((p) => api.transportListings(p, 20), [api]);
  return (
    <Paged
      state={s}
      render={(items) => (
        <table>
          <thead>
            <tr>
              <th>Tipo</th>
              <th>Carga / vehículo</th>
              <th>Cantidad</th>
              <th>Ruta</th>
              <th>Fecha</th>
              <th>Publicado por</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            {items.map((l) => (
              <tr key={l.id}>
                <td>{LISTING_TYPE[l.listingType]}</td>
                <td>{l.cargoDescription ?? l.vehicleType ?? '—'}</td>
                <td className="num">{formatQuantity(l.quantity, l.unit)}</td>
                <td>
                  {l.originDescription}
                  {l.destinationDescription ? ` → ${l.destinationDescription}` : ''}
                </td>
                <td>{formatDate(l.requiredDate ?? l.availableFrom)}</td>
                <td>
                  <ParticipantName id={l.participantId} />
                </td>
                <td>
                  <Status status={l.status} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    />
  );
}

function Negotiations() {
  const api = useApi();
  const s = usePaged((p) => api.negotiations(p, 20), [api]);
  return (
    <Paged
      state={s}
      render={(items) => (
        <table>
          <thead>
            <tr>
              <th>Mercado</th>
              <th>Solicitante</th>
              <th>Destinatario</th>
              <th>Propuestas</th>
              <th>Última propuesta</th>
              <th>Estado</th>
              <th>Iniciada</th>
            </tr>
          </thead>
          <tbody>
            {items.map((n) => {
              const last = n.proposals[n.proposals.length - 1];
              return (
                <tr key={n.id}>
                  <td>{n.market === 'PRODUCT' ? 'Productos' : 'Transporte'}</td>
                  <td>
                    <ParticipantName id={n.requester.participantId} /> <span className="muted small">({n.requester.capability})</span>
                  </td>
                  <td>
                    <ParticipantName id={n.recipient.participantId} /> <span className="muted small">({n.recipient.capability})</span>
                  </td>
                  <td className="num">{n.proposals.length}</td>
                  <td className="num">{last ? `${formatQuantity(last.quantity, last.unit)} · ${last.totalAmount} ${last.currency}` : '—'}</td>
                  <td>
                    <Status status={n.effectiveStatus} />
                  </td>
                  <td>{formatDateTime(n.createdAt)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      )}
    />
  );
}

function CommercialAgreements() {
  const api = useApi();
  const s = usePaged((p) => api.commercialAgreements(p, 20), [api]);
  return (
    <Paged
      state={s}
      render={(items) => (
        <table>
          <thead>
            <tr>
              <th>Producto</th>
              <th>Cantidad</th>
              <th>Vendedor</th>
              <th>Comprador</th>
              <th>Lotes</th>
              <th>Importe (informativo)</th>
              <th>Estado</th>
              <th>Aceptado</th>
            </tr>
          </thead>
          <tbody>
            {items.map((a) => (
              <tr key={a.id}>
                <td>
                  {a.productType}
                  {a.variety ? ` · ${a.variety}` : ''}
                </td>
                <td className="num">{formatQuantity(a.quantity, a.unit)}</td>
                <td>
                  <ParticipantName id={a.seller.participantId} />
                </td>
                <td>
                  <ParticipantName id={a.buyer.participantId} />
                </td>
                <td>
                  {a.lots.map((l, i) => (
                    <span key={l.lotId}>
                      {i > 0 && ', '}
                      <Link to={`/admin/lotes/${l.lotId}`}>{l.lotCode}</Link>
                    </span>
                  ))}
                  {a.lots.length === 0 && '—'}
                </td>
                <td className="num">
                  {a.totalAmount} {a.currency}
                </td>
                <td>
                  <Status status={a.status} />
                </td>
                <td>{formatDateTime(a.acceptedAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    />
  );
}

function LogisticsAgreements() {
  const api = useApi();
  const s = usePaged((p) => api.logisticsAgreements(p, 20), [api]);
  return (
    <Paged
      state={s}
      render={(items) => (
        <table>
          <thead>
            <tr>
              <th>Carga</th>
              <th>Ruta</th>
              <th>Fecha de servicio</th>
              <th>Transportista</th>
              <th>Contratante</th>
              <th>Importe (informativo)</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            {items.map((a) => (
              <tr key={a.id}>
                <td>
                  {a.cargoDescription}
                  <div className="small muted">
                    {formatQuantity(a.quantity, a.unit)}
                    {a.refrigerationRequired ? ' · refrigerado' : ''}
                  </div>
                </td>
                <td>
                  {a.pickupLocationDescription} → {a.deliveryLocationDescription}
                </td>
                <td>{formatDate(a.serviceDate)}</td>
                <td>
                  <ParticipantName id={a.carrier.participantId} />
                </td>
                <td>
                  <ParticipantName id={a.shipper.participantId} />
                </td>
                <td className="num">
                  {a.totalAmount} {a.currency}
                </td>
                <td>
                  <Status status={a.status} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    />
  );
}
