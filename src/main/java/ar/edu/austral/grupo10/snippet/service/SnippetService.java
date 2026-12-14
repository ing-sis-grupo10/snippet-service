package ar.edu.austral.grupo10.snippet.service;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.LanguageRequestException;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Relation;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.dto.PageResponse;
import ar.edu.austral.grupo10.snippet.dto.SnippetDetail;
import ar.edu.austral.grupo10.snippet.dto.SnippetFile;
import ar.edu.austral.grupo10.snippet.dto.SnippetRequest;
import ar.edu.austral.grupo10.snippet.dto.SnippetSummary;
import ar.edu.austral.grupo10.snippet.model.FormatStatus;
import ar.edu.austral.grupo10.snippet.model.LintViolation;
import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.SnippetSpecifications;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

// Un snippet está repartido en tres servicios: los datos acá, el código en asset-service y los
// permisos en permission-service. No hay una transacción que abarque a los tres, así que cada
// operación sigue el mismo orden:
//   1. Preguntar: permisos, validación y linteo. No guarda nada.
//   2. Preparar: lo que va en otros servicios. Todavía no lo ve nadie.
//   3. Confirmar: una transacción corta en nuestra base, que decide todo de una vez.
// Si se corta antes de confirmar no pasó nada: a lo sumo sobra un archivo o un permiso que nadie
// ve.
// Nunca se llama a otro servicio con la transacción abierta: si tarda, retendría una conexión.
@Service
public class SnippetService {

    private static final Logger LOG = LoggerFactory.getLogger(SnippetService.class);

    private static final Map<String, String> SORT_FIELDS =
            Map.of("name", "name", "language", "language", "valid", "lintStatus");

    private final SnippetRepository repository;
    private final TestCaseRepository testCases;
    private final TransactionTemplate transaction;
    private final SnippetAccess access;
    private final AssetClient assets;
    private final PermissionClient permissions;
    private final Languages languages;
    private final RuleService rules;
    private final UserService users;

    public SnippetService(
            SnippetRepository repository,
            TestCaseRepository testCases,
            TransactionTemplate transaction,
            SnippetAccess access,
            AssetClient assets,
            PermissionClient permissions,
            Languages languages,
            RuleService rules,
            UserService users) {
        this.repository = repository;
        this.testCases = testCases;
        this.transaction = transaction;
        this.access = access;
        this.assets = assets;
        this.permissions = permissions;
        this.languages = languages;
        this.rules = rules;
        this.users = users;
    }

    // #1 y #3
    public SnippetDetail create(String userId, SnippetRequest request) {
        LanguageClient language = languages.get(request.language());
        List<LintViolation> violations = check(userId, language, request);

        UUID id = UUID.randomUUID();
        UUID contentId = UUID.randomUUID();
        prepare(userId, id, contentId, request.content());

        Snippet snippet =
                new Snippet(
                        id,
                        contentId,
                        userId,
                        request.name(),
                        request.description(),
                        language.language(),
                        request.version());
        snippet.startLint();
        snippet.finishLint(violations);
        // save ya es una transacción. Si falla no se limpia: no se sabe si la base llegó a
        // confirmar, y borrar el código de un snippet que existe es peor que dejar uno de más.
        return detail(repository.save(snippet), request.content(), Role.OWNER);
    }

    private void prepare(String userId, UUID id, UUID contentId, String content) {
        try {
            assets.put(contentId, content);
            permissions.grant(userId, id, Role.OWNER);
        } catch (RuntimeException e) {
            tryToDelete(() -> permissions.deleteBySnippet(id));
            tryToDelete(() -> assets.delete(contentId));
            throw e;
        }
    }

    // #2 y #4: solo el owner. El código nuevo va en otro archivo: hasta confirmar sigue vigente el
    // anterior, con sus datos y su linteo.
    public SnippetDetail update(String userId, UUID id, SnippetRequest request) {
        access.requireOwner(userId, id);
        Snippet current = find(id);
        // El lenguaje es opcional al editar: si no viene, queda el que tenía.
        LanguageClient language =
                languages.get(
                        request.language() == null ? current.getLanguage() : request.language());
        List<LintViolation> violations = check(userId, language, request);

        UUID contentId = UUID.randomUUID();
        assets.put(contentId, request.content());

        Snippet updated =
                transaction.execute(
                        status -> {
                            Snippet snippet = findForUpdate(id);
                            snippet.update(
                                    contentId,
                                    request.name(),
                                    request.description(),
                                    language.language(),
                                    request.version());
                            snippet.startLint();
                            snippet.finishLint(violations);
                            snippet.startFormat();
                            // #16: corren después, en segundo plano. No afectan a la edición.
                            testCases.startRuns(id);
                            return snippet;
                        });
        tryToDelete(() -> assets.delete(current.getContentId()));
        return detail(updated, request.content(), Role.OWNER);
    }

    // #5: los IDs accesibles salen de permission-service; los filtros y el orden, de esta base.
    public PageResponse<SnippetSummary> list(
            String userId,
            Relation relation,
            String name,
            String language,
            Boolean valid,
            Pageable pageable) {
        Pageable sorted = translateSort(pageable);
        List<UUID> ids = permissions.snippetIds(userId, relation);
        if (ids.isEmpty()) {
            return PageResponse.from(Page.empty(sorted));
        }
        Page<Snippet> page =
                repository.findAll(
                        SnippetSpecifications.matching(ids, name, language, valid), sorted);
        // Los de toda la página en un solo pedido.
        Map<String, String> owners =
                users.names(page.map(Snippet::getOwnerId).stream().collect(Collectors.toSet()));
        return PageResponse.from(page.map(s -> SnippetSummary.from(s, owners.get(s.getOwnerId()))));
    }

    // #6: OWNER o READ.
    public SnippetDetail get(String userId, UUID id) {
        Role role = access.requireRole(userId, id);
        Snippet snippet = find(id);
        return detail(snippet, assets.get(snippet.getContentId()), role);
    }

    // #13: OWNER o READ. Se formatea con las reglas del owner, lo descargue quien lo descargue. Si
    // todavía no se formateó en segundo plano, se calcula en el momento.
    public SnippetFile download(String userId, UUID id, boolean formatted) {
        access.requireRole(userId, id);
        Snippet snippet = find(id);
        if (formatted && snippet.getFormatStatus() == FormatStatus.DONE) {
            return new SnippetFile(fileName(snippet), assets.get(snippet.getFormattedContentId()));
        }
        String content = assets.get(snippet.getContentId());
        if (formatted) {
            LanguageClient language = languages.get(snippet.getLanguage());
            String version = snippet.getVersion();
            List<Rule> chosen =
                    rules.rulesFor(snippet.getOwnerId(), language, version, RuleKind.FORMAT);
            content = language.format(content, version, chosen);
        }
        return new SnippetFile(fileName(snippet), content);
    }

    // Con la extensión del lenguaje. Si no responde, se descarga igual, sin ella.
    private String fileName(Snippet snippet) {
        String name = snippet.getName();
        try {
            String extension = languages.get(snippet.getLanguage()).info().extension();
            return extension == null || name.endsWith("." + extension)
                    ? name
                    : name + "." + extension;
        } catch (ServiceUnavailableException | LanguageRequestException e) {
            LOG.warn("No se pudo saber la extensión de {}", snippet.getLanguage(), e);
            return name;
        }
    }

    // #7: solo el owner comparte; el otro usuario recibe permiso de lectura.
    public SnippetDetail share(String userId, UUID id, String targetUserId) {
        access.requireOwner(userId, id);
        if (targetUserId.equals(userId)) {
            throw new BadRequestException("No podés compartir un snippet con vos mismo");
        }
        Snippet snippet = find(id);
        SnippetDetail detail = detail(snippet, assets.get(snippet.getContentId()), Role.OWNER);
        // Acá lo que confirma es el permiso: va último.
        permissions.grant(targetUserId, id, Role.READ);
        return detail;
    }

    // Primero la fila: desde ahí el snippet no existe, aunque falle el resto.
    public void delete(String userId, UUID id) {
        access.requireOwner(userId, id);
        Snippet snippet = find(id);
        transaction.executeWithoutResult(
                status -> {
                    testCases.deleteBySnippetId(id);
                    repository.deleteById(id);
                });
        tryToDelete(() -> permissions.deleteBySnippet(id));
        tryToDelete(() -> assets.delete(snippet.getContentId()));
        if (snippet.getFormattedContentId() != null) {
            tryToDelete(() -> assets.delete(snippet.getFormattedContentId()));
        }
    }

    private SnippetDetail detail(Snippet snippet, String content, Role role) {
        String ownerId = snippet.getOwnerId();
        String ownerName = users.names(Set.of(ownerId)).get(ownerId);
        return SnippetDetail.from(snippet, ownerName, content, role);
    }

    private Snippet find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new SnippetNotFoundException(id));
    }

    private Snippet findForUpdate(UUID id) {
        return repository.findForUpdate(id).orElseThrow(() -> new SnippetNotFoundException(id));
    }

    // Valida el código y devuelve lo que encontró el linter con las reglas del owner, que es quien
    // lo crea o lo edita. Es un solo snippet y el usuario está esperando, así que se hace en el
    // momento; a la cola van los linteos de muchos snippets a la vez.
    private List<LintViolation> check(
            String ownerId, LanguageClient language, SnippetRequest request) {
        String version = request.version();
        language.validate(request.content(), version);
        List<Rule> chosen = rules.rulesFor(ownerId, language, version, RuleKind.LINT);
        return language.lint(request.content(), version, chosen).stream()
                .map(d -> new LintViolation(d.rule(), d.message(), d.line(), d.column()))
                .toList();
    }

    // Solo para lo que ya nadie usa: si no se puede borrar, sobra, pero no rompe nada.
    private static void tryToDelete(Runnable delete) {
        try {
            delete.run();
        } catch (RuntimeException e) {
            LOG.warn("No se pudo borrar algo que ya no se usa", e);
        }
    }

    // Pasa los campos de la API a los de la entidad. Termina siempre en el id: sin un desempate,
    // dos
    // snippets con el mismo nombre podrían repetirse o faltar al cambiar de página.
    private static Pageable translateSort(Pageable pageable) {
        List<Sort.Order> orders = new ArrayList<>();
        for (Sort.Order order : pageable.getSort()) {
            String field = SORT_FIELDS.get(order.getProperty());
            if (field == null) {
                throw new BadRequestException("No se puede ordenar por " + order.getProperty());
            }
            orders.add(new Sort.Order(order.getDirection(), field));
        }
        orders.add(Sort.Order.asc("id"));
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
    }
}
