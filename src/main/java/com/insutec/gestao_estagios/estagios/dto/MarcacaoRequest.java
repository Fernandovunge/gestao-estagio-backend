package com.insutec.gestao_estagios.estagios.dto;

/** Localização no momento de "Cheguei"; tudo opcional (o estudante pode recusar a localização). */
public record MarcacaoRequest(Double latitude, Double longitude, Double precisaoMetros) {
}
