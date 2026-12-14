package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.service.RuleService;
import java.util.List;
import org.springframework.stereotype.Component;

// Junta lo que necesita el lenguaje para lintear o formatear un snippet.
@Component
class RulesRequestFactory {

    private final AssetClient assets;
    private final RuleService rules;
    private final Languages languages;

    RulesRequestFactory(AssetClient assets, RuleService rules, Languages languages) {
        this.assets = assets;
        this.rules = rules;
        this.languages = languages;
    }

    // Las reglas se leen después que el snippet. Si justo cambian, a lo sumo salen reglas nuevas
    // con
    // la revisión vieja, y ese resultado se descarta.
    RulesRequest create(Snippet snippet, int revision, RuleKind kind) {
        String version = snippet.getVersion();
        List<Rule> chosen =
                rules.rulesFor(
                        snippet.getOwnerId(), languages.get(snippet.getLanguage()), version, kind);
        String content = assets.get(snippet.getContentId());
        return new RulesRequest(snippet.getId(), revision, content, version, chosen);
    }
}
