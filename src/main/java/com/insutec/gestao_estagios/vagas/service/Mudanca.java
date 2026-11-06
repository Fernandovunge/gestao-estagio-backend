package com.insutec.gestao_estagios.vagas.service;

/** Um campo de uma vaga publicada que mudou (para o histórico e o aviso aos candidatos). */
public record Mudanca(String campo, String antes, String depois) {
}
