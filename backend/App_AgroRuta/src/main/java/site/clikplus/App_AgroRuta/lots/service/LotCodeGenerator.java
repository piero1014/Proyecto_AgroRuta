package site.clikplus.App_AgroRuta.lots.service;

import java.time.Clock;
import java.time.Year;

import org.springframework.stereotype.Component;

import site.clikplus.App_AgroRuta.lots.repository.ProductLotRepository;

/**
 * Genera el codigo legible {@code <PREFIJO>-<ANIO>-<SECUENCIA 6 digitos>}, p. ej. LOT-2026-000001.
 * La secuencia proviene de la BD (lot_code_seq) y es global: no se reinicia por anio, por lo que el
 * codigo es unico aunque cambie el anio. El codigo legible NO es el ID interno ni el token publico.
 */
@Component
public class LotCodeGenerator {

    private final ProductLotRepository repository;
    private final LotProperties properties;
    private final Clock clock;

    public LotCodeGenerator(ProductLotRepository repository, LotProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    public String nextCode() {
        long sequence = repository.nextCodeSequence();
        int year = Year.now(clock.withZone(properties.codeZone())).getValue();
        return String.format("%s-%d-%06d", properties.codePrefix(), year, sequence);
    }
}
