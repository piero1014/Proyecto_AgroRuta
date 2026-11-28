package site.clikplus.App_AgroRuta.oversight.service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.UUID;

import org.springframework.stereotype.Service;

import site.clikplus.App_AgroRuta.administration.service.AuditService;
import site.clikplus.App_AgroRuta.oversight.service.ActivityService.ActivityFilter;
import site.clikplus.App_AgroRuta.oversight.service.DirectoryService.ParticipantFilter;
import site.clikplus.App_AgroRuta.oversight.service.ListingOversightService.ListingFilter;
import site.clikplus.App_AgroRuta.oversight.service.LotOversightService.LotFilter;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.LotTraceability;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.Place;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.TimelineEntry;

/**
 * Exportacion CSV (ADR-048): usa exactamente los mismos filtros y servicios que las vistas, de modo que el archivo
 * contiene los mismos registros que la pantalla filtrada (sin paginar, hasta {@link #MAX_ROWS}). Respeta los mismos
 * recortes por rol (el fiscalizador no recibe precios ni documento). Cada exportacion queda en la auditoria.
 */
@Service
public class ExportService {

    public static final int MAX_ROWS = 50_000;

    private final ListingOversightService listings;
    private final DirectoryService directory;
    private final ActivityService activity;
    private final LotOversightService lots;
    private final OversightAccess access;
    private final AuditService audit;

    public ExportService(ListingOversightService listings, DirectoryService directory, ActivityService activity,
            LotOversightService lots, OversightAccess access, AuditService audit) {
        this.listings = listings;
        this.directory = directory;
        this.activity = activity;
        this.lots = lots;
        this.access = access;
        this.audit = audit;
    }

    @FunctionalInterface
    private interface Body {
        void write(CsvWriter csv) throws IOException;
    }

    private long run(OutputStream out, Body body) {
        try (CsvWriter csv = new CsvWriter(out)) {
            body.write(csv);
            return csv.rows();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void line(CsvWriter csv, Object... values) {
        try {
            csv.line(values);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public long listings(ListingFilter f, OutputStream out, String filtersDescription) {
        boolean prices = access.canSeeCommercialTerms();
        long n = run(out, csv -> {
            if (prices) {
                csv.header("id", "tipo", "producto", "variedad", "calidad", "cantidad", "disponible", "comprometido",
                        "unidad", "modo_precio", "precio_unitario", "moneda", "participante", "rol", "capacidad_operativa",
                        "ubicacion", "latitud", "longitud", "fecha_publicacion", "fecha_cierre", "dias_en_mercado",
                        "antiguedad", "estado", "lotes");
            } else {
                csv.header("id", "tipo", "producto", "variedad", "calidad", "cantidad", "disponible", "comprometido",
                        "unidad", "participante", "rol", "capacidad_operativa", "ubicacion", "latitud", "longitud",
                        "fecha_publicacion", "fecha_cierre", "dias_en_mercado", "antiguedad", "estado", "lotes");
            }
            listings.forEach(f, MAX_ROWS, r -> {
                if (prices) {
                    line(csv, r.id(), r.listingType(), r.productType(), r.variety(), r.quality(), r.quantity(),
                            r.availableQuantity(), r.committedQuantity(), r.unit(), r.priceMode(), r.unitPrice(),
                            r.currency(), r.participantName(), r.participantRole(), r.actingCapability(),
                            r.locationDescription(), r.latitude(), r.longitude(), r.createdAt(), r.closedAt(), r.ageDays(),
                            r.ageCategory(), r.lotCodes());
                } else {
                    line(csv, r.id(), r.listingType(), r.productType(), r.variety(), r.quality(), r.quantity(),
                            r.availableQuantity(), r.committedQuantity(), r.unit(), r.participantName(),
                            r.participantRole(), r.actingCapability(), r.locationDescription(), r.latitude(),
                            r.longitude(), r.createdAt(), r.closedAt(), r.ageDays(), r.ageCategory(), r.lotCodes());
                }
            });
        });
        audit.record("EXPORT", "PRODUCT_LISTING", null, "dataset=listings; rows=" + n + "; " + filtersDescription);
        return n;
    }

    public long participants(ParticipantFilter f, OutputStream out, String filtersDescription) {
        boolean document = access.canSeeMaskedDocument();
        long n = run(out, csv -> {
            csv.header("id", "nombre", "rol", "tipo", "estado", "fecha_registro", "ubicacion", "zona_operacion",
                    document ? "documento_enmascarado" : "documento", "tipo_negocio", "productos_principales",
                    "vehiculo", "capacidad", "unidad_capacidad", "lotes_registrados", "ofertas_publicadas",
                    "ofertas_activas", "ventas", "necesidades_publicadas", "necesidades_activas", "compras",
                    "transportes_completados", "transportes_activos", "solicitudes_transporte", "ultima_actividad");
            directory.forEach(f, MAX_ROWS, r -> line(csv, r.id(), r.displayName(), r.role(), r.participantType(),
                    r.status(), r.registeredAt(), r.locationDescription(), r.operationZone(), r.documentMasked(),
                    r.businessType(), r.mainProducts(), r.vehicleType(), r.vehicleCapacity(), r.vehicleCapacityUnit(),
                    r.stats().lotsRegistered(), r.stats().offersPublished(), r.stats().offersActive(), r.stats().sales(),
                    r.stats().needsPublished(), r.stats().needsActive(), r.stats().purchases(),
                    r.stats().transportsCompleted(), r.stats().transportsActive(), r.stats().transportRequests(),
                    r.stats().lastActivityAt()));
        });
        audit.record("EXPORT", "PARTICIPANT", null, "dataset=participants; rows=" + n + "; " + filtersDescription);
        return n;
    }

    public long activity(ActivityFilter f, OutputStream out, String filtersDescription) {
        long n = run(out, csv -> {
            csv.header("fecha_hora", "categoria", "tipo", "descripcion", "participante", "contraparte", "producto",
                    "lote", "ubicacion", "cantidad", "unidad", "entidad", "id_entidad");
            activity.forEach(f, MAX_ROWS, r -> line(csv, r.occurredAt(), r.category(), r.type(), r.title(),
                    r.participantName(), r.counterpartName(), r.productType(), r.lotCode(), r.locationDescription(),
                    r.quantity(), r.unit(), r.entityType(), r.entityId()));
        });
        audit.record("EXPORT", "ACTIVITY", null, "dataset=activity; rows=" + n + "; " + filtersDescription);
        return n;
    }

    public long lots(LotFilter f, OutputStream out, String filtersDescription) {
        long n = run(out, csv -> {
            csv.header("codigo", "producto", "variedad", "cantidad", "disponible", "unidad", "productor",
                    "registrado_por", "ubicacion_origen", "latitud", "longitud", "fecha_produccion", "fecha_cosecha",
                    "fecha_registro", "lote_original", "es_original", "etapa", "transportes");
            lots.forEach(f, MAX_ROWS, r -> line(csv, r.code(), r.productType(), r.variety(), r.quantity(),
                    r.availableQuantity(), r.unit(), r.producerName(), r.registrantName(), r.locationDescription(),
                    r.latitude(), r.longitude(), r.productionDate(), r.harvestDate(), r.createdAt(), r.rootLotCode(),
                    r.original(), r.stage(), r.transportCount()));
        });
        audit.record("EXPORT", "LOT", null, "dataset=lots; rows=" + n + "; " + filtersDescription);
        return n;
    }

    private static String place(Place p) {
        return p == null ? null : p.description();
    }

    /** Linea temporal completa de un lote (mismo contenido que la pantalla de trazabilidad). */
    public long traceability(LotTraceability t, OutputStream out) {
        UUID lotId = t.lot().id();
        long n = run(out, csv -> {
            csv.header("lote_consultado", "fecha_hora", "fecha_registro", "etapa", "evento", "lote", "descripcion",
                    "actor", "ubicacion", "latitud", "longitud", "desde", "hacia", "cantidad", "unidad",
                    "operacion_relacionada", "tipo_operacion", "contraparte", "visible_publicamente");
            for (TimelineEntry e : t.timeline()) {
                line(csv, t.lot().code(), e.occurredAt(), e.recordedAt(), e.stage(), e.eventType(), e.lotCode(),
                        e.description(), e.actorName(), place(e.location()),
                        e.location() == null ? null : e.location().latitude(),
                        e.location() == null ? null : e.location().longitude(), place(e.from()), place(e.to()),
                        e.quantity(), e.unit(), e.operationId(), e.operationKind(), e.counterpartName(), e.publicVisible());
            }
        });
        audit.record("EXPORT", "LOT", lotId.toString(), "dataset=traceability; lot=" + t.lot().code() + "; rows=" + n);
        return n;
    }
}
