package ar.edu.austral.grupo10.snippet.jobs;

import java.util.UUID;

// Lo que responde un servicio de lenguaje por la cola. id y revision dicen a qué pedido responde.
public interface JobResult extends StreamMessage {

    UUID id();

    Integer revision();

    @Override
    default boolean isUsable() {
        return id() != null && revision() != null;
    }
}
