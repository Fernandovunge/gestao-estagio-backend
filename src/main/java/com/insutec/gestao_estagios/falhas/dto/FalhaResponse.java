package com.insutec.gestao_estagios.falhas.dto;

import java.time.Instant;

/** Uma falha para a página Serviços do ADMIN; resolvidaPor é null quando resolvida automaticamente. */
public record FalhaResponse(Long id, String tipo, String descricao, String mensagem, int ocorrencias,
                            Instant primeiraEm, Instant ultimaEm, Instant resolvidaEm, String resolvidaPor) {
}
