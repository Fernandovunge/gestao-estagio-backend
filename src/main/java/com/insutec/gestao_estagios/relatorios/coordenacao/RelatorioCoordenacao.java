package com.insutec.gestao_estagios.relatorios.coordenacao;

/** Um relatório da coordenação, em PDF e em Excel, sobre um {@link Ambito}. */
public interface RelatorioCoordenacao {

    TipoRelatorioCoordenacao tipo();

    byte[] pdf(Ambito ambito);

    byte[] xlsx(Ambito ambito);
}
