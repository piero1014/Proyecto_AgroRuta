package site.clikplus.App_AgroRuta.traceability.domain;

/** Ubicacion asociada a un evento. Las coordenadas son opcionales y nunca se exponen publicamente. */
public record EventLocation(String description, Double latitude, Double longitude) {
}
