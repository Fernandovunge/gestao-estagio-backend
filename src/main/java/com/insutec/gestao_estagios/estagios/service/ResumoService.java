package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.ResumoResponse;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.ObservacaoRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/** Junta os dados do estágio e calcula o resumo (spec da Fase 4, §7). */
@Service
public class ResumoService {

    private final AcessoEstagio acesso;
    private final RegistoDiarioRepository registoRepository;
    private final DiaEspecialRepository diaRepository;
    private final AtividadeRepository atividadeRepository;
    private final ObservacaoRepository observacaoRepository;
    private final EstagiosProperties propriedades;
    private final Clock relogio;

    public ResumoService(AcessoEstagio acesso, RegistoDiarioRepository registoRepository,
                         DiaEspecialRepository diaRepository, AtividadeRepository atividadeRepository,
                         ObservacaoRepository observacaoRepository, EstagiosProperties propriedades, Clock relogio) {
        this.acesso = acesso;
        this.registoRepository = registoRepository;
        this.diaRepository = diaRepository;
        this.atividadeRepository = atividadeRepository;
        this.observacaoRepository = observacaoRepository;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public ResumoResponse resumo(Long estagioId, Authentication autor) {
        return calcular(acesso.paraLeitura(estagioId, autor));
    }

    /** Sem verificação de acesso: quem chama já a fez (ex.: ficha da avaliação). */
    @Transactional(readOnly = true)
    public ResumoResponse calcular(Estagio e) {
        ResumoEstagio.Dados dados = new ResumoEstagio.Dados(
                e.getInicioEfetivo(),
                e.getDataFim(),
                e.getInterrompidoEm(),
                e.getDiasTrabalho(),
                e.getHorasSemanais() == null ? java.math.BigDecimal.ZERO : e.getHorasSemanais(),
                registoRepository.findByEstagio_Id(e.getId()),
                diaRepository.findByEstagio_IdOrderByData(e.getId()),
                atividadeRepository.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId()),
                observacaoRepository.countByEstagio_Id(e.getId()));
        Instant agora = Instant.now(relogio);
        return ResumoEstagio.calcular(dados, LocalDate.ofInstant(agora, RegrasVaga.LUANDA), agora, propriedades);
    }
}
