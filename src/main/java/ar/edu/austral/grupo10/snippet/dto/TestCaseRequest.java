package ar.edu.austral.grupo10.snippet.dto;

import java.util.List;

// Sirve para crear y para actualizar un test.
public record TestCaseRequest(String name, List<String> inputs, List<String> expectedOutputs) {}
