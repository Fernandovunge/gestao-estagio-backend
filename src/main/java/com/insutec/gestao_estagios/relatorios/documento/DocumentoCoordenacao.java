package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.modelo.TipoRelatorioCoordenacao;

/** Um relatório da coordenação, em PDF e (quase sempre) em Excel, sobre um {@link Ambito}. */
public interface DocumentoCoordenacao {

    TipoRelatorioCoordenacao tipo();

    byte[] pdf(Ambito ambito);

    /** Em Excel não existe: {@link #xlsx} não é chamado (a rota responde 422). */
    byte[] xlsx(Ambito ambito);

    /** Relatório de um mês do ano letivo ({@code ?mes=AAAA-MM}); os outros são do ano letivo inteiro. */
    default boolean mensal() {
        return false;
    }

    /** Só em PDF (G e E). */
    default boolean soPdf() {
        return false;
    }
}
