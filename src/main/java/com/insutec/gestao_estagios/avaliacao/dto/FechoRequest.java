package com.insutec.gestao_estagios.avaliacao.dto;

/** Depois dos prazos: fechar sem a ficha da empresa e/ou sem o relatório final. */
public record FechoRequest(Boolean semFicha, Boolean semRelatorio) {
}
