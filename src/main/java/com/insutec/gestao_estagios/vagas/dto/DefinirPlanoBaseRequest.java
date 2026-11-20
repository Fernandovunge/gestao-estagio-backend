package com.insutec.gestao_estagios.vagas.dto;

/** Plano Base da vaga (interno: o candidato não o vê): planoModeloId null retira-o. */
public record DefinirPlanoBaseRequest(Long planoModeloId) {
}
