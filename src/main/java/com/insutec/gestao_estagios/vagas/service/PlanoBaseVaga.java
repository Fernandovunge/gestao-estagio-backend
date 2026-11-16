package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.estagios.entity.PlanoModelo;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloFase;
import com.insutec.gestao_estagios.estagios.repository.PlanoModeloRepository;
import com.insutec.gestao_estagios.estagios.service.ConsistenciaPlano;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.dto.PlanoBaseResumo;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.eventos.VagaAlterada;
import com.insutec.gestao_estagios.vagas.repository.VagaAlteracaoRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * O Plano Base que a vaga mostra aos candidatos (spec 2026-11-16 §3). Numa vaga publicada com candidaturas ativas,
 * trocar, retirar ou alterar o que o candidato vê é uma alteração crítica: confirmação, registo e, no máximo, um
 * aviso por vaga por dia.
 */
@Service
public class PlanoBaseVaga {

    static final String CAMPO = "planoBase";
    static final String INVALIDO = "Escolha um Plano Base ativo e completo da sua empresa.";

    private final EdicaoVagaService edicao;
    private final VagaService vagas;
    private final PlanoModeloRepository modelos;
    private final VagaAlteracaoRepository alteracoes;
    private final UsuarioAtual usuarioAtual;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    public PlanoBaseVaga(EdicaoVagaService edicao, VagaService vagas, PlanoModeloRepository modelos,
                         VagaAlteracaoRepository alteracoes, UsuarioAtual usuarioAtual,
                         ApplicationEventPublisher eventos, Clock relogio) {
        this.edicao = edicao;
        this.vagas = vagas;
        this.modelos = modelos;
        this.alteracoes = alteracoes;
        this.usuarioAtual = usuarioAtual;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    /** Escolhe (ou retira, com null) o Plano Base da vaga. */
    @Transactional
    public VagaResponse definir(Long vagaId, Long modeloId, Boolean confirmar, Authentication autor) {
        Vaga v = edicao.vagaDaEmpresa(vagaId, autor, true);
        PlanoModelo novo = null;
        if (modeloId != null) {
            novo = modelos.findById(modeloId)
                    .filter(m -> m.getEmpresa().getId().equals(v.getEmpresa().getId()) && m.isAtivo()
                            && ConsistenciaPlano.completo(m))
                    .orElseThrow(() -> new RegraNegocioException(INVALIDO));
        }
        PlanoModelo antes = v.getPlanoModelo();
        if (Objects.equals(id(antes), id(novo))) {
            return vagas.paraResposta(v);
        }
        if (v.getEstado() == EstadoVaga.PUBLICADA) {
            long ativos = edicao.exigirConfirmacao(v.getId(), List.of(CAMPO), confirmar);
            v.setPlanoModelo(novo);
            registar(v, usuarioAtual.id(autor), nome(antes), nome(novo), ativos);
        } else {
            v.setPlanoModelo(novo);
        }
        return vagas.paraResposta(v);
    }

    /**
     * Um modelo mostrado em vagas publicadas mudou o que o candidato vê: regista em cada vaga e avisa os candidatos
     * das vagas com candidaturas ativas (uma vez por dia por vaga). Devolve sem fazer nada se não houver vagas.
     */
    public void modeloAlterado(PlanoModelo m, List<Vaga> vagasQueUsam, Long autorId) {
        for (Vaga v : vagasQueUsam) {
            registar(v, autorId, nome(m), nome(m) + " (alterado)", edicao.candidatosAtivos(v.getId()));
        }
    }

    /** Candidaturas ativas somadas das vagas (para pedir confirmação de uma só vez). */
    public long candidatosAtivos(List<Vaga> vagasQueUsam) {
        return vagasQueUsam.stream().mapToLong(v -> edicao.candidatosAtivos(v.getId())).sum();
    }

    private void registar(Vaga v, Long autorId, String antes, String depois, long ativos) {
        Instant inicioDoDia = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA)).atStartOfDay(RegrasVaga.LUANDA).toInstant();
        boolean jaAvisadoHoje = alteracoes.existsByVaga_IdAndCampoAndAlteradoEmGreaterThanEqual(v.getId(), CAMPO, inicioDoDia);
        edicao.registarAlteracoes(v, autorId, List.of(new Mudanca(CAMPO, antes, depois)));
        if (ativos > 0 && !jaAvisadoHoje) {
            eventos.publishEvent(new VagaAlterada(v.getId(), List.of("plano do estágio"), autorId));
        }
    }

    /** O que o candidato vê do modelo; null sem modelo. */
    public static PlanoBaseResumo resumoDe(PlanoModelo m) {
        if (m == null) {
            return null;
        }
        List<PlanoBaseResumo.Fase> fases = new ArrayList<>();
        for (PlanoModeloFase f : m.getFases()) {
            fases.add(new PlanoBaseResumo.Fase(f.getNome(), f.getFinalidade(), atividades(m, f)));
        }
        List<PlanoBaseResumo.Atividade> semFase = atividades(m, null);
        if (!semFase.isEmpty()) {
            fases.add(new PlanoBaseResumo.Fase("Geral", null, semFase));
        }
        return new PlanoBaseResumo(m.getId(), m.getObjetivoGeral(), List.copyOf(m.getObjetivosEspecificos()),
                m.getCompetencias().stream().map(Competencia::getNome).sorted(String.CASE_INSENSITIVE_ORDER).toList(), fases);
    }

    private static List<PlanoBaseResumo.Atividade> atividades(PlanoModelo m, PlanoModeloFase fase) {
        return m.getAtividades().stream().filter(a -> a.getFase() == fase)
                .map(a -> new PlanoBaseResumo.Atividade(a.getTitulo(), a.getResultadoEsperado())).toList();
    }

    private static Long id(PlanoModelo m) {
        return m == null ? null : m.getId();
    }

    private static String nome(PlanoModelo m) {
        return m == null ? "(sem plano)" : m.getNome();
    }
}
