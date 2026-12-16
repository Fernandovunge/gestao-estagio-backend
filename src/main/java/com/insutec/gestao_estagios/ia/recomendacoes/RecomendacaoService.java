package com.insutec.gestao_estagios.ia.recomendacoes;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.candidaturas.service.AcessoCandidatura;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.compatibilidade.Leitor;
import com.insutec.gestao_estagios.ia.compatibilidade.ServicoCompatibilidade;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.EstadoCompatibilidade;
import com.insutec.gestao_estagios.ia.vetores.EstadoVetor;
import com.insutec.gestao_estagios.ia.vetores.RepositorioVetores;
import com.insutec.gestao_estagios.ia.vetores.TipoVetor;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import com.insutec.gestao_estagios.vagas.service.VagaService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Recomendações de vagas ao estudante e detalhe da compatibilidade (spec da Fase 3, §6). */
@Service
public class RecomendacaoService {

    private final EstudanteAtual estudanteAtual;
    private final CandidaturaRepository candidaturas;
    private final VagaRepository vagaRepository;
    private final RepositorioVetores vetores;
    private final ServicoCompatibilidade compatibilidade;
    private final VagaService vagaService;
    private final AcessoCandidatura acesso;
    private final EstagioRepository estagios;
    private final IaProperties propriedades;

    public RecomendacaoService(EstudanteAtual estudanteAtual, CandidaturaRepository candidaturas,
                               VagaRepository vagaRepository, RepositorioVetores vetores,
                               ServicoCompatibilidade compatibilidade, VagaService vagaService,
                               AcessoCandidatura acesso, IaProperties propriedades,
                               EstagioRepository estagios) {
        this.estudanteAtual = estudanteAtual;
        this.candidaturas = candidaturas;
        this.vagaRepository = vagaRepository;
        this.vetores = vetores;
        this.compatibilidade = compatibilidade;
        this.vagaService = vagaService;
        this.acesso = acesso;
        this.propriedades = propriedades;
        this.estagios = estagios;
    }

    @Transactional(readOnly = true)
    public RecomendacoesResponse recomendadas(Authentication autor, int pagina, int tamanho) {
        if (tamanho < 1 || tamanho > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O tamanho da página deve estar entre 1 e 50.");
        }
        if (pagina < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A página não pode ser negativa.");
        }
        Estudante estudante = estudanteAtual.obter(autor);
        if (estagios.existsByEstudante_IdAndEstadoNot(estudante.getId(), EstadoEstagio.INTERROMPIDO)) {
            return vazio(EstadoRecomendacoes.JA_CONFIRMOU, pagina, tamanho);
        }

        EstadoVetor estado = vetores.estado(TipoVetor.ESTUDANTE, estudante.getId()).orElse(null);
        LocalDate hoje = RegrasVaga.hoje();
        int limite = propriedades.getCandidatosRecomendacao();
        List<Long> ids;
        // Enquanto o perfil é recalculado, o vetor anterior continua a servir (as recomendações não desaparecem).
        if (estado == EstadoVetor.ATUALIZADO
                || estado == EstadoVetor.PENDENTE && vetores.temVetorDoModelo(TipoVetor.ESTUDANTE, estudante.getId())) {
            ids = vetores.vagasAbertasMaisProximas(estudante.getId(), hoje, limite);
        } else if (estado == EstadoVetor.SEM_TEXTO) {
            ids = vetores.vagasAbertasRecentes(estudante.getId(), hoje, limite);
        } else {
            return vazio(EstadoRecomendacoes.A_CALCULAR, pagina, tamanho);
        }

        List<Vaga> vagas = vagaRepository.findAllById(ids);
        Map<Long, CompatibilidadeResponse> pontuacoes =
                compatibilidade.calcularParaVagas(estudante, vagas, Leitor.ESTUDANTE);

        Comparator<Vaga> ordem = Comparator
                .comparing((Vaga v) -> valor(pontuacoes.get(v.getId())), Comparator.reverseOrder())
                .thenComparing(Vaga::getDataPublicacao, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Vaga::getId, Comparator.reverseOrder());
        // Quem não cumpre os requisitos obrigatórios não recebe a vaga como recomendação (spec 2026-12-10).
        List<Vaga> ordenadas = vagas.stream()
                .filter(v -> pontuacoes.get(v.getId()) == null || pontuacoes.get(v.getId()).elegivel())
                .sorted(ordem).toList();

        List<VagaRecomendada> itens = ordenadas.stream()
                .skip((long) pagina * tamanho)
                .limit(tamanho)
                .map(v -> new VagaRecomendada(vagaService.paraRespostaPublica(v), pontuacoes.get(v.getId())))
                .toList();
        boolean aAtualizar = propriedades.ligada() && vetores.perfilPorAtualizar(estudante.getId());
        return new RecomendacoesResponse(EstadoRecomendacoes.PRONTO, itens, pagina, tamanho, ordenadas.size(), aAtualizar);
    }

    /** O estudante vê a compatibilidade de uma vaga aberta ou de uma a que se candidatou. */
    @Transactional(readOnly = true)
    public CompatibilidadeResponse compatibilidadeDaVaga(Long vagaId, Authentication autor) {
        Estudante estudante = estudanteAtual.obter(autor);
        Vaga vaga = vagaRepository.findById(vagaId)
                .filter(v -> RegrasVaga.aberta(v, RegrasVaga.hoje())
                        || candidaturas.existsByVaga_IdAndEstudante_Id(v.getId(), estudante.getId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Vaga não encontrada."));
        return compatibilidade.calcular(estudante, vaga, Leitor.ESTUDANTE);
    }

    /** Calculada no momento; atualiza o valor guardado se mudou (em qualquer estado da candidatura). */
    @Transactional
    public CompatibilidadeResponse compatibilidadeDaCandidatura(Long candidaturaId, Authentication autor) {
        Candidatura c = acesso.paraLeitura(candidaturaId, autor);
        Leitor leitor = UsuarioAtual.temPapel(autor, "ESTUDANTE") ? Leitor.ESTUDANTE : Leitor.EMPRESA;
        CompatibilidadeResponse r = compatibilidade.calcular(c.getEstudante(), c.getVaga(), leitor);

        if (r.estado() == EstadoCompatibilidade.CALCULADA) {
            BigDecimal novo = ServicoCompatibilidade.valorParaGravar(r);
            if (!iguais(novo, c.getCompatibilidade()) || !Objects.equals(r.elegivel(), c.getElegivel())) {
                candidaturas.gravarResultado(c.getId(), novo, r.elegivel());
            }
        }
        return r;
    }

    private static boolean iguais(BigDecimal a, BigDecimal b) {
        return a == null || b == null ? Objects.equals(a, b) : a.compareTo(b) == 0;
    }

    /** Sem valor conta como -1 (fica no fim). */
    private static Double valor(CompatibilidadeResponse r) {
        return r == null || r.valorExato() == null ? -1.0 : r.valorExato();
    }

    private static RecomendacoesResponse vazio(EstadoRecomendacoes estado, int pagina, int tamanho) {
        return new RecomendacoesResponse(estado, List.of(), pagina, tamanho, 0, false);
    }
}
