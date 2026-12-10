package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.estudantes.entity.AreaInteresse;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.EstadoCompatibilidade;
import com.insutec.gestao_estagios.ia.vetores.EstadoVetor;
import com.insutec.gestao_estagios.ia.vetores.RepositorioVetores;
import com.insutec.gestao_estagios.ia.vetores.TipoVetor;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Junta os vetores (pgvector) e os dados do estudante e da vaga, e pede a pontuação
 * à CalculadoraCompatibilidade. Chamado com a transação aberta (relações LAZY).
 */
@Service
public class ServicoCompatibilidade {

    private static final Set<EstadoVetor> PRONTOS = Set.of(EstadoVetor.ATUALIZADO, EstadoVetor.SEM_TEXTO);

    private final RepositorioVetores vetores;
    private final CalculadoraCompatibilidade calculadora;
    private final CandidaturaRepository candidaturas;

    public ServicoCompatibilidade(RepositorioVetores vetores, CalculadoraCompatibilidade calculadora,
                                  CandidaturaRepository candidaturas) {
        this.vetores = vetores;
        this.calculadora = calculadora;
        this.candidaturas = candidaturas;
    }

    @Transactional(readOnly = true)
    public CompatibilidadeResponse calcular(Estudante estudante, Vaga vaga, Leitor leitor) {
        EstadoVetor estadoEstudante = estado(TipoVetor.ESTUDANTE, estudante.getId());
        EstadoVetor estadoVaga = estado(TipoVetor.VAGA, vaga.getId());
        if (!pronto(estadoEstudante) || !pronto(estadoVaga)) {
            return CompatibilidadeResponse.aCalcular();
        }
        Double semelhanca = null;
        if (estadoEstudante == EstadoVetor.ATUALIZADO && estadoVaga == EstadoVetor.ATUALIZADO) {
            semelhanca = valor(vetores.semelhanca(TipoVetor.ESTUDANTE, estudante.getId(),
                    TipoVetor.VAGA, vaga.getId()));
        }
        return calculadora.calcular(dados(estudante, vaga, semelhanca), leitor);
    }

    /** Só os requisitos obrigatórios: não depende dos vetores, por isso responde mesmo «a calcular». */
    @Transactional(readOnly = true)
    public Elegibilidade.Resultado elegibilidade(Estudante estudante, Vaga vaga, Leitor leitor) {
        return Elegibilidade.avaliar(dadosSemVetores(estudante, vaga), leitor);
    }

    /** Várias vagas para o mesmo estudante, com uma só consulta das semelhanças. */
    @Transactional(readOnly = true)
    public Map<Long, CompatibilidadeResponse> calcularParaVagas(Estudante estudante, List<Vaga> vagas, Leitor leitor) {
        Map<Long, CompatibilidadeResponse> resultado = new HashMap<>();
        EstadoVetor estadoEstudante = estado(TipoVetor.ESTUDANTE, estudante.getId());
        if (!pronto(estadoEstudante)) {
            vagas.forEach(v -> resultado.put(v.getId(), CompatibilidadeResponse.aCalcular()));
            return resultado;
        }
        Map<Long, Double> semelhancas = estadoEstudante == EstadoVetor.ATUALIZADO
                ? vetores.semelhancasEstudanteVagas(estudante.getId(),
                        vagas.stream().map(Vaga::getId).collect(Collectors.toList()))
                : Map.of();
        for (Vaga vaga : vagas) {
            EstadoVetor estadoVaga = estado(TipoVetor.VAGA, vaga.getId());
            if (!pronto(estadoVaga)) {
                resultado.put(vaga.getId(), CompatibilidadeResponse.aCalcular());
            } else {
                resultado.put(vaga.getId(),
                        calculadora.calcular(dados(estudante, vaga, semelhancas.get(vaga.getId())), leitor));
            }
        }
        return resultado;
    }

    @Transactional
    public void atualizarCandidaturasDoEstudante(long estudanteId) {
        atualizar(candidaturas.findByEstudante_IdAndEstadoIn(estudanteId, EstadoCandidatura.ATIVOS));
    }

    @Transactional
    public void atualizarCandidaturasDaVaga(long vagaId) {
        atualizar(candidaturas.findByVaga_IdAndEstadoIn(vagaId, EstadoCandidatura.ATIVOS));
    }

    /** Calcula as candidaturas ativas que ainda não têm elegibilidade (as anteriores à V33). Devolve quantas. */
    @Transactional
    public int recalcularSemElegibilidade() {
        List<Candidatura> lista = candidaturas.findByElegivelIsNullAndEstadoIn(EstadoCandidatura.ATIVOS);
        atualizar(lista);
        return lista.size();
    }

    /** Total exato com 2 casas, ou null quando ainda não há valor. */
    public static BigDecimal valorParaGravar(CompatibilidadeResponse r) {
        return r.valorExato() == null ? null
                : BigDecimal.valueOf(r.valorExato()).setScale(2, RoundingMode.HALF_UP);
    }

    private void atualizar(List<Candidatura> lista) {
        for (Candidatura c : lista) {
            CompatibilidadeResponse r = calcular(c.getEstudante(), c.getVaga(), Leitor.EMPRESA);
            boolean elegivel = r.estado() == EstadoCompatibilidade.CALCULADA ? r.elegivel()
                    : elegibilidade(c.getEstudante(), c.getVaga(), Leitor.EMPRESA).elegivel();
            candidaturas.gravarResultado(c.getId(), valorParaGravar(r), elegivel);
        }
    }

    private DadosCompatibilidade dados(Estudante e, Vaga v, Double semelhanca) {
        Curso curso = e.getCurso();
        Double cursoArea = curso == null ? null
                : valor(vetores.semelhanca(TipoVetor.CURSO, curso.getId(), TipoVetor.VAGA_AREA, v.getId()));
        Double interesses = e.getAreasInteresse().isEmpty() ? null
                : valor(vetores.semelhanca(TipoVetor.INTERESSES, e.getId(), TipoVetor.VAGA_AREA, v.getId()));
        return montar(e, v, semelhanca, cursoArea, interesses);
    }

    private DadosCompatibilidade dadosSemVetores(Estudante e, Vaga v) {
        return montar(e, v, null, null, null);
    }

    private static DadosCompatibilidade montar(Estudante e, Vaga v, Double semelhanca, Double cursoArea,
                                               Double interesses) {
        Curso curso = e.getCurso();
        Map<Long, Short> niveis = new HashMap<>();
        e.getCompetencias().forEach(ec -> niveis.put(ec.getCompetencia().getId(), ec.getNivel()));
        Set<Long> cursosAlvo = new HashSet<>();
        v.getCursosAlvo().forEach(c -> cursosAlvo.add(c.getId()));
        List<CompetenciaPedida> pedidas = v.getCompetencias().stream()
                .map(vc -> new CompetenciaPedida(vc.getCompetencia().getId(), vc.getCompetencia().getNome(),
                        vc.isObrigatoria(), vc.getNivelMinimo()))
                .toList();
        Set<String> areas = e.getAreasInteresse().stream().map(AreaInteresse::getNome)
                .collect(Collectors.toCollection(TreeSet::new));
        String textoPerfil = Stream.of(e.getResumo(), e.getCvTexto())
                .filter(t -> t != null && !t.isBlank())
                .collect(Collectors.joining("\n"));
        return new DadosCompatibilidade(semelhanca, cursoArea, pedidas, niveis,
                curso == null ? null : curso.getId(), curso == null ? null : curso.getNome(),
                cursosAlvo, v.getAreaFormacao(), e.getDisponibilidade(), v.getModalidade(),
                e.getLocalizacao(), v.getLocalizacao(), e.isAceitaDeslocar(),
                v.isSoCursosIndicados(), v.getAnoMinimo(), v.isModalidadeExigida(), e.getAnoCurricular(),
                areas, interesses, textoPerfil);
    }

    private static boolean pronto(EstadoVetor estado) {
        return estado != null && PRONTOS.contains(estado);
    }

    private EstadoVetor estado(TipoVetor tipo, Long id) {
        return vetores.estado(tipo, id).orElse(null);
    }

    private static Double valor(OptionalDouble opcional) {
        return opcional.isPresent() ? opcional.getAsDouble() : null;
    }
}
