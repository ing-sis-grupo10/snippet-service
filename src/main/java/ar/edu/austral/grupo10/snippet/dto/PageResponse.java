package ar.edu.austral.grupo10.snippet.dto;

import java.util.List;
import org.springframework.data.domain.Page;

// Formato propio y estable para la página, en vez de serializar el Page de Spring.
public record PageResponse<T>(
        List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
