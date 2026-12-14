package ar.edu.austral.grupo10.snippet.service;

import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.RuleDefinition;
import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.model.UserRules;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.UserRulesRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

// #11 y #14. Qué reglas hay y qué valores aceptan lo define cada lenguaje en su catálogo. Acá solo
// se guarda lo que eligió cada usuario.
@Service
public class RuleService {

    private final UserRulesRepository repository;
    private final SnippetRepository snippets;
    private final TransactionTemplate transaction;
    private final Languages languages;

    public RuleService(
            UserRulesRepository repository,
            SnippetRepository snippets,
            TransactionTemplate transaction,
            Languages languages) {
        this.repository = repository;
        this.snippets = snippets;
        this.transaction = transaction;
        this.languages = languages;
    }

    // El catálogo de la última versión del lenguaje, con lo que el usuario cambió.
    public List<RuleDefinition> get(String userId, String languageName, RuleKind kind) {
        LanguageClient language = languages.get(languageName);
        Map<String, Rule> chosen =
                saved(userId, language, kind).stream()
                        .collect(Collectors.toMap(Rule::name, Function.identity()));
        return language.rules(kind, language.info().defaultVersion()).stream()
                .map(rule -> withChoice(rule, chosen.get(rule.name())))
                .toList();
    }

    // Reemplaza todas las que tenía. Antes las controla el lenguaje: si se guardara una inválida,
    // el usuario ya no podría crear ni editar snippets.
    public void save(String userId, String languageName, RuleKind kind, List<Rule> rules) {
        LanguageClient language = languages.get(languageName);
        language.checkRules(kind, language.info().defaultVersion(), rules);
        UserRules updated = new UserRules(id(userId, language, kind), rules);
        try {
            replace(updated);
        } catch (DataIntegrityViolationException e) {
            // Dos pedidos crearon la fila a la vez. Ahora ya existe, así que se reemplaza.
            replace(updated);
        }
    }

    // #12 y #15. Las reglas nuevas y los snippets por reprocesar se guardan juntos: no puede quedar
    // una cosa sin la otra. Del resto se ocupa JobDispatcher, en segundo plano.
    private void replace(UserRules updated) {
        UserRules.Id id = updated.getId();
        transaction.executeWithoutResult(
                status -> {
                    repository.saveAndFlush(updated);
                    switch (id.kind()) {
                        case LINT -> snippets.startLint(id.userId(), id.language());
                        case FORMAT -> snippets.startFormat(id.userId(), id.language());
                    }
                });
    }

    // Las que se usan para procesar un snippet del usuario. Si el snippet es de una versión
    // anterior del lenguaje, se sacan las que esa versión no tiene: el lenguaje rechaza las que no
    // conoce.
    public List<Rule> rulesFor(
            String ownerId, LanguageClient language, String version, RuleKind kind) {
        List<Rule> chosen = saved(ownerId, language, kind);
        if (chosen.isEmpty()) {
            return chosen;
        }
        Set<String> known =
                language.rules(kind, version).stream()
                        .map(RuleDefinition::name)
                        .collect(Collectors.toSet());
        return chosen.stream().filter(rule -> known.contains(rule.name())).toList();
    }

    private List<Rule> saved(String userId, LanguageClient language, RuleKind kind) {
        return repository
                .findById(id(userId, language, kind))
                .map(UserRules::getRules)
                .orElse(List.of());
    }

    private static RuleDefinition withChoice(RuleDefinition rule, Rule chosen) {
        return chosen == null ? rule : rule.with(chosen);
    }

    private static UserRules.Id id(String userId, LanguageClient language, RuleKind kind) {
        return new UserRules.Id(userId, language.language(), kind);
    }
}
