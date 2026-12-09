package com.insutec.gestao_estagios.ia.compatibilidade.dto;

/** O que o estudante pode fazer para subir. ganho em pontos percentuais, ou null quando não se consegue prever. */
public record Sugestao(String texto, Integer ganho) {
}
