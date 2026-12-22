package com.insutec.gestao_estagios.painel.service;

import com.insutec.gestao_estagios.painel.dto.EmpresaPainelResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.insutec.gestao_estagios.anoletivo.dto.AnoLetivoResponse;
import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.anoletivo.service.AnoLetivoService;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Cabecalho;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Candidaturas;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.CursoColocacao;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EmpresaEstudantes;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EstagiosPorTipo;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Orientadores;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Pendentes;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.PorCurso;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Prazo;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Resumo;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Totais;
import com.insutec.gestao_estagios.painel.repository.ConsultasPainel;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Resumo do painel da coordenação, num só pedido. */
@Service
public class PainelCoordenacaoService {

    private static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    /** Quantas empresas, orientadores e empresas com melhor nota o painel mostra. */
    private static final int TOPO = 5;

    private final ConsultasPainel consultas;
    private final AnoLetivoRepository anos;
    private final AnoLetivoService anoLetivo;
    private final ContaService contaService;

    public PainelCoordenacaoService(ConsultasPainel consultas, AnoLetivoService anoLetivo, AnoLetivoRepository anoRepositorio,
                                    ContaService contaService) {
        this.consultas = consultas;
        this.anoLetivo = anoLetivo;
        this.anos = anoRepositorio;
        this.contaService = contaService;
    }

    @Transactional(readOnly = true)
    public PainelCoordenacaoResponse resumo(Authentication autor) {
        Instituicao instituicao = contaService.instituicaoDoAutor(autor);
        Long i = instituicao.getId();
        Optional<AnoLetivo> ano = anoLetivo.ativo(i);
        // O ano letivo vai do primeiro dia às 00h00 ao último dia às 24h00, em Luanda.
        Instant de = ano.map(a -> a.getInicio().atStartOfDay(LUANDA).toInstant()).orElse(null);
        Instant ate = ano.map(a -> a.getFim().plusDays(1).atStartOfDay(LUANDA).toInstant()).orElse(null);

        Map<EstadoCandidatura, Long> porEstado = consultas.candidaturasPorEstado(i, de, ate);
        List<ConsultasPainel.Curso> cursos = consultas.cursosAtivos(i);
        Map<Long, Long> estudantes = consultas.estudantesAtivosPorCurso(i);
        Map<Long, Long> aptos = consultas.aptosPorCurso(i);
        Map<Long, Long> candidaturas = consultas.candidaturasPorCurso(i, de, ate);
        Map<Long, EstagiosPorTipo> estagios = consultas.estagiosPorCurso(i, de, ate);

        long cartas = consultas.documentosPorEstado(i, EstadoDocumento.PENDENTE);
        long semOrientador = consultas.estagiosSemOrientador(i);
        Pendentes pendentes = new Pendentes(cartas, semOrientador, consultas.pedidosInterrupcao(i));
        List<PorCurso> porCurso = cursos.stream().map(c -> {
            EstagiosPorTipo e = estagios.getOrDefault(c.id(), EstagiosPorTipo.NENHUM);
            return new PorCurso(c.id(), c.nome(), n(estudantes, c.id()), n(aptos, c.id()),
                    n(candidaturas, c.id()), e.total(), e);
        }).toList();

        Cabecalho cabecalho = new Cabecalho(consultas.estudantesAtivos(i), consultas.empresasAprovadas(), consultas.orientadores(i));
        Orientadores orientadores = new Orientadores(consultas.cargaOrientadores(i, TOPO), semOrientador,
                instituicao.getLimiteEstagiariosOrientador());

        if (ano.isEmpty()) {
            return new PainelCoordenacaoResponse(null, totais(cursos), candidaturas(porEstado), pendentes, porCurso,
                    cabecalho, null, null, List.of(), List.of(), 0, 0, orientadores, List.of(), null);
        }
        AnoLetivo a = ano.get();
        LocalDate hoje = anoLetivo.hoje();

        Map<Long, Long> com = consultas.comEstagioPorCurso(i, de, ate);
        Map<Long, Long> sem = consultas.semEstagioPorCurso(i, de, ate);
        List<CursoColocacao> colocacao = cursos.stream().map(c -> {
            long comEstagio = n(com, c.id());
            long total = comEstagio + n(sem, c.id());
            return new CursoColocacao(c.id(), c.nome(), comEstagio, total, taxa(comEstagio, total));
        }).toList();
        long comEstagio = com.values().stream().mapToLong(Long::longValue).sum();
        long totalEstudantes = comEstagio + sem.values().stream().mapToLong(Long::longValue).sum();
        Double taxa = taxa(comEstagio, totalEstudantes);

        // O ano anterior: o último que acabou antes de o ativo começar.
        Optional<AnoLetivo> anterior = anos.findFirstByInstituicao_IdAndFimBeforeOrderByFimDesc(i, a.getInicio());
        // Conta-se dos dois lados da mesma maneira, com as contas desativadas: as de quem terminou o curso no ano passado
        // já podem estar desativadas, e compará-las só com as ativas inventava um crescimento.
        Long diferenca = anterior.map(x -> consultas.estudantesComEstagioEmQualquerConta(i, de, ate)
                - consultas.estudantesComEstagioEmQualquerConta(i, inicio(x.getInicio()), inicio(hoje.minusYears(1).plusDays(1))))
                .orElse(null);

        Optional<FraseResumo.CursoAtencao> atencao = taxa == null ? Optional.empty() : FraseResumo.cursoAtencao(
                colocacao.stream().map(c -> new FraseResumo.CursoTaxa(c.nome(), c.comEstagio(), c.estudantes())).toList(), taxa);
        String frase = FraseResumo.montar(new FraseResumo.Dados(comEstagio, totalEstudantes, diferenca, a.getMetaColocacao(),
                atencao.map(FraseResumo.CursoAtencao::nome).orElse(null), atencao.map(FraseResumo.CursoAtencao::pct).orElse(null),
                semOrientador));
        Resumo resumo = new Resumo(comEstagio, totalEstudantes, taxa, consultas.notaMedia(i, de, ate),
                consultas.concluidos(i, de, ate), a.getMetaColocacao(), AnoLetivoResponse.dataDaMeta(a), diferenca,
                anterior.map(AnoLetivo::getDesignacao).orElse(null), frase);

        PainelCoordenacaoResponse.Percurso percurso = consultas.percurso(i, de, ate);
        Prazo prazo = PrazoPainel.de(a, hoje).map(p -> new Prazo(p.tipo(), p.data(), p.emCurso(), p.dias(),
                p.emCurso() ? numeroDoPrazo(p, cartas, totalEstudantes - comEstagio, percurso) : null)).orElse(null);

        List<EmpresaEstudantes> empresas = consultas.estudantesPorEmpresa(i, de, ate);
        List<EmpresaEstudantes> resto = empresas.subList(Math.min(TOPO, empresas.size()), empresas.size());

        return new PainelCoordenacaoResponse(anoLetivo.resposta(a), totais(cursos), candidaturas(porEstado),
                pendentes, porCurso, cabecalho, resumo, prazo, colocacao,
                List.copyOf(empresas.subList(0, Math.min(TOPO, empresas.size()))), resto.size(),
                resto.stream().mapToLong(EmpresaEstudantes::estudantes).sum(), orientadores,
                consultas.melhorDesempenho(i, de, ate, TOPO), percurso);
    }

    /** A tabela «Empresas» do ano letivo ativo; sem ano ativo, vazia. */
    @Transactional(readOnly = true)
    public Page<EmpresaPainelResponse> empresas(
            String termo, Long anoLetivoId, Pageable pagina, Authentication autor) {
        Long i = contaService.instituicaoDoAutor(autor).getId();
        // O ano escolhido nas Estatísticas (de outra instituição: 404) ou, sem ele, o ativo.
        Optional<AnoLetivo> ano = anoLetivoId == null ? anoLetivo.ativo(i)
                : Optional.of(anos.findByIdAndInstituicao_Id(anoLetivoId, i)
                        .orElseThrow(() -> new com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException("Ano letivo não encontrado.")));
        if (ano.isEmpty()) {
            return Page.empty(pagina);
        }
        return consultas.empresasDoPainel(i, inicio(ano.get().getInicio()), inicio(ano.get().getFim().plusDays(1)), termo, pagina);
    }

    /** O número que acompanha o prazo: o que ainda falta tratar na etapa em curso. */
    private static Long numeroDoPrazo(PrazoPainel p, long cartas, long semEstagio, PainelCoordenacaoResponse.Percurso percurso) {
        return switch (p.tipo()) {
            case "REGISTO_DOCUMENTACAO" -> cartas;
            case "CANDIDATURAS" -> semEstagio;
            case PrazoPainel.NOTAS_FECHADAS -> percurso.concluidosSemNota();
            default -> null;
        };
    }

    private Totais totais(List<ConsultasPainel.Curso> cursos) {
        return new Totais(cursos.size(), consultas.empresas(), consultas.empresasAprovadas());
    }

    private static Candidaturas candidaturas(Map<EstadoCandidatura, Long> porEstado) {
        return new Candidaturas(n(porEstado, EstadoCandidatura.SUBMETIDA), n(porEstado, EstadoCandidatura.EM_ENTREVISTA),
                n(porEstado, EstadoCandidatura.APROVADA), n(porEstado, EstadoCandidatura.CONFIRMADA));
    }

    private static Double taxa(long parte, long total) {
        return total == 0 ? null : ConsultasPainel.umaCasa(parte * 100.0 / total);
    }

    private static Instant inicio(LocalDate dia) {
        return dia.atStartOfDay(LUANDA).toInstant();
    }

    private static <K> long n(Map<K, Long> mapa, K chave) {
        return mapa.getOrDefault(chave, 0L);
    }
}
