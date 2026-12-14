package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.model.PendingJob;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// Una operación que se hace en segundo plano: cada una dice qué falta hacer, qué se le manda al
// lenguaje y qué se guarda con la respuesta. Enviar, reintentar y confirmar es igual para todas
// (JobDispatcher y MessageConsumer), así que sumar una operación es sumar una clase.
public interface BackgroundOperation<R extends JobResult> {

    // Va en el nombre de los streams: <name>-requests.<lenguaje> y <name>-results.
    String name();

    // Lo que falta enviar, o se envió antes de sentBefore y no tuvo respuesta.
    List<PendingJob> pending(Instant sentBefore);

    // El pedido para el lenguaje. Vacío si mientras tanto dejó de hacer falta.
    Optional<Object> request(PendingJob job);

    void markSent(PendingJob job);

    Class<R> resultType();

    // Guarda el resultado, salvo que ya haya uno más nuevo en camino.
    void complete(R result);

    // El trabajo no se puede hacer: se marca y no se vuelve a intentar.
    void fail(UUID id, int revision);
}
