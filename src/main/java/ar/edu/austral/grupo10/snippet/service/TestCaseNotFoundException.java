package ar.edu.austral.grupo10.snippet.service;

import java.util.UUID;

public class TestCaseNotFoundException extends RuntimeException {

    public TestCaseNotFoundException(UUID id) {
        super("No se encontró el test " + id);
    }
}
