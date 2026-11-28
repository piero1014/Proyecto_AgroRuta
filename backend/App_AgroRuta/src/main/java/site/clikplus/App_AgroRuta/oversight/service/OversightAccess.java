package site.clikplus.App_AgroRuta.oversight.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import site.clikplus.App_AgroRuta.security.domain.UserRole;
import site.clikplus.App_AgroRuta.security.service.Actor;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;

/**
 * Que puede ver cada rol en las vistas de supervision (ADR-048). El acceso a las rutas lo decide SecurityConfig
 * (ADMIN y REGULATOR); aqui solo se recortan campos:
 * <ul>
 * <li>REGULATOR (fiscalizador): sin precios ni montos, sin documento de identidad.</li>
 * <li>ADMIN: precios publicados y montos de acuerdos; documento enmascarado.</li>
 * </ul>
 * Ningun rol recibe telefono ni correo de los participantes en estas vistas.
 */
@Component
public class OversightAccess {

    private final CurrentActor currentActor;

    public OversightAccess(CurrentActor currentActor) {
        this.currentActor = currentActor;
    }

    public Optional<Actor> actor() {
        return currentActor.get();
    }

    public boolean isRegulator() {
        return currentActor.get().map(a -> a.role() == UserRole.REGULATOR).orElse(false);
    }

    /** Precios y montos: solo administracion (sin autenticacion, en pruebas de dominio, se muestran). */
    public boolean canSeeCommercialTerms() {
        return !isRegulator();
    }

    public boolean canSeeMaskedDocument() {
        return !isRegulator();
    }

    /** Documento enmascarado: tipo y ultimos 3 caracteres (p. ej. {@code DNI •••••678}). */
    public static String maskDocument(String type, String number) {
        if (number == null || number.isBlank()) {
            return null;
        }
        String n = number.trim();
        String tail = n.length() <= 3 ? n : n.substring(n.length() - 3);
        return (type == null ? "" : type + " ") + "•".repeat(Math.max(0, Math.min(n.length() - tail.length(), 8))) + tail;
    }
}
