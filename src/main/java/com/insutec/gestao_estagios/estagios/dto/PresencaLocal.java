package com.insutec.gestao_estagios.estagios.dto;

/** Coordenadas de uma marcação e distância ao local; só para supervisor, coordenação e ADMIN. */
public record PresencaLocal(Double latitude, Double longitude, Integer distanciaMetros) {
}
