package com.insutec.gestao_estagios.vagas.dto;

/** Plano Base da vaga: planoModeloId null retira-o. confirmarCriticas: a empresa já viu o aviso aos candidatos. */
public record DefinirPlanoBaseRequest(Long planoModeloId, Boolean confirmarCriticas) {
}
