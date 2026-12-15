package ar.edu.austral.grupo10.snippet.live;

// Lo que manda el servicio de lenguaje: "output", "input" o "end". Al navegador le llega igual.
record LanguageMessage(String type, String text, String error, Boolean passed) {

    static LanguageMessage failure(String error) {
        return new LanguageMessage("end", null, error, null);
    }

    boolean isOutput() {
        return "output".equals(type);
    }

    boolean isEnd() {
        return "end".equals(type);
    }
}
