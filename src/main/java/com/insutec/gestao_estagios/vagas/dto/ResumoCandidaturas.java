package com.insutec.gestao_estagios.vagas.dto;

/** Candidaturas de uma vaga por etapa (o funil da empresa). */
public record ResumoCandidaturas(long porAnalisar, long entrevista, long oferta, long confirmadas) {

    public static final ResumoCandidaturas VAZIO = new ResumoCandidaturas(0, 0, 0, 0);
}
