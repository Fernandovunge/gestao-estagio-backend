package com.insutec.gestao_estagios.cartas.service;

import com.insutec.gestao_estagios.cartas.dto.VerificacaoCartaResponse;
import com.insutec.gestao_estagios.cartas.entity.EstadoCarta;
import com.insutec.gestao_estagios.cartas.entity.PedidoCarta;
import com.insutec.gestao_estagios.cartas.repository.PedidoCartaRepository;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

/** A verificação pública de uma carta pelo código (sem login). Usa as cópias guardadas na emissão. */
@Service
public class VerificacaoCartaService {

    private final PedidoCartaRepository repositorio;
    private final Clock relogio;

    public VerificacaoCartaService(PedidoCartaRepository repositorio, Clock relogio) {
        this.repositorio = repositorio;
        this.relogio = relogio;
    }

    /** "7kq4m2xd9pta", " 7KQ4-M2XD-9PTA " → "7KQ4-M2XD-9PTA". */
    static String normalizar(String codigo) {
        String s = codigo == null ? "" : codigo.toUpperCase().replaceAll("[^A-Z0-9]", "");
        return s.length() == 12 ? s.substring(0, 4) + "-" + s.substring(4, 8) + "-" + s.substring(8) : s;
    }

    @Transactional(readOnly = true)
    public VerificacaoCartaResponse verificar(String codigo) {
        PedidoCarta p = repositorio.findByCodigo(normalizar(codigo))
                .filter(x -> x.getEstado() == EstadoCarta.EMITIDA || x.getEstado() == EstadoCarta.ANULADA)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Carta não encontrada."));
        LocalDate hoje = Formatos.dia(relogio.instant());
        String estado = p.getEstado() == EstadoCarta.ANULADA ? "ANULADA"
                : p.getValidaAte() != null && p.getValidaAte().isBefore(hoje) ? "EXPIRADA" : "VALIDA";
        return new VerificacaoCartaResponse(p.getNumero(), estado, p.getEntidade(), p.getDestinatario(), p.getEstudanteNome(),
                p.getCursoNome(), Formatos.dia(p.getAssinadoEm()), p.getValidaAte(),
                new VerificacaoCartaResponse.Signatario(p.getSignatarioTitulo(), p.getSignatarioNome(), p.getSignatarioCargo()));
    }
}
