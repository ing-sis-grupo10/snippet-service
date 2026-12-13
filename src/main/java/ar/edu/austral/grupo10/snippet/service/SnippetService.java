package ar.edu.austral.grupo10.snippet.service;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.Diagnostic;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.PrintScriptClient;
import ar.edu.austral.grupo10.snippet.client.Relation;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.dto.PageResponse;
import ar.edu.austral.grupo10.snippet.dto.SnippetDetail;
import ar.edu.austral.grupo10.snippet.dto.SnippetRequest;
import ar.edu.austral.grupo10.snippet.dto.SnippetSummary;
import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import ar.edu.austral.grupo10.snippet.model.LintIssue;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.SnippetSpecifications;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SnippetService {

    private static final String LANGUAGE = "printscript";

    private final SnippetRepository repository;
    private final AssetClient assets;
    private final PermissionClient permissions;
    private final PrintScriptClient printScript;
    private final TestCaseRepository testCases;

    public SnippetService(
            SnippetRepository repository,
            AssetClient assets,
            PermissionClient permissions,
            PrintScriptClient printScript,
            TestCaseRepository testCases) {
        this.repository = repository;
        this.assets = assets;
        this.permissions = permissions;
        this.printScript = printScript;
        this.testCases = testCases;
    }

    // #1 y #3: valida, guarda los datos acá, el contenido en el asset-service y el permiso OWNER.
    @Transactional
    public SnippetDetail create(String userId, SnippetRequest request) {
        requireText(request.name(), "name");
        requireText(request.version(), "version");
        requireText(request.content(), "content");
        if (!LANGUAGE.equalsIgnoreCase(request.language())) {
            throw new IllegalArgumentException("Lenguaje no soportado: " + request.language());
        }
        validate(request.content(), request.version());

        Snippet snippet =
                repository.save(
                        new Snippet(
                                userId,
                                request.name(),
                                request.description(),
                                LANGUAGE,
                                request.version()));
        try {
            assets.put(snippet.getId(), request.content());
            permissions.grant(userId, snippet.getId(), Role.OWNER);
            lint(snippet, request.content());
        } catch (RuntimeException e) {
            cleanUp(snippet.getId(), e);
            throw e;
        }
        return SnippetDetail.from(snippet, request.content(), Role.OWNER);
    }

    // La transacción solo deshace nuestra base: lo guardado en otros servicios se borra a mano.
    private void cleanUp(UUID id, RuntimeException cause) {
        tryUndo(() -> permissions.deleteBySnippet(id), cause);
        tryUndo(() -> assets.delete(id), cause);
    }

    // Si la limpieza también falla, no puede tapar el error original.
    private static void tryUndo(Runnable undo, RuntimeException cause) {
        try {
            undo.run();
        } catch (RuntimeException undoError) {
            cause.addSuppressed(undoError);
        }
    }

    // #2 y #4: solo el owner.
    @Transactional
    public SnippetDetail update(String userId, UUID id, SnippetRequest request) {
        Snippet snippet = findAccessible(userId, id);
        requireOwner(userId, id);
        requireText(request.name(), "name");
        requireText(request.version(), "version");
        requireText(request.content(), "content");
        validate(request.content(), request.version());

        snippet.update(request.name(), request.description(), request.version());
        assets.put(id, request.content());
        lint(snippet, request.content());
        return SnippetDetail.from(snippet, request.content(), Role.OWNER);
    }

    // #5: los IDs accesibles salen de permission-service; los filtros y el orden, de esta base.
    @Transactional(readOnly = true)
    public PageResponse<SnippetSummary> list(
            String userId,
            Relation relation,
            String name,
            String language,
            Boolean valid,
            Pageable pageable) {
        List<UUID> ids = permissions.snippetIds(userId, relation);
        if (ids.isEmpty()) {
            return PageResponse.from(Page.empty(pageable));
        }
        Page<SnippetSummary> page =
                repository
                        .findAll(
                                SnippetSpecifications.matching(ids, name, language, valid),
                                pageable)
                        .map(SnippetSummary::from);
        return PageResponse.from(page);
    }

    // #6: OWNER o READ.
    @Transactional(readOnly = true)
    public SnippetDetail get(String userId, UUID id) {
        Snippet snippet = findAccessible(userId, id);
        Role role = permissions.roleOf(userId, id).orElseThrow();
        return SnippetDetail.from(snippet, assets.get(id), role);
    }

    // #7: solo el owner comparte; el otro usuario recibe permiso de lectura.
    @Transactional(readOnly = true)
    public SnippetDetail share(String userId, UUID id, String targetUserId) {
        Snippet snippet = findAccessible(userId, id);
        requireOwner(userId, id);
        requireText(targetUserId, "userId");
        if (targetUserId.equals(userId)) {
            throw new IllegalArgumentException("No podés compartir un snippet con vos mismo");
        }
        permissions.grant(targetUserId, id, Role.READ);
        return SnippetDetail.from(snippet, assets.get(id), Role.OWNER);
    }

    // Para el buscador de "compartir": no tiene sentido ofrecerse a uno mismo.
    public List<UserResponse> searchUsers(String userId, String search) {
        return permissions.searchUsers(search).stream()
                .filter(user -> !user.id().equals(userId))
                .toList();
    }

    @Transactional
    public void delete(String userId, UUID id) {
        Snippet snippet = findAccessible(userId, id);
        requireOwner(userId, id);
        assets.delete(id);
        permissions.deleteBySnippet(id);
        testCases.deleteBySnippetId(id);
        repository.delete(snippet);
    }

    // Si no existe o el usuario no tiene ningún permiso, para él "no existe".
    public Snippet findAccessible(String userId, UUID id) {
        if (permissions.roleOf(userId, id).isEmpty()) {
            throw new SnippetNotFoundException(id);
        }
        return repository.findById(id).orElseThrow(() -> new SnippetNotFoundException(id));
    }

    public void requireOwner(String userId, UUID id) {
        if (permissions.roleOf(userId, id).orElse(null) != Role.OWNER) {
            throw new NotOwnerException();
        }
    }

    private void validate(String content, String version) {
        List<Diagnostic> errors = printScript.validate(content, version);
        if (!errors.isEmpty()) {
            throw new InvalidSnippetException(errors);
        }
    }

    // Por ahora el linteo es sincrónico; con Redis Streams (#15) pasa a segundo plano.
    private void lint(Snippet snippet, String content) {
        snippet.startLint();
        List<LintIssue> issues =
                printScript.lint(content, snippet.getVersion()).stream()
                        .map(d -> new LintIssue(d.message(), d.line(), d.column()))
                        .toList();
        snippet.finishLint(issues);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Falta el campo " + field);
        }
    }
}
