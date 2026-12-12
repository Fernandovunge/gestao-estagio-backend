package com.insutec.gestao_estagios.estudantes.dto;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;

import java.util.Objects;

/** Se o CV enviado conta na compatibilidade. Só o estudante vê (a empresa vê o CV, não este aviso). */
public enum EstadoCv {
    /** O serviço de IA ainda não leu o ficheiro (acabou de ser enviado). */
    A_VERIFICAR,
    /** É um CV com texto: conta na compatibilidade. */
    CONTA,
    /** PDF sem texto selecionável (ex.: digitalizado): não conta. */
    SEM_TEXTO,
    /** O PDF não parece um CV (ex.: um orçamento): não conta. */
    NAO_PARECE_CV;

    public static EstadoCv de(Estudante e) {
        Ficheiro cv = e.getCv();
        if (cv == null) {
            return null;
        }
        Ficheiro lido = e.getCvTextoFicheiro();
        if (lido == null || !Objects.equals(lido.getId(), cv.getId())) {
            return A_VERIFICAR;
        }
        if (!Boolean.TRUE.equals(e.getCvTextoLegivel())) {
            return SEM_TEXTO;
        }
        return Boolean.FALSE.equals(e.getCvPareceCv()) ? NAO_PARECE_CV : CONTA;
    }
}
