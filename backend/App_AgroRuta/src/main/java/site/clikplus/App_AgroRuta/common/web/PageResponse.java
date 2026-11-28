package site.clikplus.App_AgroRuta.common.web;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/** Forma uniforme de respuestas paginadas (contracts/api-conventions.md, seccion Paginacion). */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
