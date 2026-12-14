package ar.edu.austral.grupo10.snippet.model;

import java.util.UUID;

// Un trabajo que falta enviar a la cola.
public record PendingJob(UUID id, int revision, String language) {}
