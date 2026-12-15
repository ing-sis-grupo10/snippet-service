package ar.edu.austral.grupo10.snippet.live;

import java.util.UUID;

// Lo que manda el navegador: primero "start" con su token (y testId, si corre un test), y después
// un "input" por cada input que se le pide.
record ClientMessage(String type, String token, UUID testId, String value) {}
