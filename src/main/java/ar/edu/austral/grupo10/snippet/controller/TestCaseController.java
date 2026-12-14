package ar.edu.austral.grupo10.snippet.controller;

import ar.edu.austral.grupo10.snippet.client.TestRunResult;
import ar.edu.austral.grupo10.snippet.dto.TestCaseRequest;
import ar.edu.austral.grupo10.snippet.dto.TestCaseResponse;
import ar.edu.austral.grupo10.snippet.service.TestCaseService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/snippets/{snippetId}/tests")
public class TestCaseController {

    private final TestCaseService service;

    public TestCaseController(TestCaseService service) {
        this.service = service;
    }

    @GetMapping
    public List<TestCaseResponse> list(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID snippetId) {
        return service.list(jwt.getSubject(), snippetId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TestCaseResponse create(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID snippetId,
            @Valid @RequestBody TestCaseRequest request) {
        return service.create(jwt.getSubject(), snippetId, request);
    }

    @PutMapping("/{testId}")
    public TestCaseResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID snippetId,
            @PathVariable UUID testId,
            @Valid @RequestBody TestCaseRequest request) {
        return service.update(jwt.getSubject(), snippetId, testId, request);
    }

    @DeleteMapping("/{testId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID snippetId,
            @PathVariable UUID testId) {
        service.delete(jwt.getSubject(), snippetId, testId);
    }

    @PostMapping("/{testId}/run")
    public TestRunResult run(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID snippetId,
            @PathVariable UUID testId) {
        return service.run(jwt.getSubject(), snippetId, testId);
    }
}
