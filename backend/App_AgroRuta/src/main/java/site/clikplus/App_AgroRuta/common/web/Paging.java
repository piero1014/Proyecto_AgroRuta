package site.clikplus.App_AgroRuta.common.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import site.clikplus.App_AgroRuta.common.error.ValidationErrors;

/** Validacion uniforme de page/size (contracts/api-conventions.md, Paginacion). */
public final class Paging {

    public static final int MAX_PAGE_SIZE = 100;

    private Paging() {
    }

    public static PageRequest of(int page, int size, Sort sort) {
        ValidationErrors errors = new ValidationErrors();
        if (page < 0) {
            errors.add("page", "debe ser mayor o igual a 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            errors.add("size", "debe estar entre 1 y " + MAX_PAGE_SIZE);
        }
        errors.throwIfAny();
        return PageRequest.of(page, size, sort);
    }
}
