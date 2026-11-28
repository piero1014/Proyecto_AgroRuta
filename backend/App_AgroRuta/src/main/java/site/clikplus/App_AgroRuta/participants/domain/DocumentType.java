package site.clikplus.App_AgroRuta.participants.domain;

/** Documento de identidad del participante (Peru). */
public enum DocumentType {
    /** 8 digitos. */
    DNI("^[0-9]{8}$", "8 digitos"),
    /** 11 digitos. */
    RUC("^[0-9]{11}$", "11 digitos"),
    /** Carne de extranjeria: 9 a 12 caracteres alfanumericos. */
    CE("^[A-Za-z0-9]{9,12}$", "9 a 12 letras o numeros");

    private final String pattern;
    private final String description;

    DocumentType(String pattern, String description) {
        this.pattern = pattern;
        this.description = description;
    }

    public boolean accepts(String number) {
        return number != null && number.matches(pattern);
    }

    public String description() {
        return description;
    }
}
