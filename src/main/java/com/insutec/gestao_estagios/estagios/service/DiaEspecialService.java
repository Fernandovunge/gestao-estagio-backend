package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.DiaEspecialRequest;
import com.insutec.gestao_estagios.estagios.dto.DiaEspecialResponse;
import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Feriados/dispensas e faltas justificadas, marcados pelo supervisor (spec da Fase 4, §4). */
@Service
public class DiaEspecialService {

    private final AcessoEstagio acesso;
    private final DiaEspecialRepository diaRepository;
    private final RegistoDiarioRepository registoRepository;
    private final UsuarioAtual usuarioAtual;
    private final RecalculoPrazos recalculo;
    private final Clock relogio;

    public DiaEspecialService(AcessoEstagio acesso, DiaEspecialRepository diaRepository,
                              RegistoDiarioRepository registoRepository, UsuarioAtual usuarioAtual, RecalculoPrazos recalculo,
                              Clock relogio) {
        this.acesso = acesso;
        this.recalculo = recalculo;
        this.diaRepository = diaRepository;
        this.registoRepository = registoRepository;
        this.usuarioAtual = usuarioAtual;
        this.relogio = relogio;
    }

    @Transactional
    public DiaEspecialResponse marcar(Long estagioId, DiaEspecialRequest r, Authentication autor) {
        Estagio e = acesso.doAcompanhante(estagioId, autor);
        exigirAtivo(e);
        LocalDate inicio = e.getInicioEfetivo() != null ? e.getInicioEfetivo() : e.getDataInicio();
        if (inicio == null || e.getDataFim() == null || r.data().isBefore(inicio) || r.data().isAfter(e.getDataFim())) {
            throw new RegraNegocioException("A data está fora do período do estágio.");
        }
        if (diaRepository.findByEstagio_IdAndData(e.getId(), r.data()).isPresent()) {
            throw new RecursoDuplicadoException("Este dia já está marcado.");
        }
        // Com um registo (validado ou por decidir) o supervisor decide primeiro o registo.
        if (registoRepository.findByEstagio_IdAndData(e.getId(), r.data()).isPresent()) {
            throw new RegraNegocioException("Este dia já tem um registo.");
        }

        DiaEspecial d = new DiaEspecial();
        d.setEstagio(e);
        d.setData(r.data());
        d.setTipo(r.tipo());
        d.setNota(r.nota() == null || r.nota().isBlank() ? null : r.nota().trim());
        d.setCriadoPor(usuarioAtual.usuario(autor));
        d.setCriadoEm(Instant.now(relogio));
        DiaEspecial guardado;
        try {
            guardado = diaRepository.saveAndFlush(d);
        } catch (DataIntegrityViolationException ex) {
            throw new RecursoDuplicadoException("Este dia já está marcado.");
        }
        // Interno: um feriado empurra os prazos calculados pelas horas (spec 2026-11-23, secção 3).
        if (e.isInterno() && r.tipo() == TipoDiaEspecial.FERIADO_DISPENSA) {
            recalculo.recalcular(e, d.getCriadoPor());
        }
        return DiaEspecialResponse.de(guardado);
    }

    @Transactional(readOnly = true)
    public List<DiaEspecialResponse> listar(Long estagioId, Authentication autor) {
        Estagio e = acesso.paraLeitura(estagioId, autor);
        return diaRepository.findByEstagio_IdOrderByData(e.getId()).stream().map(DiaEspecialResponse::de).toList();
    }

    @Transactional
    public void apagar(Long diaId, Authentication autor) {
        DiaEspecial d = diaRepository.findById(diaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Dia especial não encontrado."));
        try {
            acesso.doAcompanhante(d.getEstagio().getId(), autor);
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException("Dia especial não encontrado.");
        }
        exigirAtivo(d.getEstagio());
        diaRepository.delete(d);
        if (d.getEstagio().isInterno() && d.getTipo() == TipoDiaEspecial.FERIADO_DISPENSA) {
            diaRepository.flush();
            recalculo.recalcular(d.getEstagio(), usuarioAtual.usuario(autor));
        }
    }

    private static void exigirAtivo(Estagio e) {
        if (e.getEstado().finalizado()) {
            throw new RegraNegocioException("O estágio já terminou.");
        }
    }
}
