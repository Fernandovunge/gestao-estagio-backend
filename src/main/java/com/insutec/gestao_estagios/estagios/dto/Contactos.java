package com.insutec.gestao_estagios.estagios.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Telefones dos envolvidos num estágio e o contacto de emergência do estagiário (spec 2026-11-21). A emergência só vai
 * ao próprio, à coordenação, ao ADMIN e a quem participa num estágio em preparação ou em curso; é omitida aos outros.
 */
public record Contactos(
        String estudante,
        String supervisor,
        String orientador,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        Emergencia emergencia) {

    public record Emergencia(String nome, String parentesco, String telefone) {
    }
}
