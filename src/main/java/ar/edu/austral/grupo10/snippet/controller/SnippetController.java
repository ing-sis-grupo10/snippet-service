package ar.edu.austral.grupo10.snippet.controller;

import ar.edu.austral.grupo10.snippet.client.Relation;
import ar.edu.austral.grupo10.snippet.dto.PageResponse;
import ar.edu.austral.grupo10.snippet.dto.ShareRequest;
import ar.edu.austral.grupo10.snippet.dto.SnippetDetail;
import ar.edu.austral.grupo10.snippet.dto.SnippetFile;
import ar.edu.austral.grupo10.snippet.dto.SnippetRequest;
import ar.edu.austral.grupo10.snippet.dto.SnippetSummary;
import ar.edu.austral.grupo10.snippet.service.BadRequestException;
import ar.edu.austral.grupo10.snippet.service.SnippetService;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// El usuario siempre sale del token (claim "sub"), nunca del request.
@RestController
@RequestMapping("/snippets")
public class SnippetController {

    private static final MediaType TEXT =
            new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8);

    private final SnippetService service;

    public SnippetController(SnippetService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SnippetDetail create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SnippetRequest request) {
        return service.create(jwt.getSubject(), request);
    }

    @PutMapping("/{id}")
    public SnippetDetail update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody SnippetRequest request) {
        return service.update(jwt.getSubject(), id, request);
    }

    // Ej.: GET /snippets?relation=owned&name=hola&valid=true&sort=name,desc&page=0&size=20
    @GetMapping
    public PageResponse<SnippetSummary> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "all") String relation,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) Boolean valid,
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC)
                    Pageable pageable) {
        return service.list(
                jwt.getSubject(), parseRelation(relation), name, language, valid, pageable);
    }

    @GetMapping("/{id}")
    public SnippetDetail get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.get(jwt.getSubject(), id);
    }

    // Content-Disposition: attachment le dice al navegador que lo guarde en vez de mostrarlo.
    @GetMapping("/{id}/download")
    public ResponseEntity<String> download(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean formatted) {
        SnippetFile file = service.download(jwt.getSubject(), id, formatted);
        ContentDisposition disposition =
                ContentDisposition.attachment()
                        .filename(file.name(), StandardCharsets.UTF_8)
                        .build();
        return ResponseEntity.ok()
                .contentType(TEXT)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(file.content());
    }

    @PostMapping("/{id}/share")
    public SnippetDetail share(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody ShareRequest request) {
        return service.share(jwt.getSubject(), id, request.userId());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.delete(jwt.getSubject(), id);
    }

    private static Relation parseRelation(String value) {
        return switch (value) {
            case "owned" -> Relation.OWNED;
            case "shared" -> Relation.SHARED;
            case "all" -> Relation.ALL;
            default -> throw new BadRequestException("relation tiene que ser owned, shared o all");
        };
    }
}
