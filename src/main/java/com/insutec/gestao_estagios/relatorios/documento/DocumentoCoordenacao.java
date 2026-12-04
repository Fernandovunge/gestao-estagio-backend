package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.modelo.TipoRelatorioCoordenacao;

/** Um relatório da coordenação, em PDF e em Excel, sobre um {@link Ambito}. */
public interface DocumentoCoordenacao {

    TipoRelatorioCoordenacao tipo();

    byte[] pdf(Ambito ambito);

    byte[] xlsx(Ambito ambito);
}
