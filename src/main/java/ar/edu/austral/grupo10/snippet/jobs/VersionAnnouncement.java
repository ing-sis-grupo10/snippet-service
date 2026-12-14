package ar.edu.austral.grupo10.snippet.jobs;

// Lo que publica cada servicio de lenguaje al arrancar: la versión de su motor.
public record VersionAnnouncement(String language, String implementationVersion)
        implements StreamMessage {

    @Override
    public boolean isUsable() {
        return language != null && implementationVersion != null;
    }
}
