package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;

import java.time.Instant;
import java.time.LocalDate;

public record DiaEspecialResponse(Long id, LocalDate data, TipoDiaEspecial tipo, String nota, Ref criadoPor,
                                  Instant criadoEm) {

    public static DiaEspecialResponse de(DiaEspecial d) {
        return new DiaEspecialResponse(d.getId(), d.getData(), d.getTipo(), d.getNota(), Ref.de(d.getCriadoPor()),
                d.getCriadoEm());
    }
}
