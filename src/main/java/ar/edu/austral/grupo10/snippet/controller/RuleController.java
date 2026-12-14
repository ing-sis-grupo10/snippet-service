package ar.edu.austral.grupo10.snippet.controller;

import ar.edu.austral.grupo10.snippet.client.RuleDefinition;
import ar.edu.austral.grupo10.snippet.dto.RuleRequest;
import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.service.RuleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// Las reglas de quien hace el pedido, para un lenguaje. Ej.: GET /rules/lint?language=printscript
@RestController
@RequestMapping("/rules")
public class RuleController {

    private final RuleService service;

    public RuleController(RuleService service) {
        this.service = service;
    }

    @GetMapping("/lint")
    public List<RuleDefinition> lintRules(
            @AuthenticationPrincipal Jwt jwt, @RequestParam String language) {
        return service.get(jwt.getSubject(), language, RuleKind.LINT);
    }

    @PutMapping("/lint")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void saveLintRules(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam String language,
            @RequestBody List<@NotNull @Valid RuleRequest> rules) {
        service.save(jwt.getSubject(), language, RuleKind.LINT, toRules(rules));
    }

    @GetMapping("/format")
    public List<RuleDefinition> formatRules(
            @AuthenticationPrincipal Jwt jwt, @RequestParam String language) {
        return service.get(jwt.getSubject(), language, RuleKind.FORMAT);
    }

    @PutMapping("/format")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void saveFormatRules(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam String language,
            @RequestBody List<@NotNull @Valid RuleRequest> rules) {
        service.save(jwt.getSubject(), language, RuleKind.FORMAT, toRules(rules));
    }

    private static List<Rule> toRules(List<RuleRequest> rules) {
        return rules.stream().map(RuleRequest::toRule).toList();
    }
}
